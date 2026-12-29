package com.zoffcc.applications.aod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the app saw of the last chat of each app, for the line in the settings
 * that explains a missing photo: when, whether Android calls it a priority
 * chat and whether its photo could be used. No name, no text, no image;
 * in memory only.
 */
final class ChatSeen
{
    static final int NONE = 0;
    static final int LOADED = 1;
    static final int FAILED = 2;
    /** found with the message, not as the large icon (ChatPhoto) */
    static final int SENDER = 3;
    /** as SENDER, and the chat's bubble has an icon too: a source that needs no message */
    static final int SENDER_OR_BUBBLE = 4;

    final long at;
    final boolean priority;
    final int photo;

    ChatSeen(long at, boolean priority, int photo)
    {
        this.at = at;
        this.priority = priority;
        this.photo = photo;
    }

    private static final int MAX = 6;
    private static final LinkedHashMap<String, ChatSeen> SEEN = new LinkedHashMap<>();

    static synchronized void saw(String pkg, ChatSeen now)
    {
        ChatSeen old = SEEN.get(pkg);
        // an ordinary chat does not hide what is known about a priority one
        if (old != null && old.priority && !now.priority) { return; }
        SEEN.remove(pkg);
        SEEN.put(pkg, now);
        if (SEEN.size() > MAX) { SEEN.remove(SEEN.keySet().iterator().next()); }
    }

    static synchronized Map<String, ChatSeen> all() { return new LinkedHashMap<>(SEEN); }

    static synchronized void forget() { SEEN.clear(); }
}
