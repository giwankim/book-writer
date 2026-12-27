package waybill.plugin;

import waybill.courier.CourierAdapter;

public final class RoadrunnerAdapter implements CourierAdapter {
    private static final ThreadLocal<LinkSigner> SIGNER =
            ThreadLocal.withInitial(LinkSigner::new);

    @Override
    public String name() {
        return "Roadrunner";
    }

    @Override
    public String trackingUrl(String trackingId) {
        return "https://roadrunner.example/t/" + trackingId
                + "?sig=" + SIGNER.get().sign(trackingId);
    }
}
