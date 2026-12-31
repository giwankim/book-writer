package fairground.core;

/** One to 35 characters of text that will appear on the bank statement. */
public record Memo(String text) {
  public static final int MAX_LENGTH = 35;

  public Memo {
    if (text.isBlank() || text.length() > MAX_LENGTH) throw new IllegalArgumentException("bad memo");
  }

  public static Result<FieldError, Memo> parse(String raw) {
    if (raw == null || raw.isBlank()) return Result.err(new FieldError("memo", "blank"));
    if (raw.length() > MAX_LENGTH) return Result.err(new FieldError("memo", "too-long"));
    return Result.ok(new Memo(raw));
  }
}
