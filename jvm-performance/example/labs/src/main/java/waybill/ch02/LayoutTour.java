package waybill.ch02;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.openjdk.jol.info.ClassLayout;
import waybill.domain.Scan;
import waybill.domain.ScanType;

public class LayoutTour {
    public static void main(String[] args) throws Exception {
        Instant at = Instant.parse("2026-12-26T08:15:30Z");
        var scan = new Scan("BER-02", at, ScanType.ARRIVED);
        System.out.println(ClassLayout.parseInstance(scan).toPrintable());

        Class<?> parcel = Class.forName("waybill.index.NaiveParcel");
        System.out.println(ClassLayout.parseClass(parcel).toPrintable());

        print("Scan", scan);
        print("Instant", at);
        print("Integer", 1250);
        print("Long", 1250L);
        print("String (without its bytes)", "BER-02");
        print("byte[6]", new byte[6]);
        print("long[5]", new long[5]);
        print("Object[10]", new Object[10]);
        print("ArrayList", new ArrayList<>());
        print("HashMap", new HashMap<>());
        print("HashMap.Node", nodeOf(new HashMap<>(Map.of("a", "b"))));
    }

    private static Object nodeOf(HashMap<String, String> map) {
        return map.entrySet().iterator().next();
    }

    private static void print(String name, Object object) {
        System.out.printf("%-28s %3d B%n", name,
                ClassLayout.parseInstance(object).instanceSize());
    }
}
