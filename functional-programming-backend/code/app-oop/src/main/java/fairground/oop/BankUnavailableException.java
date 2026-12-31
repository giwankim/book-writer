package fairground.oop;

public class BankUnavailableException extends RuntimeException {
  public BankUnavailableException(Throwable cause) {
    super("the bank did not answer: " + cause.getMessage(), cause);
  }
}
