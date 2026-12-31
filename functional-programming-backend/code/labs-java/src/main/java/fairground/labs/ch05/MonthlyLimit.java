package fairground.labs.ch05;

import fairground.core.Payout;

public final class MonthlyLimit {
  static boolean countsTowardLimit(Payout payout) {
    return switch (payout) {
      case Payout.InReview _, Payout.Approved _, Payout.Paid _ -> true;
      case Payout.Rejected _, Payout.Failed _ -> false;
    };
  }
}
