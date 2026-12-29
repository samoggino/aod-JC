package com.zoffcc.applications.aod;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Notification;
import android.app.Person;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.os.Bundle;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The photo of a chat that comes with its messages. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ChatPhotoTest
{
    private final Context c = ApplicationProvider.getApplicationContext();
    private final Person me = new Person.Builder().setName("me").build();

    private Bundle chat(Person... senders)
    {
        Notification.MessagingStyle style = new Notification.MessagingStyle(me);
        long at = 0;
        for (Person p : senders) { style.addMessage("text", ++at, p); }
        return new Notification.Builder(c, "dm").setSmallIcon(android.R.drawable.ic_dialog_email)
                .setStyle(style).build().extras;
    }

    private Person person(String name, int icon)
    {
        Person.Builder b = new Person.Builder().setName(name);
        if (icon != 0) { b.setIcon(Icon.createWithResource("x", icon)); }
        return b.build();
    }

    @Test
    public void theNewestSenderWithAPhotoWins()
    {
        assertEquals(12, ChatPhoto.sender(chat(person("a", 11), person("b", 12))).getResId());
        // the user's own reply (no sender) and a sender without photo are skipped
        assertEquals(11, ChatPhoto.sender(chat(person("a", 11), person("b", 0), null)).getResId());
    }

    @Test
    public void noPhotoNoIcon()
    {
        assertNull(ChatPhoto.sender(null));
        assertNull(ChatPhoto.sender(new Bundle()));
        assertNull(ChatPhoto.sender(chat(person("a", 0))));
    }
}
