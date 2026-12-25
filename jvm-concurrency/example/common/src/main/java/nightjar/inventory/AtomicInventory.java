package nightjar.inventory;

import java.util.concurrent.atomic.AtomicInteger;

public final class AtomicInventory implements RoomInventory {
    private final AtomicInteger rooms;

    public AtomicInventory(int rooms) {
        this.rooms = new AtomicInteger(rooms);
    }

    @Override
    public boolean book() {
        while (true) {
            int current = rooms.get();
            if (current == 0) {
                return false;
            }
            if (rooms.compareAndSet(current, current - 1)) {
                return true;
            }
            // Someone else changed the count first. Look again.
        }
    }

    @Override
    public int roomsLeft() {
        return rooms.get();
    }
}
