package nightjar.ch01;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import nightjar.common.*;

public final class SequentialStayPage {
    private static final long START = System.nanoTime();

    private final HotelCatalog catalog = new HotelCatalog();
    private final ReviewService reviews = new ReviewService();
    private final List<FakeSupplier> suppliers =
            List.of(FakeSupplier.aurora(), FakeSupplier.birch(), FakeSupplier.cobalt());

    StayPage load(String hotelId) throws Exception {
        Hotel hotel = logged("catalog", () -> catalog.find(hotelId));
        int score = logged("reviews", () -> reviews.scoreTenths(hotelId));
        List<Quote> quotes = new ArrayList<>();
        for (FakeSupplier supplier : suppliers) {
            quotes.add(logged(supplier.name(), () -> supplier.quote(hotelId)));
        }
        return new StayPage(hotel, score, quotes);
    }

    private static <T> T logged(String name, Callable<T> call) throws Exception {
        long from = Console.millisSince(START);
        T result = call.call();
        System.out.printf("%-8s %5d -> %5d ms%n", name, from, Console.millisSince(START));
        return result;
    }

    public static void main(String[] args) throws Exception {
        StayPage page = Console.timed("stay page", () -> new SequentialStayPage().load("h-42"));
        System.out.println("best: " + page.bestQuote());
    }
}
