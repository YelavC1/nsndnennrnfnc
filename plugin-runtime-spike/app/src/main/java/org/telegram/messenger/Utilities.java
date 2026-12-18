package org.telegram.messenger;

/** Minimal callback interface used by the SDK's Java proxy layer. */
public final class Utilities {
    private Utilities() {}
    public interface Callback3Return<R, A, B, C> {
        R run(A a, B b, C c);
    }
}
