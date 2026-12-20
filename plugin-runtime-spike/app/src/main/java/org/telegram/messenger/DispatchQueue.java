package org.telegram.messenger;

/**
 * Probe-only class-presence shim for the pinned ExteraGram Python SDK.
 *
 * The SDK imports DispatchQueue from the Telegram host while loading
 * client_utils. Queue execution is not exercised by this dependency probe.
 * Production must use the real DispatchQueue implementation from the host DEX.
 */
public class DispatchQueue {
}

/*
 * This class exists only in com.opexless.pluginprobe. The release host must
 * resolve org.telegram.messenger.DispatchQueue from the real Telegram DEX.
 */
