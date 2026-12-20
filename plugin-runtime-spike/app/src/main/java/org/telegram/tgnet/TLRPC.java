package org.telegram.tgnet;

/**
 * Test-only subset of Telegram's generated RPC model types.
 *
 * These nested names satisfy import-time annotations in the pinned
 * ExteraGram client_utils module. The dependency probe does not construct
 * or send these objects. Production must resolve the real Telegram TLRPC
 * definitions from the Opexless host DEX; never package this shim there.
 */
public final class TLRPC {
    private TLRPC() {}

    public static class TL_error extends TLObject {}
    public static class Update {}
    public static class Updates {}

    // Referenced by client_utils function annotations and helper bodies.
    public static class TL_photo {}
    public static class TL_document {}
    public static class TL_documentAttributeFilename {}
    public static class TL_documentAttributeVideo {}
    public static class TL_documentAttributeAudio {}
}
