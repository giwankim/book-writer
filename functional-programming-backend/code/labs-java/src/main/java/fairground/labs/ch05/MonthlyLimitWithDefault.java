package fairground.labs.ch05;

import fairground.core.Payout;

public final class MonthlyLimitWithDefault {
  static boolean countsTowardLimit(Payout payout) {
    return switch (payout) {
      case Payout.Rejected _, Payout.Failed _ -> false;
      default -> true;
    };
  }
}
