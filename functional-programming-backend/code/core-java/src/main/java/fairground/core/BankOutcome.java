package fairground.core;

public sealed interface BankOutcome {
  record Accepted(String reference) implements BankOutcome {}
  record Declined(String code) implements BankOutcome {}
}
