package fairground.oop;

public class BankDeclinedException extends RuntimeException {
  private final String code;

  public BankDeclinedException(String code) {
    super("the bank declined: " + code);
    this.code = code;
  }

  public String code() { return code; }
}
