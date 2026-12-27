package waybill.label;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LabelCacheTest {
    @Test
    void bothCachesReturnTheSameLabel() {
        var soft = new SoftDirectLabelCache();
        var weighed = new WeighedLabelCache(1_000_000);
        String id = "WB000000123456";
        for (int i = 0; i < 2; i++) {
            assertEquals(LabelPainter.LABEL_BYTES,
                    soft.label(id).remaining());
            assertEquals(soft.label(id), weighed.label(id));
        }
    }
}
