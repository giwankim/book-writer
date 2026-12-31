package fairground.core;

public record PayoutRequest(PayoutId payoutId, SellerId sellerId, Money amount, Memo memo) {}
