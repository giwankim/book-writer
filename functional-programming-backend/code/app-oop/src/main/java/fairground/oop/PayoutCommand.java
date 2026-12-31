package fairground.oop;

import java.util.UUID;

public record PayoutCommand(
    UUID payoutId, String sellerId, long amountCents, String memo) {}
