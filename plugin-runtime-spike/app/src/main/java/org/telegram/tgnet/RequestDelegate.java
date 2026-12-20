package org.telegram.tgnet;

/** Probe-only callback contract matching the pinned SDK's Telegram RPC bridge. */
public interface RequestDelegate {
    void run(TLObject response, TLRPC.TL_error error);
}
