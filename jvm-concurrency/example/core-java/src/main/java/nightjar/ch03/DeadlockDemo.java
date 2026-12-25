package nightjar.ch03;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Moves a booking between two hotels. Args: "opposite" (deadlocks) or "ordered". */
public final class DeadlockDemo {
    static final class HotelRooms {
        final String id;
        int rooms;

        HotelRooms(String id, int rooms) {
            this.id = id;
            this.rooms = rooms;
        }
    }

    private static CountDownLatch bothHoldOne = new CountDownLatch(2);

    /** Wrong on purpose: the lock order depends on the arguments. */
    static void moveBooking(HotelRooms from, HotelRooms to) {
        synchronized (from) {
            pauseUntilTheOtherThreadIsHere();
            synchronized (to) {
                from.rooms++;
                to.rooms--;
            }
        }
    }

    static void moveBookingOrdered(HotelRooms from, HotelRooms to) {
        HotelRooms first = from.id.compareTo(to.id) < 0 ? from : to;
        HotelRooms second = first == from ? to : from;
        synchronized (first) {
            pauseUntilTheOtherThreadIsHere();
            synchronized (second) {
                from.rooms++;
                to.rooms--;
            }
        }
    }

    private static void pauseUntilTheOtherThreadIsHere() {
        bothHoldOne.countDown();
        try {
            bothHoldOne.await(200, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) throws Exception {
        HotelRooms harborLane = new HotelRooms("h-42", 5);
        HotelRooms hillside = new HotelRooms("h-77", 5);
        boolean ordered = args[0].equals("ordered");
        Thread ana = Thread.ofPlatform().daemon().name("ana").start(() -> {
            if (ordered) moveBookingOrdered(harborLane, hillside); else moveBooking(harborLane, hillside);
        });
        Thread ben = Thread.ofPlatform().daemon().name("ben").start(() -> {
            if (ordered) moveBookingOrdered(hillside, harborLane); else moveBooking(hillside, harborLane);
        });
        ana.join(2_000);
        ben.join(2_000);
        if (ana.isAlive() || ben.isAlive()) {
            System.out.println("still waiting for each other after 2 seconds");
            printThreadDump();
        } else {
            System.out.printf("done: h-42=%d h-77=%d%n", harborLane.rooms, hillside.rooms);
        }
    }

    /** Runs jcmd on this very process. In production you would run it from another terminal. */
    private static void printThreadDump() throws Exception {
        String jcmd = System.getProperty("java.home") + "/bin/jcmd";
        String pid = String.valueOf(ProcessHandle.current().pid());
        new ProcessBuilder(jcmd, pid, "Thread.print").inheritIO().start().waitFor();
    }
}
