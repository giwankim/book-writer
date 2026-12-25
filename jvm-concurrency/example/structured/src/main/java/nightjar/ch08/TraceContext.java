package nightjar.ch08;

import java.util.concurrent.Executors;
import java.util.concurrent.StructuredTaskScope;

/** A request id that forked subtasks can read without a parameter (JDK 27). */
public final class TraceContext {
    static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

    static void handle() throws Exception {
        System.out.println("handler:            " + REQUEST_ID.get());
        try (var scope = StructuredTaskScope.open()) {
            scope.fork(() -> System.out.println("forked subtask:     " + REQUEST_ID.get()));
            scope.join();
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> System.out.println("submitted to an executor: bound = " + REQUEST_ID.isBound())).get();
        }
    }

    public static void main(String[] args) throws Exception {
        ScopedValue.where(REQUEST_ID, "req-7f3a").call(() -> {
            handle();
            return null;
        });
        System.out.println("after the call:     bound = " + REQUEST_ID.isBound());
    }
}
