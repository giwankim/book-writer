package nightjar.ch05;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.function.Supplier;
import nightjar.common.*;

/** The stay page with CompletableFuture. Args: "all" or "deadline". */
public final class FutureStayPage {
    private final HotelCatalog catalog = new HotelCatalog();
    private final ReviewService reviews = new ReviewService();
    private final List<FakeSupplier> suppliers;
    private final Executor pool;

    FutureStayPage(List<FakeSupplier> suppliers, Executor pool) {
        this.suppliers = suppliers;
        this.pool = pool;
    }

    /** All or nothing: every quote must arrive. */
    CompletableFuture<StayPage> loadAll(String hotelId) {
        return page(hotelId, suppliers.stream().map(s -> quoteAsync(s, hotelId)).toList());
    }

    /** Best effort: a quote that isn't here after 300 ms is left out. */
    CompletableFuture<StayPage> loadBy300Ms(String hotelId) {
        return page(hotelId, suppliers.stream()
                .map(s -> quoteAsync(s, hotelId).completeOnTimeout(null, 300, TimeUnit.MILLISECONDS))
                .toList());
    }

    private CompletableFuture<StayPage> page(String hotelId, List<CompletableFuture<Quote>> pending) {
        CompletableFuture<Hotel> hotel =
                CompletableFuture.supplyAsync(unchecked(() -> catalog.find(hotelId)), pool);
        CompletableFuture<Integer> score =
                CompletableFuture.supplyAsync(unchecked(() -> reviews.scoreTenths(hotelId)), pool);
        CompletableFuture<List<Quote>> quotes =
                CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                        .thenApply(done -> pending.stream()
                                .map(CompletableFuture::join)
                                .filter(Objects::nonNull)
                                .toList());
        return hotel.thenCombine(score, (h, s) -> new StayPage(h, s, List.of()))
                .thenCombine(quotes, (p, q) -> new StayPage(p.hotel(), p.reviewTenths(), q));
    }

    private CompletableFuture<Quote> quoteAsync(QuoteSupplier supplier, String hotelId) {
        return CompletableFuture.supplyAsync(unchecked(() -> supplier.quote(hotelId)), pool);
    }

    /** supplyAsync takes a Supplier, which can't throw checked exceptions. */
    private static <T> Supplier<T> unchecked(Callable<T> call) {
        return () -> {
            try {
                return call.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new CompletionException(e);
            }
        };
    }

    public static void main(String[] args) throws Exception {
        FakeSupplier cobalt = FakeSupplier.cobalt();
        List<FakeSupplier> suppliers = List.of(FakeSupplier.aurora(), FakeSupplier.birch(), cobalt);
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            FutureStayPage page = new FutureStayPage(suppliers, pool);
            boolean deadline = args[0].equals("deadline");
            StayPage result = Console.timed("stay page",
                    () -> (deadline ? page.loadBy300Ms("h-42") : page.loadAll("h-42")).join());
            System.out.println("quotes: " + result.quotes().stream().map(Quote::supplier).toList());
            System.out.println("best: " + result.bestQuote());
            System.out.println("cobalt when the page was ready: " + cobalt.stats());
        }
        System.out.println("cobalt after close():           " + cobalt.stats());
    }
}
