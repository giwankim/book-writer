package waybill.service;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class WaybillServer implements AutoCloseable {
    private static final int THREADS = 32;
    private static final int BACKLOG = 1024;

    private final HttpServer http;
    private final ExecutorService workers =
            Executors.newFixedThreadPool(THREADS);
    private final ScheduledExecutorService jobs =
            Executors.newSingleThreadScheduledExecutor();

    private WaybillServer(HttpServer http) {
        this.http = http;
    }

    public static WaybillServer start(ServerConfig config)
            throws IOException {
        var service = new WaybillService(Releases.of(config.release()));
        service.loadSample(config.parcels());
        if (config.courierJar() != null) {
            service.installCourier(config.courierJar());
        }
        var server = new WaybillServer(HttpServer.create(
                new InetSocketAddress(config.port()), BACKLOG));
        server.serve(service, config);
        return server;
    }

    private void serve(WaybillService service, ServerConfig config) {
        new Routes(service, config.courierJar()).register(http);
        http.setExecutor(workers);
        http.start();
        long period = config.archiveEvery().toMillis();
        if (period > 0) {
            jobs.scheduleAtFixedRate(
                    new ArchiveJob(service, config.archiveDir()),
                    period, period, TimeUnit.MILLISECONDS);
        }
    }

    public int port() {
        return http.getAddress().getPort();
    }

    @Override
    public void close() {
        http.stop(0);
        jobs.shutdownNow();
        workers.shutdownNow();
    }

    public static void main(String[] args) throws Exception {
        ServerConfig config = ServerConfig.fromProperties();
        try (var server = start(config)) {
            long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
            System.out.println(
                    "Waybill %s ready on port %d after %,d ms".formatted(
                            config.release(), server.port(), uptime));
            Thread.sleep(config.runFor());
        }
    }
}
