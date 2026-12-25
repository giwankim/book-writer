package nightjar.common;

public final class ReviewService {
    /** Average review score in tenths: 46 means 4.6. */
    public int scoreTenths(String hotelId) throws InterruptedException {
        Thread.sleep(120);
        return 46;
    }
}
