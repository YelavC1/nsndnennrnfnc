package org.telegram.messenger;

/** Probe-only type shim for the pinned SDK's Telegram notification callback. */
public class NotificationCenter {
    public interface NotificationCenterDelegate {
        void didReceivedNotification(int id, int account, Object... args);
    }
}
