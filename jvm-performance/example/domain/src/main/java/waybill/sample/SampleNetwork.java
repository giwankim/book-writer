package waybill.sample;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import waybill.eta.LegHistory;

/** 120 hubs in 40 cities. The first 20 cities have a main hub, "-01". */
public final class SampleNetwork {
    public static final int HUBS = 120;
    public static final int MAIN_HUBS = 20;
    public static final int LEGS_PER_HUB = 8;
    private static final int MAIN_LEGS = 3;
    private static final int TRIPS_PER_LEG = 1_000;
    private static final String[] CITIES = """
            BER HAM MUC CGN FRA STR LEJ DUS PAR LYO
            MRS LIL BRU ANR AMS RTM VIE PRG WAW MIL
            NUE HAJ BRE DRS DTM KSF ERF SCN NTE BOD
            TLS SXB LGG EIN GRZ LNZ BRQ KRK POZ TRN""".split("\\s+");

    private SampleNetwork() {}

    /** Main hubs come first, then the 100 regional ones. */
    public static String hub(int number) {
        if (number < MAIN_HUBS) {
            return CITIES[number] + "-01";
        }
        int regional = number - MAIN_HUBS;
        return regional < 20
                ? CITIES[MAIN_HUBS + regional] + "-01"
                : CITIES[(regional - 20) / 2] + "-0" + (2 + regional % 2);
    }

    public static int nextHub(int hub, int leg) {
        return leg < MAIN_LEGS
                ? (hub * MAIN_LEGS + leg) % MAIN_HUBS
                : MAIN_HUBS + (hub * 5 + leg) % (HUBS - MAIN_HUBS);
    }

    /** Recent travel times for every leg, by the hub it starts from. */
    public static Map<String, List<LegHistory>> legHistories() {
        var legs = new HashMap<String, List<LegHistory>>();
        for (int from = 0; from < HUBS; from++) {
            var onward = new ArrayList<LegHistory>(LEGS_PER_HUB);
            for (int leg = 0; leg < LEGS_PER_HUB; leg++) {
                onward.add(new LegHistory(hub(from),
                        hub(nextHub(from, leg)), trips(from, leg)));
            }
            legs.put(hub(from), onward);
        }
        return legs;
    }

    private static int[] trips(int from, int leg) {
        var random = new SplittableRandom(from * 31L + leg);
        int fastest = random.nextInt(120, 600);
        var minutes = new int[TRIPS_PER_LEG];
        for (int i = 0; i < minutes.length; i++) {
            double delay = Math.exp(random.nextGaussian() * 0.8 + 3.5);
            boolean lostScan = random.nextInt(200) == 0;
            minutes[i] = lostScan ? 0 : fastest + (int) delay;
        }
        return minutes;
    }
}
