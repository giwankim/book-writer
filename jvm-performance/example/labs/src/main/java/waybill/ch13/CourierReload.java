package waybill.ch13;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import waybill.courier.CourierAdapter;
import waybill.courier.CourierLoader;
import waybill.service.Releases;

public final class CourierReload {
    private static final int REQUEST_THREADS = 4;
    private static final Path JAR =
            Path.of("courier-plugin/build/libs/courier-plugin.jar");

    public static void main(String[] args) throws Exception {
        CourierLoader couriers = Releases.of(args[0]).couriers();
        int reloads = Integer.parseInt(args[1]);
        try (var requests = Executors.newFixedThreadPool(REQUEST_THREADS)) {
            System.out.println("reloads  classes  unloaded  metaspace MB");
            for (int n = 1; n <= reloads; n++) {
                CourierAdapter adapter = couriers.load(JAR);
                requests.submit(
                        () -> adapter.trackingUrl("WB000000123456")).get();
                couriers.unload(adapter);
                if (n % 1_000 == 0) {
                    report(n);
                }
            }
            Thread.sleep(8_000);
        }
    }

    private static void report(int reloads) {
        var classes = ManagementFactory.getClassLoadingMXBean();
        long metaspace = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getName().equals("Metaspace"))
                .findFirst().orElseThrow().getUsage().getUsed();
        System.out.printf("%7d %8d %9d %13.1f%n", reloads,
                classes.getLoadedClassCount(),
                classes.getUnloadedClassCount(), metaspace / 1_048_576.0);
    }
}
