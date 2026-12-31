package fairground.labs.ch08;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.InvocationTargetException;
import java.nio.ByteBuffer;
import java.util.concurrent.Callable;

/** Is there a way to get a Transfer that its constructor would refuse? */
public class RecordConstructor {
  public record Transfer(long cents, String memo) implements Serializable {
    public Transfer {
      if (cents < 0) throw new IllegalArgumentException("negative amount: " + cents);
    }
    Transfer withCents(long cents) { return new Transfer(cents, memo); }
  }

  public static void main(String[] args) {
    var good = new Transfer(48_000, "December kiln fund");
    System.out.println("a good one         " + good);
    attempt("new", () -> new Transfer(-1, "x"));
    attempt("withCents", () -> good.withCents(-1));
    attempt("reflection", () ->
        Transfer.class.getDeclaredConstructor(long.class, String.class)
            .newInstance(-1L, "x"));
    attempt("field reflection", () -> {
      var cents = Transfer.class.getDeclaredField("cents");
      cents.setAccessible(true);
      cents.setLong(good, -1);
      return good;
    });
    attempt("deserialization", () -> read(withCentsReplaced(write(good), 48_000, -1)));
    System.out.println("still              " + good);
  }

  static void attempt(String how, Callable<Transfer> make) {
    String outcome;
    try {
      outcome = "GOT THROUGH: " + make.call();
    } catch (Exception e) {
      Throwable cause = e instanceof InvocationTargetException ? e.getCause() : e;
      outcome = cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }
    System.out.printf("%-18s %s%n", how, outcome);
  }

  static byte[] write(Transfer transfer) throws Exception {
    var bytes = new ByteArrayOutputStream();
    try (var out = new ObjectOutputStream(bytes)) { out.writeObject(transfer); }
    return bytes.toByteArray();
  }

  static Transfer read(byte[] bytes) throws Exception {
    try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
      return (Transfer) in.readObject();
    }
  }

  /** What an attacker, or a bug, could do to the bytes on their way to us. */
  static byte[] withCentsReplaced(byte[] bytes, long from, long to) {
    var buffer = ByteBuffer.wrap(bytes);
    for (int i = 0; i + Long.BYTES <= bytes.length; i++) {
      if (buffer.getLong(i) == from) { buffer.putLong(i, to); return bytes; }
    }
    throw new IllegalStateException("amount not found in the bytes");
  }
}
