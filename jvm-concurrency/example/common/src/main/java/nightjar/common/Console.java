package nightjar.common;

import java.util.concurrent.Callable;

/** Printing helpers for the example programs. */
public final class Console {
    private Console() {}

    public static long millisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    /** Runs the body and prints "label: 1003 ms", even if the body throws. */
    public static <T> T timed(String label, Callable<T> body) throws Exception {
        long start = System.nanoTime();
        try {
            return body.call();
        } finally {
            System.out.println(label + ": " + millisSince(start) + " ms");
        }
    }
}
