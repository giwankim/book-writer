package fairground.app

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import fairground.domain.BankOutcome
import fairground.domain.BankOutcome.Accepted
import fairground.domain.BankOutcome.Declined
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.util.concurrent.CompletionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper

/** The bank's three calls, each made once. Limits and retries are the caller's. */
@Component
class BankApi(
    private val http: HttpClient,
    private val json: JsonMapper,
    @Value("\${fairground.bank-url}") private val url: String,
) {
    suspend fun openSession(): Either<BankUnavailable, String> =
        call(post("/sessions")) { reply ->
            when (reply.statusCode()) {
                200 -> reply.text("sessionId").right()
                else -> unavailable(reply)
            }
        }

    /** The payout's id is the idempotency key, on every attempt. */
    suspend fun transfer(
        session: String,
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> {
        val details = payout.details
        val order = json.writeValueAsString(mapOf(
            "netCents" to details.net.cents,
            "memo" to details.memo.text,
        ))
        val request = post("/sessions/$session/transfers", order)
            .header("Idempotency-Key", details.id.toString())
        return call(request) { reply ->
            when (reply.statusCode()) {
                200 -> Accepted(reply.text("reference")).right()
                422 -> Declined(reply.text("code")).right()
                else -> unavailable(reply)
            }
        }
    }

    suspend fun closeSession(
        session: String,
    ): Either<BankUnavailable, Unit> =
        call(request("/sessions/$session").DELETE()) { Unit.right() }

    private fun request(path: String): HttpRequest.Builder =
        HttpRequest.newBuilder(URI(url + path))

    private fun post(path: String, body: String = "") =
        request(path)
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body))

    private suspend fun <A> call(
        request: HttpRequest.Builder,
        read: (HttpResponse<String>) -> Either<BankUnavailable, A>,
    ): Either<BankUnavailable, A> =
        try {
            read(http.sendCancellable(request.build()))
        } catch (e: IOException) {
            unavailable(e)
        } catch (e: JacksonException) {   // unreadable is unknown
            unavailable(e)
        }

    private fun unavailable(reply: HttpResponse<String>) =
        BankUnavailable("HTTP ${reply.statusCode()}").left()

    private fun unavailable(e: Exception) =
        BankUnavailable("${e::class.simpleName}: ${e.message}").left()

    private fun HttpResponse<String>.text(field: String): String =
        json.readTree(body()).required(field).asString()
}

/**
 * Cancelling the caller hangs up. The library's `await()` would also stop
 * waiting, but it calls `cancel(false)`, and HttpClient aborts an exchange
 * only on `cancel(true)`.
 */
private suspend fun HttpClient.sendCancellable(
    request: HttpRequest,
): HttpResponse<String> = suspendCancellableCoroutine { caller ->
    val exchange = sendAsync(request, BodyHandlers.ofString())
    caller.invokeOnCancellation { exchange.cancel(true) }
    exchange.whenComplete { response, failure ->
        if (failure == null) caller.resume(response)
        else caller.resumeWithException(
            (failure as? CompletionException)?.cause ?: failure,
        )
    }
}
