package waybill.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import waybill.domain.TrackingIds;
import waybill.manifest.HubLedger;
import waybill.sample.ParcelFeed;
import waybill.sample.SampleNetwork;

class TrackingIndexTest {
    @Test
    void bothIndexesHoldTheSameMillionScans() throws Exception {
        var naive = new NaiveIndex();
        var compact = new CompactIndex();
        ParcelFeed.fill(naive);
        ParcelFeed.fill(compact);
        long scans = 0;
        for (int n = 0; n < ParcelFeed.PARCELS; n++) {
            String id = TrackingIds.format(ParcelFeed.FIRST_ID + n);
            var parcel = naive.find(id);
            assertEquals(parcel, compact.find(id));
            scans += parcel.scans().size();
        }
        assertEquals(1_000_000, scans);
        assertEquals(naive.size(), compact.size());
    }

    @Test
    void mainHubsHaveAboutTwentyThousandRows() {
        var ledger = new HubLedger(ParcelFeed.START);
        ParcelFeed.send(ParcelFeed.PARCELS, scan -> ledger.record(
                scan.trackingId(), scan.hub(), scan.at(), scan.type()));
        int total = 0;
        for (int hub = 0; hub < SampleNetwork.HUBS; hub++) {
            total += ledger.rowCount(SampleNetwork.hub(hub));
            if (hub < SampleNetwork.MAIN_HUBS) {
                assertEquals(20_000,
                        ledger.rowCount(SampleNetwork.hub(hub)), 2_500);
            }
        }
        assertEquals(1_000_000, total);
    }

    @Test
    void windowForgetsTheOldestDelivery() {
        var index = new CompactIndex();
        var window = new DeliveredWindow(index, 2);
        for (long id = 1; id <= 3; id++) {
            index.register(TrackingIds.format(id), 500);
            window.delivered(TrackingIds.format(id));
        }
        assertNull(index.find(TrackingIds.format(1)));
        assertNotNull(index.find(TrackingIds.format(2)));
        assertEquals(2, index.size());
    }
}
