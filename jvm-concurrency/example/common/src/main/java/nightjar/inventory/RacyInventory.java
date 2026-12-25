package nightjar.inventory;

/** Wrong on purpose: two threads can both pass the check. */
public class RacyInventory implements RoomInventory {
    private int rooms;

    public RacyInventory(int rooms) {
        this.rooms = rooms;
    }

    @Override
    public boolean book() {
        if (rooms > 0) {
            betweenCheckAndAct();
            rooms--;
            return true;
        }
        return false;
    }

    /** Does nothing here. Tests override it to stop a thread at the worst moment. */
    protected void betweenCheckAndAct() {}

    @Override
    public int roomsLeft() {
        return rooms;
    }
}
