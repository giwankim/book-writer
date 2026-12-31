package fairground.bank;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** A small stand-in for a bank. It is not modelled on any real bank's API. */
public final class BankSim {
  private static final int MAX_SESSIONS = 4;
  private record Reply(int status, String body) {}

  private final Set<String> sessions = new HashSet<>();
  private final Map<String, Reply> outcomes = new HashMap<>();
  private final Queue<String> script = new ArrayDeque<>();
  private final List<String> log = new ArrayList<>();
  private int attempts, transfers, maxOpen;
  private long firstAttempt;

  public static void main(String[] args) throws IOException {
    int port = Integer.parseInt(System.getenv().getOrDefault("BANK_PORT", "9090"));
    var bank = new BankSim();
    var server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.createContext("/", bank::handle);
    server.start();
    System.out.println("bank-sim on " + port);
  }

  private void handle(HttpExchange http) throws IOException {
    try (http) {
      Reply reply;
      try {
        reply = route(http);
      } catch (InterruptedException e) {
        reply = new Reply(500, "{}");
      }
      byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
      http.getResponseHeaders().add("Content-Type", "application/json");
      if (reply.status() == 204) {
        http.sendResponseHeaders(204, -1);
      } else {
        http.sendResponseHeaders(reply.status(), bytes.length);
        http.getResponseBody().write(bytes);
      }
    } catch (IOException clientWentAway) {
      // A caller that gave up: the transfer, if any, has already happened.
    }
  }

  private Reply route(HttpExchange http) throws IOException, InterruptedException {
    String body = new String(http.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    String[] path = http.getRequestURI().getPath().substring(1).split("/");
    return switch (http.getRequestMethod() + " " + path[0]) {
      case "POST sessions" -> path.length == 1
          ? open()
          : transfer(path[1], http.getRequestHeaders().getFirst("Idempotency-Key"));
      case "DELETE sessions" -> close(path[1]);
      case "POST _script" -> load(body);
      case "POST _reset" -> reset();
      case "GET _stats" -> stats();
      case "GET _log" -> attemptLog();
      default -> new Reply(404, "{}");
    };
  }

  private synchronized Reply open() {
    if (sessions.size() >= MAX_SESSIONS) return new Reply(429, "{\"code\":\"TOO_MANY_SESSIONS\"}");
    String id = UUID.randomUUID().toString();
    sessions.add(id);
    maxOpen = Math.max(maxOpen, sessions.size());
    return new Reply(200, "{\"sessionId\":\"" + id + "\"}");
  }

  private synchronized Reply close(String id) {
    sessions.remove(id);
    return new Reply(204, "");
  }

  private Reply transfer(String session, String key) throws InterruptedException {
    String step;
    Reply reply;
    synchronized (this) {
      if (!sessions.contains(session)) return new Reply(404, "{\"code\":\"NO_SESSION\"}");
      if (key == null) return new Reply(400, "{\"code\":\"NO_KEY\"}");
      step = script.isEmpty() ? "ok" : script.poll();
      if (attempts++ == 0) firstAttempt = System.nanoTime();
      long at = (System.nanoTime() - firstAttempt) / 1_000_000;
      boolean seen = outcomes.containsKey(key);
      log.add("+%d ms  %s  key …%s%s".formatted(
          at, step, key.substring(Math.max(0, key.length() - 4)), seen ? "  (already answered)" : ""));
      reply = step.equals("down") ? new Reply(503, "{}") : outcomes.computeIfAbsent(key, k -> settle(step));
    }
    Thread.sleep(step.equals("slow") ? 3_000 : 50);
    return reply;
  }

  private Reply settle(String step) {
    if (step.equals("decline")) return new Reply(422, "{\"code\":\"ACCOUNT_CLOSED\"}");
    transfers++;
    return new Reply(200, "{\"reference\":\"BNK-%06d\"}".formatted(transfers));
  }

  private synchronized Reply load(String body) {
    script.clear();
    var step = Pattern.compile("\"(ok|down|slow|decline)\"").matcher(body);
    while (step.find()) script.add(step.group(1));
    return new Reply(204, "");
  }

  private synchronized Reply reset() {
    sessions.clear();
    outcomes.clear();
    script.clear();
    log.clear();
    attempts = transfers = maxOpen = 0;
    return new Reply(204, "");
  }

  private synchronized Reply stats() {
    return new Reply(200, "{\"attempts\":%d,\"transfers\":%d,\"openSessions\":%d,\"maxOpenSessions\":%d}"
        .formatted(attempts, transfers, sessions.size(), maxOpen));
  }

  private synchronized Reply attemptLog() {
    return new Reply(200, String.join("\n", log) + "\n");
  }
}
