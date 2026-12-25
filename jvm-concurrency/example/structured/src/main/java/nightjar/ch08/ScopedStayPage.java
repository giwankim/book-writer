package nightjar.ch08;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import nightjar.common.*;

/** The stay page in a task scope (JDK 27, preview). Args: "ok" or "birch-down". */
public final class ScopedStayPage {
    private final HotelCatalog catalog = new HotelCatalog();
    private final ReviewService reviews = new ReviewService();
    private final List<FakeSupplier> suppliers;

    ScopedStayPage(List<FakeSupplier> suppliers) {
        this.suppliers = suppliers;
    }

    StayPage load(String hotelId) throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.<Object>open()) {
            Subtask<Hotel> hotel = scope.fork(() -> catalog.find(hotelId));
            Subtask<Integer> score = scope.fork(() -> reviews.scoreTenths(hotelId));
            List<Subtask<Quote>> quotes = new ArrayList<>();
            for (QuoteSupplier supplier : suppliers) {
                quotes.add(scope.fork(() -> supplier.quote(hotelId)));
            }

            scope.join(); // waits for all, or throws on the first failure

            return new StayPage(hotel.get(), score.get(), quotes.stream().map(Subtask::get).toList());
        }
    }

    public static void main(String[] args) throws Exception {
        boolean down = args[0].equals("birch-down");
        FakeSupplier aurora = FakeSupplier.aurora();
        FakeSupplier cobalt = FakeSupplier.cobalt();
        ScopedStayPage page = new ScopedStayPage(
                List.of(aurora, down ? FakeSupplier.birchDown() : FakeSupplier.birch(), cobalt));
        try {
            StayPage result = Console.timed("stay page", () -> page.load("h-42"));
            System.out.println("best: " + result.bestQuote());
        } catch (ExecutionException e) {
            System.out.println("caller got: " + e);
        }
        System.out.println("aurora when the caller left: " + aurora.stats());
        System.out.println("cobalt when the caller left: " + cobalt.stats());
        Thread.sleep(500);
        System.out.println("cobalt 500 ms later:         " + cobalt.stats());
    }
}
