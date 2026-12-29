package com.zoffcc.applications.aod;

import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** The line about the last chat of each app. */
public class ChatSeenTest
{
    @After
    public void forget() { ChatSeen.forget(); }

    @Test
    public void anOrdinaryChatDoesNotHideAPriorityOne()
    {
        ChatSeen priority = new ChatSeen(2, true, ChatSeen.NONE);
        ChatSeen.saw("x", new ChatSeen(1, false, ChatSeen.NONE));
        ChatSeen.saw("x", priority);
        ChatSeen.saw("x", new ChatSeen(3, false, ChatSeen.NONE));
        assertSame(priority, ChatSeen.all().get("x"));
    }

    @Test
    public void onlyAFewAppsAreKept()
    {
        for (int i = 0; i < 20; i++) { ChatSeen.saw("p" + i, new ChatSeen(i, true, ChatSeen.LOADED)); }
        assertTrue(ChatSeen.all().size() <= 6);
        assertTrue(ChatSeen.all().containsKey("p19"));
    }
}
