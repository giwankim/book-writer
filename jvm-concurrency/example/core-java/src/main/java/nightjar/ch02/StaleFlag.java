package nightjar.ch02;

/** One thread waits for another thread to change a field. Args: "plain" or "volatile". */
public final class StaleFlag {
    static boolean plainStop;
    static volatile boolean volatileStop;

    static long spinOnPlain() {
        long spins = 0;
        while (!plainStop) {
            spins++;
        }
        return spins;
    }

    static long spinOnVolatile() {
        long spins = 0;
        while (!volatileStop) {
            spins++;
        }
        return spins;
    }

    public static void main(String[] args) throws Exception {
        boolean plain = args[0].equals("plain");
        Thread worker = Thread.ofPlatform().daemon().start(() -> {
            if (plain) spinOnPlain(); else spinOnVolatile();
        });
        Thread.sleep(1_000); // long enough for the JIT to compile the loop
        if (plain) plainStop = true; else volatileStop = true;
        worker.join(2_000);
        System.out.printf("%s field: worker %s%n", args[0],
                worker.isAlive() ? "is still spinning 2 seconds after stop = true" : "stopped");
        // The worker is a daemon thread, so the program can end either way.
    }
}
