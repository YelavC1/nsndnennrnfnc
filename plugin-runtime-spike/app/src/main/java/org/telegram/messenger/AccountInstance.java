package org.telegram.messenger;

/**
 * Probe-only class-presence shim for the pinned ExteraGram Python SDK.
 *
 * The SDK imports this Telegram host type while loading client utilities.
 * The probe never invokes account operations; production must use the real
 * AccountInstance implementation from the Opexless Telegram DEX.
 */
public final class AccountInstance {
    private AccountInstance() {
    }
}
