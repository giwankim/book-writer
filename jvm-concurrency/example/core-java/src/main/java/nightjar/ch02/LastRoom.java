package nightjar.ch02;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicBoolean;
import nightjar.inventory.RacyInventory;
import nightjar.inventory.RoomInventory;

/** Two guests try to book one room. Args: "forced" or "loop". */
public final class LastRoom {
    /** Holds both threads between the check and the act, so the bad order happens every time. */
    static final class StagedInventory extends RacyInventory {
        private final CyclicBarrier bothChecked = new CyclicBarrier(2);

        StagedInventory() {
            super(1);
        }

        @Override
        protected void betweenCheckAndAct() {
            try {
                bothChecked.await();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static void forced() throws InterruptedException {
        RoomInventory inventory = new StagedInventory();
        AtomicBoolean anaGotIt = new AtomicBoolean();
        AtomicBoolean benGotIt = new AtomicBoolean();
        Thread ana = Thread.ofPlatform().name("ana").start(() -> anaGotIt.set(inventory.book()));
        Thread ben = Thread.ofPlatform().name("ben").start(() -> benGotIt.set(inventory.book()));
        ana.join();
        ben.join();
        System.out.printf("ana=%s ben=%s roomsLeft=%d%n", anaGotIt, benGotIt, inventory.roomsLeft());
    }

    static void loop(int rounds) throws Exception {
        int doubleBookings = 0;
        RoomInventory[] current = new RoomInventory[1];
        boolean[] booked = new boolean[2];
        // Every round: both guests meet at "start", book, and meet again at "end".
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
            current[0] = new RacyInventory(1);
            start.await();
            end.await();
            if (booked[0] && booked[1]) {
                doubleBookings++;
            }
        }
        System.out.printf("%,d rounds, %,d double bookings%n", rounds, doubleBookings);
    }

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "forced" -> { for (int i = 0; i < 3; i++) forced(); }
            case "loop" -> { for (int i = 0; i < 3; i++) loop(100_000); }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
