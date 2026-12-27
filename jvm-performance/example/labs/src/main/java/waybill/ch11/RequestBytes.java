package waybill.ch11;

import com.sun.management.ThreadMXBean;
import com.sun.tools.attach.VirtualMachine;
import java.lang.management.ManagementFactory;
import java.net.http.HttpClient;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.stream.LongStream;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;
import waybill.load.RequestMix;
import waybill.load.RequestMix.Kind;
import waybill.sample.ParcelFeed;

/** Bytes the server with process id args[0] allocates per request. */
public class RequestBytes {
    private static final RequestMix MIX = new RequestMix(
            "http://localhost:8080", ParcelFeed.PARCELS);
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static long next;

    static void send(Kind kind, int count) {
        LongStream.iterate(next, n -> n + 1)
                .filter(n -> MIX.kind(n) == kind)
                .limit(count).forEach(RequestBytes::send);
    }

    static void send(long n) {
        try {
            CLIENT.send(MIX.request(n), BodyHandlers.discarding());
            next = n + 1;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static void main(String[] args) throws Exception {
        var server = VirtualMachine.attach(args[0]);
        var url = new JMXServiceURL(server.startLocalManagementAgent());
        try (var jmx = JMXConnectorFactory.connect(url)) {
            var threads = ManagementFactory.newPlatformMXBeanProxy(
                    jmx.getMBeanServerConnection(),
                    ManagementFactory.THREAD_MXBEAN_NAME,
                    ThreadMXBean.class);
            for (Kind kind : new Kind[] {
                    Kind.PAGE, Kind.SCAN, Kind.MANIFEST}) {
                int count = kind == Kind.MANIFEST ? 200 : 10_000;
                send(kind, count);
                long before = threads.getTotalThreadAllocatedBytes();
                send(kind, count);
                long bytes = threads.getTotalThreadAllocatedBytes()
                        - before;
                System.out.printf("%-9s %,12d B/request%n", kind,
                        bytes / count);
            }
        }
    }
}
