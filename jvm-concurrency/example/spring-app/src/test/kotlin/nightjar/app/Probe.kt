package nightjar.app

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.io.path.writeText
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext

/** Collects lines, prints them, and saves them under example/captures/. */
class Probe(private val file: String, private val test: String) {
    private val lines = StringBuilder()

    fun line(text: String) {
        println(text)
        lines.appendLine(text)
    }

    fun save() {
        val header = "# ${file.substringBefore('-')} | JDK ${Runtime.version().feature()} | ./gradlew :spring-app:test --tests $test\n"
        Path.of("../captures/$file.txt").writeText(header + lines)
    }
}

fun probe(file: String, test: String, body: Probe.() -> Unit) = Probe(file, test).apply(body).save()

fun <T> withApp(vararg settings: String, body: (ConfigurableApplicationContext, Int) -> T): T =
    SpringApplicationBuilder(NightjarApplication::class.java)
        .run("--server.port=0", *settings.map { "--$it" }.toTypedArray())
        .use { context -> body(context, context.environment.getRequiredProperty("local.server.port").toInt()) }

private val client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()

fun request(port: Int, method: String, path: String): HttpResponse<String> = client.send(
    HttpRequest.newBuilder(URI("http://localhost:$port$path"))
        .method(method, HttpRequest.BodyPublishers.noBody()).build(),
    HttpResponse.BodyHandlers.ofString(),
)

/** Runs the block n times at once on virtual threads and returns every result. */
fun <T> atOnce(n: Int, block: (Int) -> T): List<Result<T>> {
    val start = CyclicBarrier(n)
    return Executors.newVirtualThreadPerTaskExecutor().use { executor ->
        List(n) { i -> executor.submit<Result<T>> { start.await(); runCatching { block(i) } } }.map { it.get() }
    }
}

fun millis(block: () -> Unit): Long {
    val start = System.nanoTime()
    block()
    return (System.nanoTime() - start) / 1_000_000
}
