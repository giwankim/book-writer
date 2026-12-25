package nightjar.ch08;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;
import nightjar.common.*;

/** Same suppliers, different joiners (JDK 27, preview). Args: "all", "first" or "deadline". */
public final class ScopePolicies {
    private static final Duration DEADLINE = Duration.ofMillis(300);

    static List<Quote> allQuotes(List<FakeSupplier> suppliers) throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.open(Joiner.<Quote>allSuccessfulOrThrow())) {
            suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
            return scope.join();
        }
    }

    static Quote firstQuote(List<FakeSupplier> suppliers) throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.open(Joiner.<Quote>anySuccessfulOrThrow())) {
            suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
            return scope.join();
        }
    }

    static List<Quote> allQuotesBy300Ms(List<FakeSupplier> suppliers)
            throws InterruptedException, ExecutionException {
        try (var scope = StructuredTaskScope.open(
                Joiner.<Quote>allSuccessfulOrThrow(), cf -> cf.withTimeout(DEADLINE))) {
            suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
            return scope.join();
        }
    }

    static List<Quote> quotesSoFar(List<FakeSupplier> suppliers) throws InterruptedException {
        try (var scope = StructuredTaskScope.open(new QuotesSoFar(), cf -> cf.withTimeout(DEADLINE))) {
            suppliers.forEach(s -> scope.fork(() -> s.quote("h-42")));
            return scope.join();
        }
    }

    private static List<FakeSupplier> suppliers() {
        return List.of(FakeSupplier.aurora(), FakeSupplier.birch(), FakeSupplier.cobalt());
    }

    private static void print(List<FakeSupplier> suppliers) {
        suppliers.forEach(s -> System.out.printf("  %-7s completed=%d interrupted=%d%n",
                s.name(), s.stats().completed(), s.stats().interrupted()));
    }

    public static void main(String[] args) throws Exception {
        List<FakeSupplier> suppliers = suppliers();
        switch (args[0]) {
            case "all" -> System.out.println(Console.timed("all quotes", () -> allQuotes(suppliers)));
            case "first" -> {
                System.out.println(Console.timed("first quote", () -> firstQuote(suppliers)));
                print(suppliers);
            }
            case "deadline" -> {
                try {
                    Console.timed("all quotes within 300 ms", () -> allQuotesBy300Ms(suppliers));
                } catch (ExecutionException e) {
                    System.out.println("caller got: " + e);
                }
                List<FakeSupplier> again = suppliers();
                System.out.println(Console.timed("quotes so far at 300 ms", () -> quotesSoFar(again)));
                print(again);
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
