package nightjar.common;

public interface QuoteSupplier {
    String name();

    Quote quote(String hotelId) throws InterruptedException;
}
