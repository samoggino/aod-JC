package com.zoffcc.applications.aod;

import android.app.Person;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Parcelable;

/**
 * The sender's photo of a priority chat whose app sets no large icon.
 *
 * TEMPORARY PRIVACY EXCEPTION (owner's decision, Dec 2026), to be removed once
 * the photo can be had without opening messages: such an app attaches the
 * photo to each message instead. This is the only place that opens those
 * messages, only for conversations the user marked as priority and only while
 * their separate icons are on. Of each message it takes the sender's icon, an
 * image; text, name and address are never requested. The build guard keeps
 * the reads inside this file and allows each once. See PRIVACY.md.
 */
final class ChatPhoto
{
    private ChatPhoto() {}

    /** The icon of the newest message whose sender has one, or null. */
    static Icon sender(Bundle extras)
    {
        Parcelable[] messages = extras == null ? null : extras.getParcelableArray("android.messages");
        if (messages == null) { return null; }
        for (int i = messages.length - 1; i >= 0; i--)
        {
            if (!(messages[i] instanceof Bundle)) { continue; }
            Bundle one = (Bundle) messages[i];
            Parcelable who = one.getParcelable("sender_person");   // absent on the user's own messages
            Icon icon = who instanceof Person ? ((Person) who).getIcon() : null;
            if (icon != null) { return icon; }
        }
        return null;
    }
}
