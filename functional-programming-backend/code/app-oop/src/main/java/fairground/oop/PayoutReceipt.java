package fairground.oop;

/** The payout, and whether this request created it or found it already there. */
public record PayoutReceipt(Payout payout, boolean created) {}
