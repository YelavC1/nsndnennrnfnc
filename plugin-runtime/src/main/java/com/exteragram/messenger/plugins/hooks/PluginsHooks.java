package com.exteragram.messenger.plugins.hooks;

import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

/** Host dispatch contract consumed by the pinned ExteraGram SDK. */
public interface PluginsHooks {
    TLObject executePreRequestHook(String requestName, int account, TLObject request);
    PostRequestResult executePostRequestHook(
            String requestName, int account, TLObject response, TLRPC.TL_error error);
    TLRPC.Update executeUpdateHook(String updateName, int account, TLRPC.Update update);
    TLRPC.Updates executeUpdatesHook(String containerName, int account, TLRPC.Updates updates);
    SendMessagesHelper.SendMessageParams executeSendMessageHook(
            int account, SendMessagesHelper.SendMessageParams params);

    final class PostRequestResult {
        public TLObject response;
        public TLRPC.TL_error error;
        public PostRequestResult(TLObject response, TLRPC.TL_error error) {
            this.response = response;
            this.error = error;
        }
    }
}
