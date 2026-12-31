package fairground.labs.ch09

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import fairground.domain.*
import fairground.labs.*
import java.time.Instant

sealed interface Command {
    data class Request(
        val request: PayoutRequest, val seller: Seller, val usedThisMonth: Money,
    ) : Command
    data object Approve : Command
    data class Reject(val reason: String) : Command
    data object NoteSilence : Command
    data class Settle(val outcome: BankOutcome) : Command
}

sealed interface Event {
    val at: Instant

    data class Requested(val details: PayoutDetails, override val at: Instant) : Event
    data class Approved(override val at: Instant) : Event
    data class Rejected(val reason: String, override val at: Instant) : Event
    data class BankSilent(override val at: Instant) : Event
    data class Paid(val reference: String, override val at: Instant) : Event
    data class Failed(val code: String, override val at: Instant) : Event
}

sealed interface Refusal {
    data class ByRule(val refused: PayoutRefused) : Refusal
    data class NotNow(val command: Command, val state: Payout?) : Refusal
}

/** What happened, given what is asked and where we are. `null` is the initial state. */
fun decide(
    command: Command, state: Payout?, now: Instant,
): Either<Refusal, List<Event>> =
    when (command) {
        is Command.Request if state == null ->
            with(command) { decide(request, seller, usedThisMonth, now) }
                .map { opened -> eventsFor(opened, now) }
                .mapLeft { Refusal.ByRule(it) }
        is Command.Approve if state is Payout.InReview ->
            listOf(Event.Approved(now)).right()
        is Command.Reject if state is Payout.InReview ->
            listOf(Event.Rejected(command.reason, now)).right()
        is Command.NoteSilence if state is Payout.Approved ->
            listOf(Event.BankSilent(now)).right()
        is Command.Settle if state is Payout.Approved ->
            listOf(eventFor(command.outcome, now)).right()
        else -> Refusal.NotNow(command, state).left()
    }

private fun eventsFor(opened: Payout.Opened, now: Instant): List<Event> {
    val requested = Event.Requested(opened.details, now)
    return when (opened) {
        is Payout.InReview -> listOf(requested)
        is Payout.Approved -> listOf(requested, Event.Approved(now))
    }
}

private fun eventFor(outcome: BankOutcome, now: Instant): Event = when (outcome) {
    is BankOutcome.Accepted -> Event.Paid(outcome.reference, now)
    is BankOutcome.Declined -> Event.Failed(outcome.code, now)
}

/** Where we are after one more event. It never refuses: the event has happened. */
fun evolve(state: Payout?, event: Event): Payout = when (event) {
    is Event.Requested -> Payout.InReview(event.details)
    is Event.Approved -> approve(state as Payout.InReview, event.at)
    is Event.Rejected -> reject(state as Payout.InReview, event.reason, event.at)
    is Event.BankSilent -> state as Payout.Approved
    is Event.Paid ->
        settle(state as Payout.Approved, BankOutcome.Accepted(event.reference), event.at)
    is Event.Failed ->
        settle(state as Payout.Approved, BankOutcome.Declined(event.code), event.at)
}

fun main() {
    val request = parseRequest("S-1002", rawRequest("2500.00", "2500")).getOrNull()!!
    val seller = SELLERS.getValue(request.sellerId)
    val accepted = BankOutcome.Accepted("BNK-000001")
    val steps = listOf(
        Command.Request(request, seller, usd("0.00")) to NOW,
        Command.Approve to NOW.plusSeconds(600),
        Command.NoteSilence to NOW.plusSeconds(610),
        Command.Settle(accepted) to NOW.plusSeconds(670),
    )

    println("--- commands in, events out")
    val history = mutableListOf<Event>()
    for ((command, at) in steps) {
        val state = history.fold(null, ::evolve)
        val events = decide(command, state, at).getOrNull()!!
        val before = "${name(command).padEnd(12)} on ${name(state).padEnd(9)}"
        println("$before -> ${events.map(::name)}")
        history += events
    }

    println()
    println("--- fold the ${history.size} events")
    history.runningFold(null, ::evolve).drop(1).zip(history) { state, event ->
        println("${name(event).padEnd(11)} ${event.at}  ${name(state)}")
    }
    val folded = history.fold(null, ::evolve)
    println(folded)

    println()
    println("--- the same payout through approve and settle")
    val opened = decide(request, seller, usd("0.00"), NOW).getOrNull()
    val approved = approve(opened as Payout.InReview, NOW.plusSeconds(600))
    val direct = settle(approved, accepted, NOW.plusSeconds(670))
    println(if (direct == folded) "same value" else "DIFFERENT: $direct")

    println()
    println("--- a command that comes too late")
    val late = decide(Command.Reject("changed our mind"), folded, NOW.plusSeconds(700))
    println(late.fold({ "refused: ${name(it)}" }, { it.toString() }))

    println()
    println("--- below the review threshold, one command makes two events")
    val small = parseRequest("S-1002", rawRequest("480.00")).getOrNull()!!
    val command = Command.Request(small, seller, usd("0.00"))
    println(decide(command, null, NOW).map { it.map(::name) })
}

private fun name(value: Any?): String = value?.let { it::class.simpleName } ?: "nothing"
