package org.telegram.messenger;

/** Probe-only subset of the Telegram account-selection API used by client_utils. */
public final class UserConfig {
    public static volatile int selectedAccount = 0;

    private UserConfig() {
    }
}
