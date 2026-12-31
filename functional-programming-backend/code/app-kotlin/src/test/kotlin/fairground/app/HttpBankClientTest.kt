package fairground.app

import arrow.core.left
import arrow.core.right
import com.sun.net.httpserver.HttpServer
import fairground.domain.BankOutcome.Accepted
import fairground.domain.BankOutcome.Declined
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import fairground.domain.decide
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.net.InetSocketAddress
import java.net.http.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import tools.jackson.databind.json.JsonMapper

/** The answers bank-sim does not give: nonsense, and a session that will not close. */
class HttpBankClientTest : FunSpec({
    val payout = decide(request(TOMAS, "480.00"), TOMAS, usd("0"), NOW).getOrNull()
        as Payout.Approved

    class Stub(
        val open: Int = 200,
        val answer: Pair<Int, String>,
        val opening: Long = 0,
        val answering: Long = 0,
        val closing: Long = 0,
    ) {
        val calls = CopyOnWriteArrayList<String>()
        private val address = InetSocketAddress("localhost", 0)
        private val server = HttpServer.create(address, 0).apply {
            executor = Executors.newVirtualThreadPerTaskExecutor()
            createContext("/") { http ->
                val transfer = "transfers" in http.requestURI.path
                val call = http.requestMethod + if (transfer) " transfer" else ""
                calls += call
                val (status, body) = when (call) {
                    "POST" -> { Thread.sleep(opening); open to """{"sessionId":"s"}""" }
                    "DELETE" -> { Thread.sleep(closing); 200 to "" }
                    else -> { Thread.sleep(answering); answer }
                }
                http.sendResponseHeaders(status, body.length.toLong())
                http.responseBody.use { it.write(body.toByteArray()) }
            }
            start()
        }
        val client = HttpBankClient(BankApi(HttpClient.newHttpClient(),
            JsonMapper.builder().build(), "http://localhost:${server.address.port}"))
    }

    test("a decline is an answer, so it is not retried") {
        val bank = Stub(answer = 422 to """{"code":"ACCOUNT_CLOSED"}""")
        bank.client.send(payout) shouldBe Declined("ACCOUNT_CLOSED").right()
        bank.calls shouldBe listOf("POST", "POST transfer", "DELETE")
    }

    test("a session that will not open is not retried and not closed") {
        val bank = Stub(open = 429, answer = 200 to "")
        bank.client.send(payout) shouldBe BankUnavailable("HTTP 429").left()
        bank.calls shouldBe listOf("POST")
    }

    test("an unreadable answer is no answer") {
        val bank = Stub(answer = 200 to "<html>")
        bank.client.send(payout).leftOrNull().shouldBeInstanceOf<BankUnavailable>()
        bank.calls.filter { it == "POST transfer" } shouldHaveSize 4
    }

    test("a session that hangs while closing costs two seconds, not the answer") {
        val bank = Stub(answer = 200 to """{"reference":"BNK-000001"}""", closing = 5_000)
        val (outcome, time) = measureTimedValue { bank.client.send(payout) }
        outcome shouldBe Accepted("BNK-000001").right()
        (time < 3.seconds) shouldBe true
    }

    test("ten seconds is the limit, slow opening included") {
        val bank = Stub(answer = 200 to "", opening = 1_800, answering = 5_000)
        val (outcome, time) = measureTimedValue { bank.client.send(payout) }
        outcome shouldBe BankUnavailable("no answer within 10s").left()
        (time in 9.9.seconds..10.5.seconds) shouldBe true
        bank.calls.last() shouldBe "DELETE"
    }

    test("nobody is listening") {
        val nobody = HttpBankClient(BankApi(HttpClient.newHttpClient(),
            JsonMapper.builder().build(), "http://localhost:1"))
        nobody.send(payout).leftOrNull().shouldBeInstanceOf<BankUnavailable>()
    }
})
