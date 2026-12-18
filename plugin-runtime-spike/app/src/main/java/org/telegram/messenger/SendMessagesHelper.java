package org.telegram.messenger;

import org.telegram.tgnet.TLObject;

/** Test-only signature surface for the SendMessageParams overload used by ExteraGram. */
public final class SendMessagesHelper {
    private SendMessagesHelper() {}
    public static class SendMessageParams extends TLObject {}
}
