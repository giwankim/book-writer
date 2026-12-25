package nightjar.ch03;

import java.util.concurrent.CyclicBarrier;
import java.util.function.Supplier;
import nightjar.inventory.*;

/** The loop from chapter 2, run against every inventory. */
public final class LastRoomFixed {
    static int doubleBookings(int rounds, Supplier<RoomInventory> oneRoom) throws Exception {
        int count = 0;
        RoomInventory[] current = new RoomInventory[1];
        boolean[] booked = new boolean[2];
        CyclicBarrier start = new CyclicBarrier(3);
        CyclicBarrier end = new CyclicBarrier(3);
        for (int guest = 0; guest < 2; guest++) {
            int me = guest;
            Thread.ofPlatform().daemon().start(() -> {
                try {
                    for (int i = 0; i < rounds; i++) {
                        start.await();
                        booked[me] = current[0].book();
                        end.await();
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        for (int i = 0; i < rounds; i++) {
            current[0] = oneRoom.get();
            start.await();
            end.await();
            if (booked[0] && booked[1]) {
                count++;
            }
        }
        return count;
    }

    public static void main(String[] args) throws Exception {
        int rounds = 100_000;
        System.out.printf("racy:         %,d double bookings%n", doubleBookings(rounds, () -> new RacyInventory(1)));
        System.out.printf("synchronized: %,d double bookings%n", doubleBookings(rounds, () -> new SynchronizedInventory(1)));
        System.out.printf("lock:         %,d double bookings%n", doubleBookings(rounds, () -> new LockInventory(1)));
        System.out.printf("atomic:       %,d double bookings%n", doubleBookings(rounds, () -> new AtomicInventory(1)));
    }
}
