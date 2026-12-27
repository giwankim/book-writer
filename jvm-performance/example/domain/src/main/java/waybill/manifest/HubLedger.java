package waybill.manifest;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;

/** Every scan of the current manifest period, hub by hub. */
public final class HubLedger {
    public interface RowVisitor {
        void row(String trackingId, long epochSecond, ScanType type)
                throws IOException;
    }

    private final long openedAt;
    private final Map<String, LedgerPage> pages = new ConcurrentHashMap<>();

    public HubLedger(Instant openedAt) {
        this.openedAt = openedAt.getEpochSecond();
    }

    public void record(String trackingId, String hub, Instant at,
                       ScanType type) {
        pages.computeIfAbsent(hub, code -> new LedgerPage())
             .add(TrackingIds.parse(trackingId),
                  at.getEpochSecond() - openedAt, type);
    }

    public int rowCount(String hub) {
        LedgerPage page = pages.get(hub);
        return page == null ? 0 : page.size();
    }

    public void forEachRow(String hub, RowVisitor visitor)
            throws IOException {
        LedgerPage page = pages.get(hub);
        if (page != null) {
            page.forEach(openedAt, visitor);
        }
    }
}
