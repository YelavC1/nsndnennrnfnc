package org.telegram.messenger;

/** Probe-only subset of the callback contracts exposed by Telegram's Utilities class. */
public final class Utilities {
    private Utilities() {}
    public interface Callback<T> { void run(T value); }
    public interface Callback2<A, B> { void run(A first, B second); }
    public interface Callback3<A, B, C> { void run(A first, B second, C third); }
    public interface CallbackReturn<R> { R run(); }
    public interface Callback3Return<R, A, B, C> { R run(A a, B b, C c); }
}
