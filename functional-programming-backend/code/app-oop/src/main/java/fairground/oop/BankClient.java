package fairground.oop;

public interface BankClient {
  /**
   * Sends the net amount and returns the bank's reference.
   *
   * @throws BankDeclinedException if the bank said no
   * @throws BankUnavailableException if we do not know what the bank did
   */
  String transfer(Payout payout);
}
