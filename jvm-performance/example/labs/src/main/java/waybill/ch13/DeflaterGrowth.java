package waybill.ch13;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.UnaryOperator;
import waybill.service.Releases;

public final class DeflaterGrowth {
    private static final int MANIFESTS = 3_000;

    public static void main(String[] args) throws Exception {
        UnaryOperator<byte[]> archiver = Releases.of(args[0]).archiver();
        byte[] csv = "WB000000123456,1798272930,ARRIVED\n"
                .repeat(Integer.parseInt(args[1]))
                .getBytes(StandardCharsets.US_ASCII);
        System.out.println("manifests  heap MB  RSS MB");
        for (int n = 0; n <= MANIFESTS; n++) {
            if (n % 500 == 0) {
                System.out.printf("%9d %8d %7d%n", n, heap(), rss());
                Thread.sleep(2_000);
            }
            archiver.apply(csv);
        }
    }

    private static long heap() {
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage()
                .getUsed() >> 20;
    }

    private static long rss() throws IOException {
        return Files.readAllLines(Path.of("/proc/self/status")).stream()
                .filter(line -> line.startsWith("VmRSS"))
                .mapToLong(line -> Long.parseLong(
                        line.replaceAll("\\D", "")) >> 10)
                .findFirst().orElseThrow();
    }
}
