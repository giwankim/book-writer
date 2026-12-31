package fairground.core;

/** What arrived over HTTP, before anyone has looked at it. */
public record RawPayoutRequest(String payoutId, String amount, String memo) {}
