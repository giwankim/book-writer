package nightjar.inventory;

import java.util.concurrent.locks.ReentrantLock;

public final class LockInventory implements RoomInventory {
    private final ReentrantLock lock = new ReentrantLock();
    private int rooms; // guarded by lock

    public LockInventory(int rooms) {
        this.rooms = rooms;
    }

    @Override
    public boolean book() {
        lock.lock();
        try {
            if (rooms > 0) {
                rooms--;
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int roomsLeft() {
        lock.lock();
        try {
            return rooms;
        } finally {
            lock.unlock();
        }
    }
}
