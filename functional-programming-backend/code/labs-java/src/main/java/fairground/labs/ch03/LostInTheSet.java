package fairground.labs.ch03;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public final class LostInTheSet {
  enum Status { APPROVED, PAID }

  /** The equals and hashCode an IDE writes for you: every field takes part. */
  static final class MutablePayout {
    private final String id;
    private Status status;

    MutablePayout(String id, Status status) {
      this.id = id;
      this.status = status;
    }

    void setStatus(Status status) { this.status = status; }

    @Override public boolean equals(Object o) {
      return o instanceof MutablePayout other
          && id.equals(other.id) && status == other.status;
    }
    @Override public int hashCode() { return Objects.hash(id, status.name()); }
  }

  public static void main(String[] args) {
    var payout = new MutablePayout("…0480", Status.APPROVED);
    Set<MutablePayout> waiting = new HashSet<>();
    waiting.add(payout);
    System.out.println("contains before: " + waiting.contains(payout));

    payout.setStatus(Status.PAID);
    System.out.println("contains after:  " + waiting.contains(payout));
    System.out.println("remove:          " + waiting.remove(payout));
    System.out.println("size:            " + waiting.size());
    System.out.println("same object:     " + (waiting.iterator().next() == payout));
  }
}
