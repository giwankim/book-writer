package fairground.app.runs

import arrow.core.Either
import arrow.core.raise.either
import fairground.app.BankApi
import fairground.app.BankClient
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import java.io.IOException
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import kotlin.concurrent.thread
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import tools.jackson.databind.json.JsonMapper

/** BROKEN ON PURPOSE: the last line runs only if nothing goes wrong before it. */
class LeakyBankClient(private val api: BankApi) : BankClient {
    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> = either {
        val session = api.openSession().bind()
        val outcome = api.transfer(session, payout).bind()
        api.closeSession(session).bind()
        outcome
    }
}

fun main() = runBlocking {
    suspend fun cancelFour(client: BankClient) {
        Bank.script("slow", "slow", "slow", "slow")
        val sends = (1..4).map { launch { client.send(approved("20.00", "000$it")) } }
        while (Bank.attempts() < 4) delay(10)
        println("in flight        ${Bank.stats()}")
        val start = TimeSource.Monotonic.markNow()
        sends.forEach { it.cancel() }
        sends.joinAll()
        println("cancelled        ${Bank.stats()}")
        println("took under 1 s:  ${start.elapsedNow().inWholeMilliseconds < 1_000}")
        println("fifth payout     ${client.send(approved("20.00", "0005"))}")
    }
    title("Cancel four transfers in flight; close() is the last line")
    cancelFour(LeakyBankClient(Bank.api))

    title("Cancel four transfers in flight; resourceScope")
    cancelFour(Bank.client)

    title("Does cancelling hang up? Seen from the server, over 1 s")
    println("BankApi          ${afterCancel { api, _ -> api.openSession() }}")
    println("sendAsync.await  ${afterCancel { _, uri ->
        HttpClient.newHttpClient()
            .sendAsync(HttpRequest.newBuilder(uri).build(), BodyHandlers.ofString())
            .await()
    }}")
}

/** A server that reads a request and never answers. Cancels the call after 200 ms. */
private suspend fun afterCancel(call: suspend (BankApi, URI) -> Any): String {
    ServerSocket(0).use { server ->
        var hungUp = false
        thread(isDaemon = true) {
            val connection = server.accept()
            try {
                while (connection.getInputStream().read() != -1) Unit
            } catch (_: IOException) {
            }
            hungUp = true
        }
        val url = "http://localhost:${server.localPort}"
        val api = BankApi(HttpClient.newHttpClient(), JsonMapper.builder().build(), url)
        val job = CoroutineScope(Dispatchers.Default).launch {
            call(api, URI(url))
        }
        delay(200)
        job.cancelAndJoin()
        delay(1_000)
        return if (hungUp) "connection closed" else "connection still open"
    }
}
