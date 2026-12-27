package waybill.index;

import java.util.ArrayDeque;
import java.util.Queue;

/** Keeps the most recently delivered parcels and forgets the rest. */
public final class DeliveredWindow {
    private final TrackingIndex index;
    private final int keep;
    private final Queue<String> delivered = new ArrayDeque<>();

    public DeliveredWindow(TrackingIndex index, int keep) {
        this.index = index;
        this.keep = keep;
    }

    public synchronized void delivered(String trackingId) {
        delivered.add(trackingId);
        while (delivered.size() > keep) {
            index.remove(delivered.remove());
        }
    }
}
