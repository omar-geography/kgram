package org.telegram.messenger;

/**
 * Pure, deterministic policy for features that must not change Telegram's normal
 * behavior for messages outside the local archive/burn flows.
 */
public final class LocalDataPolicy {
    private LocalDataPolicy() {
    }

    public static final int TOMBSTONE_REMOTE_DELETED = 1;
    public static final int TOMBSTONE_BURNED = 2;

    /** Remote delete events never authorize removing an incoming local copy. */
    public static boolean preserveIncomingCopy(long dialogId, boolean outgoing, long selfId, boolean localUserAction) {
        return GhostMode.keepDeleted() && !localUserAction && dialogId != 0 && !outgoing && dialogId != selfId;
    }

    /** A local copy remains addressable after the remote message becomes a tombstone. */
    public static boolean keepLocalArchiveEntry(boolean archived, int tombstoneState) {
        return archived || tombstoneState == TOMBSTONE_REMOTE_DELETED || tombstoneState == TOMBSTONE_BURNED;
    }

    /** Burn is offered only for Telegram's already-ephemeral media types. */
    public static boolean canBurnMedia(boolean voiceOnce, boolean roundOnce, int ttlSeconds) {
        return voiceOnce || roundOnce || ttlSeconds > 0;
    }

    /** A publisher's no-forwards flag does not hide the local story download affordance. */
    public static boolean canDownloadStoryLocally(boolean hasMedia, boolean publisherDisallowsSaving) {
        return hasMedia;
    }

    /**
     * Keeps an action sheet from being laid over the spoiler text bounds. The caller may
     * use the returned side to place the sheet; no text layout is changed.
     */
    public static int menuSide(float viewWidth, float spoilerLeft, float spoilerRight, float menuWidth, boolean rtl) {
        float leftSpace = spoilerLeft;
        float rightSpace = viewWidth - spoilerRight;
        if (rightSpace >= menuWidth && rightSpace >= leftSpace) {
            return 1;
        }
        if (leftSpace >= menuWidth) {
            return -1;
        }
        return rtl ? -1 : 1;
    }
}
