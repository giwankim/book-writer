package fairground.labs.ch14;

import fairground.core.*;

/** Nobody checks the balance, so the innermost call throws. */
public class PureTrace {
  static Seller requestPayout(Seller seller, Money amount) {
    return openPayout(seller, amount);
  }
  static Seller openPayout(Seller seller, Money amount) {
    return reserveBalance(seller, amount);
  }
  static Seller reserveBalance(Seller seller, Money amount) {
    return seller.reserve(amount);
  }

  public static void main(String[] args) {
    var candles = new Seller(new SellerId("S-1004"), "Small Hours Candles",
        SellerStatus.ACTIVE, Tier.STARTER, Money.ofCents(6_000));
    requestPayout(candles, Money.ofCents(48_000));
  }
}
