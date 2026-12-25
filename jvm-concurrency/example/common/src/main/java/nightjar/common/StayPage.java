package nightjar.common;

import java.util.Comparator;
import java.util.List;

public record StayPage(Hotel hotel, int reviewTenths, List<Quote> quotes) {
    public StayPage {
        quotes = List.copyOf(quotes);
    }

    public Quote bestQuote() {
        return quotes.stream().min(Comparator.comparingInt(Quote::cents)).orElseThrow();
    }
}
