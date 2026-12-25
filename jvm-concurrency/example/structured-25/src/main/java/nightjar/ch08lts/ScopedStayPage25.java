package nightjar.ch08lts;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.StructuredTaskScope.Subtask;
import nightjar.common.*;

/** The same scopes on JDK 25 (preview). Prints success, failure and timeout. */
public final class ScopedStayPage25 {
    private static final HotelCatalog catalog = new HotelCatalog();
    private static final ReviewService reviews = new ReviewService();

    static StayPage load(String hotelId, List<FakeSupplier> suppliers) throws InterruptedException {
        try (var scope = StructuredTaskScope.<Object>open()) {
            Subtask<Hotel> hotel = scope.fork(() -> catalog.find(hotelId));
            Subtask<Integer> score = scope.fork(() -> reviews.scoreTenths(hotelId));
            List<Subtask<Quote>> quotes = new ArrayList<>();
            for (QuoteSupplier supplier : suppliers) {
                quotes.add(scope.fork(() -> supplier.quote(hotelId)));
            }
            scope.join(); // unchecked FailedException instead of ExecutionException
            return new StayPage(hotel.get(), score.get(), quotes.stream().map(Subtask::get).toList());
        }
    }

    static List<Quote> allQuotesBy300Ms(List<FakeSupplier> suppliers) throws InterruptedException {
        try (var scope = StructuredTaskScope.open(
                Joiner.<Quote>allSuccessfulOrThrow(), cf -> cf.withTimeout(Duration.ofMillis(300)))) {
            suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
            return scope.join().map(Subtask::get).toList(); // a Stream<Subtask<Quote>> on JDK 25
        }
    }

    public static void main(String[] args) throws Exception {
        var up = List.of(FakeSupplier.aurora(), FakeSupplier.birch(), FakeSupplier.cobalt());
        System.out.println("best: " + Console.timed("ok", () -> load("h-42", up)).bestQuote());

        FakeSupplier cobalt = FakeSupplier.cobalt();
        var down = List.of(FakeSupplier.aurora(), FakeSupplier.birchDown(), cobalt);
        try {
            Console.timed("birch down", () -> load("h-42", down));
        } catch (StructuredTaskScope.FailedException e) {
            System.out.println("caller got: " + e);
            System.out.println("cobalt: " + cobalt.stats());
        }
        try {
            Console.timed("timeout", () -> allQuotesBy300Ms(up));
        } catch (StructuredTaskScope.TimeoutException e) {
            System.out.println("caller got: " + e);
        }
    }
}
