package nightjar.common;

public final class HotelCatalog {
    public Hotel find(String hotelId) throws InterruptedException {
        Thread.sleep(80);
        return switch (hotelId) {
            case "h-42" -> new Hotel("h-42", "Harbor Lane Hotel", "Lisbon");
            case "h-77" -> new Hotel("h-77", "Hillside Inn", "Porto");
            default -> throw new IllegalArgumentException("unknown hotel " + hotelId);
        };
    }
}
