package nightjar.ch13;

import java.nio.file.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.ReentrantLock;

/** A service that has stopped answering. Args: "lock" or "pinned". */
public final class StuckService {
    static void lock() throws Exception {
        ReentrantLock priceTable = new ReentrantLock();
        priceTable.lock(); // main never lets go until the dumps are written
        CountDownLatch started = new CountDownLatch(1_000);
        for (int i = 0; i < 1_000; i++) {
            Thread.ofVirtual().name("request-" + i).start(() -> {
                started.countDown();
                priceTable.lock();
                priceTable.unlock();
            });
        }
        started.await();
        Thread.sleep(500);

        Path print = Files.createTempFile("thread-print", ".txt");
        Path json = Files.createTempDirectory("dump").resolve("threads.json");
        jcmd(print, "Thread.print");
        jcmd(Files.createTempFile("ignore", ".txt"), "Thread.dump_to_file", "-format=json", json.toString());
        System.out.println("Thread.print mentions request-*:            " + count(print, "\"request-"));
        System.out.println("Thread.dump_to_file -format=json, request-*: " + count(json, "\"name\": \"request-"));
        System.out.println("--- one virtual thread in the JSON dump");
        System.out.println(entryFor(json, "request-500"));
        System.out.println("--- Thread.vthread_scheduler");
        new ProcessBuilder(jcmdPath(), pid(), "Thread.vthread_scheduler").inheritIO().start().waitFor();
        priceTable.unlock();
    }

    /** A class whose static initializer waits. The JVM pins a virtual thread while it runs. */
    static final class SlowToLoad {
        static final int RATE;

        static {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            RATE = 15;
        }
    }

    static void pinned() throws Exception {
        Thread.ofVirtual().name("request-1").start(() -> System.out.println("rate " + SlowToLoad.RATE)).join();
    }

    private static String entryFor(Path json, String name) throws Exception {
        var lines = Files.readAllLines(json);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("\"name\": \"" + name + "\"")) {
                int from = i;
                while (!lines.get(from).strip().equals("{")) from--;
                int to = i;
                while (!lines.get(to).strip().startsWith("}")
                        || lines.get(to).indexOf('}') > lines.get(from).indexOf('{')) to++;
                return String.join("\n", lines.subList(from, to + 1));
            }
        }
        return "not found";
    }

    private static long count(Path file, String text) throws Exception {
        try (var lines = Files.lines(file)) {
            return lines.filter(l -> l.contains(text)).count();
        }
    }

    private static void jcmd(Path out, String... command) throws Exception {
        var all = new java.util.ArrayList<>(java.util.List.of(jcmdPath(), pid()));
        all.addAll(java.util.List.of(command));
        new ProcessBuilder(all).redirectErrorStream(true).redirectOutput(out.toFile()).start().waitFor();
    }

    private static String jcmdPath() {
        return System.getProperty("java.home") + "/bin/jcmd";
    }

    private static String pid() {
        return String.valueOf(ProcessHandle.current().pid());
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("lock")) lock(); else pinned();
    }
}
