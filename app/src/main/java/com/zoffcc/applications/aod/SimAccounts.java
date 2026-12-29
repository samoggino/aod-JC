package com.zoffcc.applications.aod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * Test only: fake priority chats of X (Twitter) accounts the user types in,
 * shown while "Simulate icons" is on. One more fake X notification is not a
 * priority chat, so the "priority conversations only" star can be seen working.
 *
 * Nothing here comes from a real notification, and the app has no network:
 * the avatar is a colored disc with the initial of the account.
 */
final class SimAccounts
{
    static final String PKG = "com.twitter.android";
    static final int MAX = 6;
    private static final String KEY = "simx|";
    private static final HashMap<String, Bitmap> AVATARS = new HashMap<>();

    private SimAccounts() {}

    /** "@nasa, Other_1" gives nasa and Other_1: what an X name may contain, no doubles. */
    static List<String> parse(String text)
    {
        List<String> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        if (text == null) { return out; }
        for (String s : text.split("[^A-Za-z0-9_]+"))
        {
            String low = s.toLowerCase(Locale.ROOT);
            if (s.isEmpty() || s.length() > 15 || seen.contains(low)) { continue; }
            if (out.size() >= MAX) { break; }
            seen.add(low);
            out.add(s);
        }
        return out;
    }

    /** The fake notifications, filtered and grouped by the options real ones go through. */
    static List<NotificationItem> items(Context c)
    {
        List<NotificationItem> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean separate = Prefs.iconPriorityConvo(c);
        for (String name : parse(Prefs.simAccounts(c)))
        {
            NotificationItem it = fake(c, name, now - out.size() * 1000L);
            if (separate)
            {
                int h = (KEY + name.toLowerCase(Locale.ROOT)).hashCode();
                it.convo = h == 0 ? 1 : h;
            }
            out.add(it);
        }
        if (!out.isEmpty() && !Prefs.priorityOnly(c, PKG))
        {
            out.add(fake(c, "", now - 30000L));   // a like, say: no priority chat
        }
        return out;
    }

    private static NotificationItem fake(Context c, String name, long time)
    {
        NotificationItem it = new NotificationItem();
        it.pkg = PKG;
        it.key = KEY + name;
        it.postTime = time;
        it.number = 1;
        int own = Prefs.appColor(c, PKG);
        it.color = own != Color.TRANSPARENT ? own : Prefs.color(c);
        return it;
    }

    static boolean isFake(NotificationItem it)
    {
        return it.key != null && it.key.startsWith(KEY);
    }

    static synchronized Bitmap avatar(NotificationItem it)
    {
        String name = it.key.substring(KEY.length()).toLowerCase(Locale.ROOT);
        if (name.isEmpty()) { return null; }
        Bitmap b = AVATARS.get(name);
        if (b == null)
        {
            b = draw(name);
            AVATARS.put(name, b);
        }
        return b;
    }

    private static Bitmap draw(String name)
    {
        int px = ConversationAvatars.PX;
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.HSVToColor(new float[] {Math.floorMod(name.hashCode(), 360), 0.6f, 0.8f}));
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, p);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(px * 0.55f);
        p.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(name.substring(0, 1).toUpperCase(Locale.ROOT), px / 2f,
                px / 2f - (p.ascent() + p.descent()) / 2f, p);
        return b;
    }
}
