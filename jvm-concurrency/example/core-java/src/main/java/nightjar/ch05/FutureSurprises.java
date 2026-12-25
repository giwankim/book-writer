package nightjar.ch05;

import java.util.concurrent.*;
import java.util.stream.IntStream;
import nightjar.common.FakeSupplier;

/** Which thread runs this? Does cancel stop it? Args: "threads" or "cancel". */
public final class FutureSurprises {
    static String where() {
        Thread t = Thread.currentThread();
        return t.isVirtual() ? "a virtual thread" : t.getName();
    }

    static void threads() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2,
                Thread.ofPlatform().name("supplier-", 1).factory())) {
            System.out.println("supplyAsync(task):            " + CompletableFuture.supplyAsync(() -> where()).join());
            System.out.println("supplyAsync(task, pool):      " + CompletableFuture.supplyAsync(() -> where(), pool).join());

            CompletableFuture<String> finished = CompletableFuture.completedFuture("done");
            System.out.println("thenApply, already finished:  " + finished.thenApply(x -> where()).join());

            CompletableFuture<String> slow = CompletableFuture.supplyAsync(() -> {
                pause(50);
                return "done";
            }, pool);
            System.out.println("thenApply, not finished yet:  " + slow.thenApply(x -> where()).join());
            System.out.println("thenApplyAsync:               " + finished.thenApplyAsync(x -> where()).join());
        }
        Thread.ofVirtual().start(() -> {
            var names = IntStream.range(0, 1000).parallel()
                    .peek(i -> pause(1))
                    .mapToObj(i -> Thread.currentThread())
                    .filter(t -> !t.isVirtual())
                    .map(t -> t.getName().replaceAll("-\\d+$", "-N"))
                    .distinct().toList();
            System.out.println("parallel stream started in a virtual thread also uses: " + names);
        }).join();
    }

    static void cancel() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            FakeSupplier viaCompletable = FakeSupplier.cobalt();
            CompletableFuture<Object> completable = CompletableFuture.supplyAsync(() -> call(viaCompletable), pool);
            FakeSupplier viaSubmit = FakeSupplier.cobalt();
            Future<?> submitted = pool.submit(() -> call(viaSubmit));

            Thread.sleep(100);
            completable.cancel(true);
            submitted.cancel(true);
            Thread.sleep(500);
            System.out.println("CompletableFuture.cancel(true): " + viaCompletable.stats());
            System.out.println("Future from submit:             " + viaSubmit.stats());
        }
    }

    private static Object call(FakeSupplier supplier) {
        try {
            return supplier.quote("h-42");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "threads" -> threads();
            case "cancel" -> cancel();
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
