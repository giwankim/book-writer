# Local toolchain ground truth (captured 2026-12-24)

kotlinc 2.5.0, Gradle 9.9.4, JDK 25.0.5.1 (LTS), JDK 27.0.1.1, macOS aarch64

## JDK 25.0.5.1+5-librca
```
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope<T, R> extends java.lang.AutoCloseable {
  public static <T, R> java.util.concurrent.StructuredTaskScope<T, R> open(java.util.concurrent.StructuredTaskScope$Joiner<? super T, ? extends R>, java.util.function.Function<java.util.concurrent.StructuredTaskScope$Configuration, java.util.concurrent.StructuredTaskScope$Configuration>);
  public static <T, R> java.util.concurrent.StructuredTaskScope<T, R> open(java.util.concurrent.StructuredTaskScope$Joiner<? super T, ? extends R>);
  public static <T> java.util.concurrent.StructuredTaskScope<T, java.lang.Void> open();
  public abstract <U extends T> java.util.concurrent.StructuredTaskScope$Subtask<U> fork(java.util.concurrent.Callable<? extends U>);
  public abstract <U extends T> java.util.concurrent.StructuredTaskScope$Subtask<U> fork(java.lang.Runnable);
  public abstract R join() throws java.lang.InterruptedException;
  public abstract boolean isCancelled();
  public abstract void close();
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Joiner<T, R> {
  public default boolean onFork(java.util.concurrent.StructuredTaskScope$Subtask<? extends T>);
  public default boolean onComplete(java.util.concurrent.StructuredTaskScope$Subtask<? extends T>);
  public abstract R result() throws java.lang.Throwable;
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.util.stream.Stream<java.util.concurrent.StructuredTaskScope$Subtask<T>>> allSuccessfulOrThrow();
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, T> anySuccessfulResultOrThrow();
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.lang.Void> awaitAllSuccessfulOrThrow();
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.lang.Void> awaitAll();
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.util.stream.Stream<java.util.concurrent.StructuredTaskScope$Subtask<T>>> allUntil(java.util.function.Predicate<java.util.concurrent.StructuredTaskScope$Subtask<? extends T>>);
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Subtask<T> extends java.util.function.Supplier<T> {
  public abstract java.util.concurrent.StructuredTaskScope$Subtask$State state();
  public abstract T get();
  public abstract java.lang.Throwable exception();
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Configuration {
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withThreadFactory(java.util.concurrent.ThreadFactory);
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withName(java.lang.String);
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withTimeout(java.time.Duration);
}
Compiled from "ScopedValue.java"
public final class java.lang.ScopedValue<T> {
  static final boolean $assertionsDisabled;
  public int hashCode();
  public static <T> java.lang.ScopedValue$Carrier where(java.lang.ScopedValue<T>, T);
  public static <T> java.lang.ScopedValue<T> newInstance();
  public T get();
  public boolean isBound();
  public T orElse(T);
  public <X extends java.lang.Throwable> T orElseThrow(java.util.function.Supplier<? extends X>) throws X;
  int bitmask();
  static boolean containsAll(int, int);
  static {};
}
Compiled from "ScopedValue.java"
public final class java.lang.ScopedValue$Carrier {
  final int bitmask;
  final java.lang.ScopedValue<?> key;
  final java.lang.Object value;
  final java.lang.ScopedValue$Carrier prev;
  java.lang.ScopedValue$Carrier(java.lang.ScopedValue<?>, java.lang.Object, java.lang.ScopedValue$Carrier);
  public <T> java.lang.ScopedValue$Carrier where(java.lang.ScopedValue<T>, T);
  static <T> java.lang.ScopedValue$Carrier of(java.lang.ScopedValue<T>, T);
  java.lang.Object get();
  java.lang.ScopedValue<?> getKey();
  public <T> T get(java.lang.ScopedValue<T>);
  public <R, X extends java.lang.Throwable> R call(java.lang.ScopedValue$CallableOp<? extends R, X>) throws X;
  public void run(java.lang.Runnable);
}
Compiled from "Thread.java"
public interface java.lang.Thread$Builder {
  public abstract java.lang.Thread$Builder name(java.lang.String);
  public abstract java.lang.Thread$Builder name(java.lang.String, long);
  public abstract java.lang.Thread$Builder inheritInheritableThreadLocals(boolean);
  public abstract java.lang.Thread$Builder uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public abstract java.lang.Thread unstarted(java.lang.Runnable);
  public abstract java.lang.Thread start(java.lang.Runnable);
  public abstract java.util.concurrent.ThreadFactory factory();
}
Compiled from "Thread.java"
public interface java.lang.Thread$Builder$OfVirtual extends java.lang.Thread$Builder {
  public abstract java.lang.Thread$Builder$OfVirtual name(java.lang.String);
  public abstract java.lang.Thread$Builder$OfVirtual name(java.lang.String, long);
  public abstract java.lang.Thread$Builder$OfVirtual inheritInheritableThreadLocals(boolean);
  public abstract java.lang.Thread$Builder$OfVirtual uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public default java.lang.Thread$Builder uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public default java.lang.Thread$Builder inheritInheritableThreadLocals(boolean);
  public default java.lang.Thread$Builder name(java.lang.String, long);
  public default java.lang.Thread$Builder name(java.lang.String);
}
Compiled from "ExecutorService.java"
public interface java.util.concurrent.ExecutorService extends java.util.concurrent.Executor,java.lang.AutoCloseable {
  public abstract void shutdown();
  public abstract java.util.List<java.lang.Runnable> shutdownNow();
  public abstract boolean isShutdown();
  public abstract boolean isTerminated();
  public abstract boolean awaitTermination(long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException;
  public abstract <T> java.util.concurrent.Future<T> submit(java.util.concurrent.Callable<T>);
  public abstract <T> java.util.concurrent.Future<T> submit(java.lang.Runnable, T);
  public abstract java.util.concurrent.Future<?> submit(java.lang.Runnable);
  public abstract <T> java.util.List<java.util.concurrent.Future<T>> invokeAll(java.util.Collection<? extends java.util.concurrent.Callable<T>>) throws java.lang.InterruptedException;
  public abstract <T> java.util.List<java.util.concurrent.Future<T>> invokeAll(java.util.Collection<? extends java.util.concurrent.Callable<T>>, long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException;
  public abstract <T> T invokeAny(java.util.Collection<? extends java.util.concurrent.Callable<T>>) throws java.lang.InterruptedException, java.util.concurrent.ExecutionException;
  public abstract <T> T invokeAny(java.util.Collection<? extends java.util.concurrent.Callable<T>>, long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException, java.util.concurrent.ExecutionException, java.util.concurrent.TimeoutException;
  public default void close();
}
Compiled from "Executors.java"
public final class java.util.concurrent.Executors {
  public static java.util.concurrent.ExecutorService newFixedThreadPool(int);
  public static java.util.concurrent.ExecutorService newWorkStealingPool(int);
  public static java.util.concurrent.ExecutorService newWorkStealingPool();
  public static java.util.concurrent.ExecutorService newFixedThreadPool(int, java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newSingleThreadExecutor();
  public static java.util.concurrent.ExecutorService newSingleThreadExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newCachedThreadPool();
  public static java.util.concurrent.ExecutorService newCachedThreadPool(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newThreadPerTaskExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newVirtualThreadPerTaskExecutor();
  public static java.util.concurrent.ScheduledExecutorService newSingleThreadScheduledExecutor();
  public static java.util.concurrent.ScheduledExecutorService newSingleThreadScheduledExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ScheduledExecutorService newScheduledThreadPool(int);
  public static java.util.concurrent.ScheduledExecutorService newScheduledThreadPool(int, java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService unconfigurableExecutorService(java.util.concurrent.ExecutorService);
  public static java.util.concurrent.ScheduledExecutorService unconfigurableScheduledExecutorService(java.util.concurrent.ScheduledExecutorService);
  public static java.util.concurrent.ThreadFactory defaultThreadFactory();
  public static java.util.concurrent.ThreadFactory privilegedThreadFactory();
  public static <T> java.util.concurrent.Callable<T> callable(java.lang.Runnable, T);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.lang.Runnable);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.security.PrivilegedAction<?>);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.security.PrivilegedExceptionAction<?>);
  public static <T> java.util.concurrent.Callable<T> privilegedCallable(java.util.concurrent.Callable<T>);
  public static <T> java.util.concurrent.Callable<T> privilegedCallableUsingCurrentClassLoader(java.util.concurrent.Callable<T>);
}
```

