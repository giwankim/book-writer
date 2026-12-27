package waybill.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import waybill.domain.ScanMessage;
import waybill.domain.TrackingIds;

final class Routes {
    private final WaybillService service;
    private final Path courierJar;

    Routes(WaybillService service, Path courierJar) {
        this.service = service;
        this.courierJar = courierJar;
    }

    void register(HttpServer http) {
        http.createContext("/parcels/", guard(this::trackingPage));
        http.createContext("/scans", guard(this::scans));
        http.createContext("/manifests/", guard(this::manifest));
        http.createContext("/couriers", guard(this::reloadCourier));
        if (service.hasLabels()) {
            http.createContext("/labels/", guard(this::label));
        }
    }

    private void trackingPage(HttpExchange exchange) throws IOException {
        String trackingId = lastSegment(exchange);
        TrackingIds.parse(trackingId);
        String page = service.trackingPage(trackingId);
        if (page == null) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
        service.courierLink(trackingId).ifPresent(url ->
                exchange.getResponseHeaders()
                        .set("Link", "<" + url + ">; rel=\"courier\""));
        respond(exchange, "application/json",
                page.getBytes(StandardCharsets.UTF_8));
    }

    private void scans(HttpExchange exchange) throws IOException {
        var body = new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8);
        body.lines().map(ScanMessage::parse).forEach(service::accept);
        exchange.sendResponseHeaders(202, -1);
    }

    private void manifest(HttpExchange exchange) throws IOException {
        String hub = lastSegment(exchange);
        if (!service.hasManifest(hub)) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "text/csv");
        exchange.sendResponseHeaders(200, 0);
        service.exportManifest(hub, exchange.getResponseBody());
    }

    private void label(HttpExchange exchange) throws IOException {
        var label = service.label(lastSegment(exchange));
        exchange.getResponseHeaders().set("Content-Type", "image/x-label");
        exchange.sendResponseHeaders(200, label.remaining());
        Channels.newChannel(exchange.getResponseBody()).write(label);
    }

    private void reloadCourier(HttpExchange exchange) throws IOException {
        service.installCourier(courierJar);
        exchange.sendResponseHeaders(204, -1);
    }

    private static void respond(HttpExchange exchange, String type,
                                byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }

    private static String lastSegment(HttpExchange exchange) {
        String path = exchange.getRequestURI().getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static HttpHandler guard(HttpHandler handler) {
        return exchange -> {
            try {
                handler.handle(exchange);
            } catch (IllegalArgumentException e) {
                fail(exchange, 400, e);
            } catch (Throwable problem) {
                fail(exchange, 500, problem);
            } finally {
                exchange.close();
            }
        };
    }

    private static void fail(HttpExchange exchange, int status,
                             Throwable problem) throws IOException {
        System.err.println(status + " " + exchange.getRequestURI()
                + " " + problem);
        if (exchange.getResponseCode() == -1) {
            exchange.sendResponseHeaders(status, -1);
        }
    }
}
