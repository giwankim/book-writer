package fairground.core;

import java.util.function.Function;

/** Either the value we wanted or the reason we could not produce it. */
public sealed interface Result<E, A> {
  record Ok<E, A>(A value) implements Result<E, A> {}
  record Err<E, A>(E error) implements Result<E, A> {}

  static <E, A> Result<E, A> ok(A value) { return new Ok<>(value); }
  static <E, A> Result<E, A> err(E error) { return new Err<>(error); }

  default <B> Result<E, B> map(Function<? super A, ? extends B> f) {
    return switch (this) {
      case Ok<E, A>(A value) -> new Ok<>(f.apply(value));
      case Err<E, A>(E error) -> new Err<>(error);
    };
  }

  default <B> Result<E, B> flatMap(Function<? super A, Result<E, B>> f) {
    return switch (this) {
      case Ok<E, A>(A value) -> f.apply(value);
      case Err<E, A>(E error) -> new Err<>(error);
    };
  }

  default <F> Result<F, A> mapError(Function<? super E, ? extends F> f) {
    return switch (this) {
      case Ok<E, A>(A value) -> new Ok<>(value);
      case Err<E, A>(E error) -> new Err<>(f.apply(error));
    };
  }

  default <T> T fold(Function<? super E, ? extends T> onErr, Function<? super A, ? extends T> onOk) {
    return switch (this) {
      case Ok<E, A>(A value) -> onOk.apply(value);
      case Err<E, A>(E error) -> onErr.apply(error);
    };
  }
}
