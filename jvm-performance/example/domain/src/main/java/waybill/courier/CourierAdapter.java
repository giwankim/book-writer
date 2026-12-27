package waybill.courier;

public interface CourierAdapter {
    String name();

    String trackingUrl(String trackingId);
}
