package fairground.labs.ch18;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** 1,000 blocking HTTP calls to a service that takes 200 ms to answer. */
public final class ThousandCalls {
  static final int CALLS = 1_000;

  public static void main(String[] args) throws Exception {
    var server = HttpServer.create(new InetSocketAddress("localhost", 0), 1_024);
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.createContext("/", http -> {
      try (http) {
        Thread.sleep(200);
        http.sendResponseHeaders(204, -1);
      } catch (InterruptedException stop) {
        Thread.currentThread().interrupt();
      }
    });
    server.start();
    var uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/");

    try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      run("warm-up", Executors.newVirtualThreadPerTaskExecutor(), client, uri);
      for (int round = 1; round <= 3; round++) {
        run("200 platform threads", Executors.newFixedThreadPool(200), client, uri);
        run("a virtual thread per call", Executors.newVirtualThreadPerTaskExecutor(), client, uri);
      }
    }
    server.stop(0);
    System.exit(0);
  }

  static void run(String name, ExecutorService threads, HttpClient client, URI uri) throws Exception {
    long start = System.nanoTime();
    int answered = 0;
    try (threads) {
      var calls = new ArrayList<Future<Integer>>();
      for (int i = 0; i < CALLS; i++) calls.add(threads.submit(() -> {
        var request = HttpRequest.newBuilder(uri).build();
        return client.send(request, BodyHandlers.discarding()).statusCode();
      }));
      for (var call : calls) if (call.get() == 204) answered++;
    }
    System.out.printf("%-26s %,d answers in %,d ms%n",
        name, answered, (System.nanoTime() - start) / 1_000_000);
  }
}
