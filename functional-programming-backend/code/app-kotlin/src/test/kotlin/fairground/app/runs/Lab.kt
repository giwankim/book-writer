package fairground.app.runs

import com.zaxxer.hikari.HikariDataSource
import fairground.app.BankApi
import fairground.app.BankClient
import fairground.app.HttpBankClient
import fairground.app.JdbcPayoutStore
import fairground.app.NOW
import fairground.app.PayoutStore
import fairground.app.RequestPayout
import fairground.app.SendPayout
import fairground.app.Tx
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.time.Clock
import java.time.ZoneOffset.UTC
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.JdbcTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.json.JsonMapper

/** The app's own database objects, wired by hand. */
object Database {
    private val source = HikariDataSource().apply {
        jdbcUrl = "jdbc:postgresql://localhost:5433/" + System.getenv("FAIRGROUND_DB")
        username = "fairground"
        password = "fairground"
    }
    val transactions = JdbcTransactionManager(source)
    val jdbc = JdbcClient.create(source)
    val tx = Tx(TransactionTemplate(transactions))
    val store = JdbcPayoutStore(jdbc)
    val clock: Clock = Clock.fixed(NOW, UTC)

    /** Back to the four sample sellers. */
    fun reset() {
        val seed = File("db/seed.sql").readText()
        source.connection.use { it.createStatement().execute(seed) }
    }

    fun balance(seller: String): String =
        jdbc.sql("select available_cents / 100.0 from sellers where id = ?").param(seller)
            .query { row, _ -> row.getBigDecimal(1).setScale(2).toPlainString() }.single()

    fun count(where: String): Int =
        jdbc.sql("select count(*) from payouts where $where")
            .query(Int::class.java).single()

    fun requestPayout(store: PayoutStore, bank: BankClient) =
        RequestPayout(tx, store, SendPayout(tx, store, bank, clock), clock)

    fun close() = source.close()
}

/** The bank simulator, and the app's own client for it. */
object Bank {
    private val url: String = System.getenv("BANK_URL")
    private val http = HttpClient.newHttpClient()
    val api = BankApi(http, JsonMapper.builder().build(), url)
    val client = HttpBankClient(api)

    fun script(vararg steps: String) {
        post("/_reset", "")
        post("/_script", steps.joinToString(prefix = "[", postfix = "]") { "\"$it\"" })
    }

    fun stats(): String = get("/_stats")
    fun attempts(): Int =
        Regex("\"attempts\":(\\d+)").find(stats())!!.groupValues[1].toInt()
    fun log(): String = get("/_log").trimEnd().prependIndent("  ")

    private fun post(path: String, body: String) {
        val request = HttpRequest.newBuilder(URI(url + path))
        request.POST(BodyPublishers.ofString(body))
        http.send(request.build(), BodyHandlers.discarding())
    }

    private fun get(path: String): String {
        val request = HttpRequest.newBuilder(URI(url + path)).build()
        return http.send(request, BodyHandlers.ofString()).body()
    }
}

fun title(text: String) = println("\n== $text")
