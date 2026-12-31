import static fairground.core.Payouts.*;

import fairground.core.*;
import java.time.Instant;

class WrongMoves {
  static Payout settleUnreviewed(Payout.InReview payout, BankOutcome outcome, Instant now) {
    return settle(payout, outcome, now);
  }
  static Payout approveTwice(Payout.Approved payout, Instant now) {
    return approve(payout, now);
  }
  static Payout settleTwice(Payout.Paid payout, BankOutcome outcome, Instant now) {
    return settle(payout, outcome, now);
  }
}
