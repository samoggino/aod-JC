package com.zoffcc.applications.aod;

import java.util.HashSet;

/**
 * Tracks the notifications that take over the screen -- an incoming call
 * or an alarm, recognised by the presence of a fullScreenIntent. While
 * any of them is active the AOD overlay must step aside: our window is
 * an accessibility overlay, which sits above every app window, so the
 * calling screen can only become visible when we hide ourselves.
 *
 * Pure key set, host tested. The notification listener feeds it (before
 * any app filtering -- an excluded app's incoming call still owns the
 * screen); the overlay service only sees the resulting boolean.
 */
public final class TakeoverGate
{
    private final HashSet<String> keys = new HashSet<>();

    /**
     * @return true when this changed the active state (first key added)
     */
    public boolean add(String key)
    {
        if (key == null) { return false; }
        boolean before = !keys.isEmpty();
        keys.add(key);
        return !before && !keys.isEmpty();
    }

    /**
     * @return true when this changed the active state (last key removed)
     */
    public boolean remove(String key)
    {
        if (key == null) { return false; }
        boolean before = !keys.isEmpty();
        keys.remove(key);
        return before && keys.isEmpty();
    }

    public boolean active() { return !keys.isEmpty(); }

    public void clear() { keys.clear(); }
}
