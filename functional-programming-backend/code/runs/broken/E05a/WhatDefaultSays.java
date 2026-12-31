package fairground.labs.ch05;

import fairground.core.*;
import java.time.Instant;
import java.util.UUID;

public class WhatDefaultSays {
  public static void main(String[] args) {
    var now = Instant.parse("2026-12-15T10:00:00Z");
    var details = new PayoutDetails(
        new PayoutId(UUID.fromString("00000000-0000-4000-8000-000000000480")),
        new SellerId("S-1002"), Money.ofCents(48_000), Money.ofCents(480),
        new Memo("December kiln fund"), now);
    System.out.println("a returned payout counts toward the limit: "
        + MonthlyLimitWithDefault.countsTowardLimit(new Payout.Returned(details, now)));
  }
}