## JDK 27.0.1.1+5-librca
```
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope<T, R, R_X extends java.lang.Throwable> extends java.lang.AutoCloseable {
  public static <T, R, R_X extends java.lang.Throwable> java.util.concurrent.StructuredTaskScope<T, R, R_X> open(java.util.concurrent.StructuredTaskScope$Joiner<? super T, ? extends R, R_X>, java.util.function.UnaryOperator<java.util.concurrent.StructuredTaskScope$Configuration>);
  public static <T, R, R_X extends java.lang.Throwable> java.util.concurrent.StructuredTaskScope<T, R, R_X> open(java.util.concurrent.StructuredTaskScope$Joiner<? super T, ? extends R, R_X>);
  public static <T> java.util.concurrent.StructuredTaskScope<T, java.lang.Void, java.util.concurrent.ExecutionException> open(java.util.function.UnaryOperator<java.util.concurrent.StructuredTaskScope$Configuration>);
  public static <T> java.util.concurrent.StructuredTaskScope<T, java.lang.Void, java.util.concurrent.ExecutionException> open();
  public abstract <U extends T> java.util.concurrent.StructuredTaskScope$Subtask<U> fork(java.util.concurrent.Callable<? extends U>);
  public abstract <U extends T> java.util.concurrent.StructuredTaskScope$Subtask<U> fork(java.lang.Runnable);
  public abstract R join() throws R_X, java.lang.InterruptedException;
  public abstract boolean isCancelled();
  public abstract void close();
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Joiner<T, R, R_X extends java.lang.Throwable> {
  public default boolean onFork(java.util.concurrent.StructuredTaskScope$Subtask<T>);
  public default boolean onComplete(java.util.concurrent.StructuredTaskScope$Subtask<T>);
  public abstract R result() throws R_X;
  public abstract R timeout() throws R_X;
  public static <T, R_X extends java.lang.Throwable> java.util.concurrent.StructuredTaskScope$Joiner<T, java.util.List<T>, R_X> allSuccessfulOrThrow(java.util.function.Function<java.lang.Throwable, R_X>);
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.util.List<T>, java.util.concurrent.ExecutionException> allSuccessfulOrThrow();
  public static <T, R_X extends java.lang.Throwable> java.util.concurrent.StructuredTaskScope$Joiner<T, T, R_X> anySuccessfulOrThrow(java.util.function.Function<java.lang.Throwable, R_X>);
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, T, java.util.concurrent.ExecutionException> anySuccessfulOrThrow();
  public static <T, R_X extends java.lang.Throwable> java.util.concurrent.StructuredTaskScope$Joiner<T, java.lang.Void, R_X> awaitAllSuccessfulOrThrow(java.util.function.Function<java.lang.Throwable, R_X>);
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.lang.Void, java.util.concurrent.ExecutionException> awaitAllSuccessfulOrThrow();
  public static <T> java.util.concurrent.StructuredTaskScope$Joiner<T, java.util.List<java.util.concurrent.StructuredTaskScope$Subtask<T>>, java.lang.RuntimeException> allUntil(java.util.function.Predicate<? super java.util.concurrent.StructuredTaskScope$Subtask<T>>);
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Subtask<T> extends java.util.function.Supplier<T> {
  public abstract java.util.concurrent.StructuredTaskScope$Subtask$State state();
  public abstract T get();
  public abstract java.lang.Throwable exception();
}
Compiled from "StructuredTaskScope.java"
public interface java.util.concurrent.StructuredTaskScope$Configuration {
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withThreadFactory(java.util.concurrent.ThreadFactory);
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withName(java.lang.String);
  public abstract java.util.concurrent.StructuredTaskScope$Configuration withTimeout(java.time.Duration);
}
Compiled from "ScopedValue.java"
public final class java.lang.ScopedValue<T> {
  static java.util.function.IntSupplier hashGenerator;
  static final boolean $assertionsDisabled;
  public int hashCode();
  public static <T> java.lang.ScopedValue$Carrier where(java.lang.ScopedValue<T>, T);
  public static <T> java.lang.ScopedValue<T> newInstance();
  public T get();
  public boolean isBound();
  public T orElse(T);
  public <X extends java.lang.Throwable> T orElseThrow(java.util.function.Supplier<? extends X>) throws X;
  int bitmask();
  static boolean containsAll(int, int);
  static {};
}
Compiled from "ScopedValue.java"
public final class java.lang.ScopedValue$Carrier {
  final int bitmask;
  final java.lang.ScopedValue<?> key;
  final java.lang.Object value;
  final java.lang.ScopedValue$Carrier prev;
  java.lang.ScopedValue$Carrier(java.lang.ScopedValue<?>, java.lang.Object, java.lang.ScopedValue$Carrier);
  public <T> java.lang.ScopedValue$Carrier where(java.lang.ScopedValue<T>, T);
  static <T> java.lang.ScopedValue$Carrier of(java.lang.ScopedValue<T>, T);
  java.lang.Object get();
  java.lang.ScopedValue<?> getKey();
  public <T> T get(java.lang.ScopedValue<T>);
  public <R, X extends java.lang.Throwable> R call(java.lang.ScopedValue$CallableOp<? extends R, X>) throws X;
  public void run(java.lang.Runnable);
}
Compiled from "Thread.java"
public interface java.lang.Thread$Builder {
  public abstract java.lang.Thread$Builder name(java.lang.String);
  public abstract java.lang.Thread$Builder name(java.lang.String, long);
  public abstract java.lang.Thread$Builder inheritInheritableThreadLocals(boolean);
  public abstract java.lang.Thread$Builder uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public abstract java.lang.Thread unstarted(java.lang.Runnable);
  public abstract java.lang.Thread start(java.lang.Runnable);
  public abstract java.util.concurrent.ThreadFactory factory();
}
Compiled from "Thread.java"
public interface java.lang.Thread$Builder$OfVirtual extends java.lang.Thread$Builder {
  public abstract java.lang.Thread$Builder$OfVirtual name(java.lang.String);
  public abstract java.lang.Thread$Builder$OfVirtual name(java.lang.String, long);
  public abstract java.lang.Thread$Builder$OfVirtual inheritInheritableThreadLocals(boolean);
  public abstract java.lang.Thread$Builder$OfVirtual uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public default java.lang.Thread$Builder uncaughtExceptionHandler(java.lang.Thread$UncaughtExceptionHandler);
  public default java.lang.Thread$Builder inheritInheritableThreadLocals(boolean);
  public default java.lang.Thread$Builder name(java.lang.String, long);
  public default java.lang.Thread$Builder name(java.lang.String);
}
Compiled from "ExecutorService.java"
public interface java.util.concurrent.ExecutorService extends java.util.concurrent.Executor,java.lang.AutoCloseable {
  public abstract void shutdown();
  public abstract java.util.List<java.lang.Runnable> shutdownNow();
  public abstract boolean isShutdown();
  public abstract boolean isTerminated();
  public abstract boolean awaitTermination(long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException;
  public abstract <T> java.util.concurrent.Future<T> submit(java.util.concurrent.Callable<T>);
  public abstract <T> java.util.concurrent.Future<T> submit(java.lang.Runnable, T);
  public abstract java.util.concurrent.Future<?> submit(java.lang.Runnable);
  public abstract <T> java.util.List<java.util.concurrent.Future<T>> invokeAll(java.util.Collection<? extends java.util.concurrent.Callable<T>>) throws java.lang.InterruptedException;
  public abstract <T> java.util.List<java.util.concurrent.Future<T>> invokeAll(java.util.Collection<? extends java.util.concurrent.Callable<T>>, long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException;
  public abstract <T> T invokeAny(java.util.Collection<? extends java.util.concurrent.Callable<T>>) throws java.lang.InterruptedException, java.util.concurrent.ExecutionException;
  public abstract <T> T invokeAny(java.util.Collection<? extends java.util.concurrent.Callable<T>>, long, java.util.concurrent.TimeUnit) throws java.lang.InterruptedException, java.util.concurrent.ExecutionException, java.util.concurrent.TimeoutException;
  public default void close();
}
Compiled from "Executors.java"
public final class java.util.concurrent.Executors {
  public static java.util.concurrent.ExecutorService newFixedThreadPool(int);
  public static java.util.concurrent.ExecutorService newWorkStealingPool(int);
  public static java.util.concurrent.ExecutorService newWorkStealingPool();
  public static java.util.concurrent.ExecutorService newFixedThreadPool(int, java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newSingleThreadExecutor();
  public static java.util.concurrent.ExecutorService newSingleThreadExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newCachedThreadPool();
  public static java.util.concurrent.ExecutorService newCachedThreadPool(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newThreadPerTaskExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService newVirtualThreadPerTaskExecutor();
  public static java.util.concurrent.ScheduledExecutorService newSingleThreadScheduledExecutor();
  public static java.util.concurrent.ScheduledExecutorService newSingleThreadScheduledExecutor(java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ScheduledExecutorService newScheduledThreadPool(int);
  public static java.util.concurrent.ScheduledExecutorService newScheduledThreadPool(int, java.util.concurrent.ThreadFactory);
  public static java.util.concurrent.ExecutorService unconfigurableExecutorService(java.util.concurrent.ExecutorService);
  public static java.util.concurrent.ScheduledExecutorService unconfigurableScheduledExecutorService(java.util.concurrent.ScheduledExecutorService);
  public static java.util.concurrent.ThreadFactory defaultThreadFactory();
  public static java.util.concurrent.ThreadFactory privilegedThreadFactory();
  public static <T> java.util.concurrent.Callable<T> callable(java.lang.Runnable, T);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.lang.Runnable);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.security.PrivilegedAction<?>);
  public static java.util.concurrent.Callable<java.lang.Object> callable(java.security.PrivilegedExceptionAction<?>);
  public static <T> java.util.concurrent.Callable<T> privilegedCallable(java.util.concurrent.Callable<T>);
  public static <T> java.util.concurrent.Callable<T> privilegedCallableUsingCurrentClassLoader(java.util.concurrent.Callable<T>);
}
```
