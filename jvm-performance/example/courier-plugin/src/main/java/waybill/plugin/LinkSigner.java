package waybill.plugin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Signs tracking links the way the courier expects. Not thread-safe. */
final class LinkSigner {
    private static final String KEY = "waybill-demo-key";

    private final MessageDigest digest;

    LinkSigner() {
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    String sign(String trackingId) {
        digest.update(KEY.getBytes(StandardCharsets.US_ASCII));
        byte[] hash = digest.digest(
                trackingId.getBytes(StandardCharsets.US_ASCII));
        return HexFormat.of().formatHex(hash, 0, 8);
    }
}
