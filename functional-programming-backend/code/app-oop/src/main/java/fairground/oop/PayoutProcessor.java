package fairground.oop;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** One request from start to finish: a transaction, the bank, a second transaction. */
@Service
public class PayoutProcessor {
  private static final Logger log = LoggerFactory.getLogger(PayoutProcessor.class);

  private final PayoutService payouts;
  private final BankClient bank;

  public PayoutProcessor(PayoutService payouts, BankClient bank) {
    this.payouts = payouts;
    this.bank = bank;
  }

  public PayoutReceipt process(PayoutCommand command) {
    return sendIfNew(payouts.open(command));
  }

  public PayoutReceipt sendIfNew(PayoutReceipt receipt) {
    if (!receipt.created() || !receipt.payout().isApproved()) return receipt;
    return new PayoutReceipt(send(receipt.payout()), true);
  }

  public Payout send(Payout payout) {
    try {
      String reference = bank.transfer(payout);
      return payouts.markPaid(payout, reference);
    } catch (BankDeclinedException e) {
      return payouts.markFailed(payout, e.code());
    } catch (BankUnavailableException e) {
      // The money may have moved. Leave it APPROVED for StuckPayoutJob.
      log.warn("No answer for payout {}: {}", payout.getId(), e.getMessage());
      return payout;
    }
  }
}
