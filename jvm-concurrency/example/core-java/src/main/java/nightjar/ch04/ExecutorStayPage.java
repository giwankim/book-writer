package nightjar.ch04;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import nightjar.common.*;

/** The stay page on a thread pool. Args: "ok" or "birch-down". */
public final class ExecutorStayPage {
    private final HotelCatalog catalog = new HotelCatalog();
    private final ReviewService reviews = new ReviewService();
    private final List<FakeSupplier> suppliers;
    private final ExecutorService pool;

    ExecutorStayPage(List<FakeSupplier> suppliers, ExecutorService pool) {
        this.suppliers = suppliers;
        this.pool = pool;
    }

    StayPage load(String hotelId) throws InterruptedException, ExecutionException {
        Future<Hotel> hotel = pool.submit(() -> catalog.find(hotelId));
        Future<Integer> score = pool.submit(() -> reviews.scoreTenths(hotelId));
        List<Future<Quote>> pending = new ArrayList<>();
        for (QuoteSupplier supplier : suppliers) {
            pending.add(pool.submit(() -> supplier.quote(hotelId)));
        }
        List<Quote> quotes = new ArrayList<>();
        for (Future<Quote> quote : pending) {
            quotes.add(quote.get());
        }
        return new StayPage(hotel.get(), score.get(), quotes);
    }

    public static void main(String[] args) throws Exception {
        boolean down = args[0].equals("birch-down");
        FakeSupplier cobalt = FakeSupplier.cobalt();
        List<FakeSupplier> suppliers = List.of(
                FakeSupplier.aurora(), down ? FakeSupplier.birchDown() : FakeSupplier.birch(), cobalt);
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            ExecutorStayPage page = new ExecutorStayPage(suppliers, pool);
            try {
                StayPage result = Console.timed("stay page", () -> page.load("h-42"));
                System.out.println("best: " + result.bestQuote());
            } catch (ExecutionException e) {
                System.out.println("caller got: " + e.getCause());
                System.out.println("cobalt when the caller left: " + cobalt.stats());
            }
        } // close() waits here for whatever is still running
        System.out.println("cobalt after close():        " + cobalt.stats());
    }
}
