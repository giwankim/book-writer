package waybill.ch06;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Arrays;
import waybill.load.RequestMix;
import waybill.sample.ParcelFeed;

public class FirstRequests {
    private static final int REQUESTS = 2_000;
    private static final int GROUP = 200;
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    static boolean answers(HttpRequest request)
            throws InterruptedException {
        try {
            CLIENT.send(request, BodyHandlers.discarding());
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static long[] time(RequestMix mix, long from, int count)
            throws InterruptedException {
        var micros = new long[count];
        for (int i = 0; i < count; i++) {
            HttpRequest request = mix.request(from + i);
            long sent = System.nanoTime();
            answers(request);
            micros[i] = (System.nanoTime() - sent) / 1_000;
        }
        Arrays.sort(micros);
        return micros;
    }

    static void warmUpClient() throws Exception {
        var stub = HttpServer.create(new InetSocketAddress(0), 0);
        stub.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        stub.start();
        time(new RequestMix("http://localhost:"
                + stub.getAddress().getPort(), 1_000), 0, 20_000);
        stub.stop(0);
    }

    public static void main(String[] args) throws Exception {
        warmUpClient();
        var mix = new RequestMix("http://localhost:8080",
                ParcelFeed.PARCELS);
        long start = System.nanoTime();
        Process server = new ProcessBuilder(args).inheritIO().start();
        while (server.isAlive() && !answers(mix.request(1))) {
            Thread.sleep(2);
        }
        System.out.printf("first answer after %,d ms%n",
                (System.nanoTime() - start) / 1_000_000);
        System.out.printf("%-12s %7s %7s%n", "requests", "p50 us",
                "p90 us");
        for (int from = 0; from < REQUESTS; from += GROUP) {
            long[] micros = time(mix, from, GROUP);
            System.out.printf("%4d - %4d %,8d %,7d%n", from + 1,
                    from + GROUP, micros[GROUP / 2],
                    micros[GROUP * 9 / 10]);
        }
        server.destroy();
        server.waitFor();
    }
}
