package waybill.ch08;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class PausedServer {
    private static final int WARMUP = 10;
    private static final int DURATION = 30;
    private static final String JAVA =
            System.getProperty("java.home") + "/bin/java";

    static Process java(String... arguments) throws IOException {
        var command = new ArrayList<>(List.of(JAVA, "-Xmx512m"));
        command.addAll(List.of(arguments));
        return new ProcessBuilder(command).inheritIO().start();
    }

    static void signal(String signal, Process process)
            throws IOException, InterruptedException {
        new ProcessBuilder("kill", signal, "" + process.pid())
                .start().waitFor();
    }

    static int pauseEveryFiveSeconds(Process server, Process load,
            int millis) throws IOException, InterruptedException {
        int pauses = 0;
        while (!load.waitFor(5_000 - millis, TimeUnit.MILLISECONDS)) {
            signal("-STOP", server);
            Thread.sleep(millis);
            signal("-CONT", server);
            pauses++;
        }
        return pauses;
    }

    public static void main(String[] args) throws Exception {
        String loop = args[0].equals("closed")
                ? "waybill.load.ClosedLoopLoad"
                : "waybill.load.OpenLoopLoad";
        int millis = Integer.parseInt(args[1]);
        Process server = java("-Dwaybill.runFor=60s",
                "-cp", "service/build/stage/*",
                "waybill.service.WaybillServer");
        Thread.sleep(3_000);
        Process load = java("-cp", "load/build/stage/*", loop,
                "--connections=10", "--think=10", "--rate=800",
                "--warmup=" + WARMUP, "--duration=" + DURATION);
        load.waitFor(WARMUP, TimeUnit.SECONDS);
        int pauses = millis == 0 ? 0
                : pauseEveryFiveSeconds(server, load, millis);
        load.waitFor();
        System.out.printf("%d pauses of %d ms%n", pauses, millis);
        server.destroy();
    }
}
