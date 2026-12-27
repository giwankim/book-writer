package waybill.ch09;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

/** Puts a JFR recording and collapsed stacks of one run side by side. */
public class CpuTwice {
    record Profile(String tool, Map<String, Integer> top,
                   Map<String, Integer> ours) {
        Profile(String tool) {
            this(tool, new TreeMap<>(), new TreeMap<>());
        }

        void add(List<String> stack, int samples) {
            top.merge(shortName(stack.getFirst()), samples, Integer::sum);
            String own = stack.stream()
                    .filter(frame -> frame.startsWith("waybill/"))
                    .findFirst().map(CpuTwice::shortName).orElse("(none)");
            ours.merge(own, samples, Integer::sum);
        }
    }

    public static void main(String[] args) throws IOException {
        var profiles = new ArrayList<Profile>();
        profiles.add(readJfr(args[0], "JFR", "jdk.ExecutionSample"));
        profiles.add(readJfr(args[0], "JFR cpu", "jdk.CPUTimeSample"));
        profiles.add(readCollapsed(args[1]));
        profiles.removeIf(profile -> profile.top.isEmpty());
        print("top of the stack", profiles, Profile::top);
        print("first waybill frame", profiles, Profile::ours);
    }

    static Profile readJfr(String file, String title, String event)
            throws IOException {
        var profile = new Profile(title);
        for (var sample : RecordingFile.readAllEvents(Path.of(file))) {
            if (sample.getEventType().getName().equals(event)
                    && sample.getStackTrace() != null) {
                profile.add(sample.getStackTrace().getFrames().stream()
                        .map(CpuTwice::name).toList(), 1);
            }
        }
        return profile;
    }

    static String name(RecordedFrame frame) {
        var method = frame.getMethod();
        return method.getType().getName().replace('.', '/')
                + "." + method.getName();
    }

    static Profile readCollapsed(String file) throws IOException {
        var profile = new Profile("asprof");
        for (String line : Files.readAllLines(Path.of(file))) {
            int space = line.lastIndexOf(' ');
            var stack = List.of(line.substring(0, space).split(";"));
            profile.add(stack.reversed(),
                    Integer.parseInt(line.substring(space + 1)));
        }
        return profile;
    }

    static String shortName(String frame) {
        String name = frame.substring(frame.lastIndexOf('/') + 1);
        return name.length() <= 40 ? name : name.substring(0, 37) + "...";
    }

    static void print(String title, List<Profile> profiles,
                      Function<Profile, Map<String, Integer>> table) {
        var names = new TreeSet<String>();
        profiles.forEach(p -> names.addAll(table.apply(p).keySet()));
        System.out.printf("%-40s", title);
        profiles.forEach(p -> System.out.printf("%9s", p.tool));
        System.out.printf("%n%-40s", "samples");
        profiles.forEach(p -> System.out.printf("%9d", sum(table.apply(p))));
        System.out.println();
        names.stream()
                .sorted((a, b) -> Double.compare(
                        total(profiles, table, b),
                        total(profiles, table, a)))
                .limit(10)
                .forEach(name -> {
                    System.out.printf("%-40s", name);
                    profiles.forEach(p -> System.out.printf("%8.1f%%",
                            share(table.apply(p), name)));
                    System.out.println();
                });
        System.out.println();
    }

    static double total(List<Profile> profiles,
                        Function<Profile, Map<String, Integer>> table,
                        String name) {
        return profiles.stream()
                .mapToDouble(p -> share(table.apply(p), name)).sum();
    }

    static double share(Map<String, Integer> samples, String name) {
        return 100.0 * samples.getOrDefault(name, 0) / sum(samples);
    }

    static int sum(Map<String, Integer> samples) {
        return samples.values().stream().mapToInt(n -> n).sum();
    }
}
