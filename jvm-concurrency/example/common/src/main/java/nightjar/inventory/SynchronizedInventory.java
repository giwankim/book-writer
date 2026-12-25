package nightjar.inventory;

public final class SynchronizedInventory implements RoomInventory {
    private final Object lock = new Object();
    private int rooms; // guarded by lock

    public SynchronizedInventory(int rooms) {
        this.rooms = rooms;
    }

    @Override
    public boolean book() {
        synchronized (lock) {
            if (rooms > 0) {
                rooms--;
                return true;
            }
            return false;
        }
    }

    @Override
    public int roomsLeft() {
        synchronized (lock) {
            return rooms;
        }
    }
}
