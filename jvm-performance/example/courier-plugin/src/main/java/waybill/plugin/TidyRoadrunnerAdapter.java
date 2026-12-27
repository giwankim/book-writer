package waybill.plugin;

import waybill.courier.CourierAdapter;

public final class TidyRoadrunnerAdapter implements CourierAdapter {
    private static final ThreadLocal<LinkSigner> SIGNER =
            ThreadLocal.withInitial(LinkSigner::new);

    @Override
    public String name() {
        return "Roadrunner";
    }

    @Override
    public String trackingUrl(String trackingId) {
        try {
            return "https://roadrunner.example/t/" + trackingId
                    + "?sig=" + SIGNER.get().sign(trackingId);
        } finally {
            SIGNER.remove();
        }
    }
}
