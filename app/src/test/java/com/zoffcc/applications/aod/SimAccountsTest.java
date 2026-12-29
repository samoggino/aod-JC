package com.zoffcc.applications.aod;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** The made-up X accounts of the simulation. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SimAccountsTest
{
    private Context c;
    private SharedPreferences p;

    @Before
    public void setUp()
    {
        c = ApplicationProvider.getApplicationContext();
        p = Prefs.get(c);
        p.edit().clear().putString(Prefs.SIM_ACCOUNTS, "nasa,android").commit();
    }

    @Test
    public void namesAreCleanedAndBounded()
    {
        assertEquals(Arrays.asList("nasa", "Other_1"), SimAccounts.parse(" @nasa, @Other_1 ;@NASA"));
        assertTrue(SimAccounts.parse(null).isEmpty());
        assertTrue(SimAccounts.parse("this_name_is_far_too_long").isEmpty());
        assertEquals(SimAccounts.MAX, SimAccounts.parse("a b c d e f g h").size());
    }

    @Test
    public void noAccountsNoItems()
    {
        p.edit().remove(Prefs.SIM_ACCOUNTS).commit();
        assertTrue(SimAccounts.items(c).isEmpty());
    }

    @Test
    public void theStarHidesOnlyTheOrdinaryNotification()
    {
        assertEquals(3, SimAccounts.items(c).size());
        p.edit().putStringSet(Prefs.PRIORITY_ONLY_APPS,
                new HashSet<>(Collections.singletonList(SimAccounts.PKG))).commit();
        assertEquals(2, SimAccounts.items(c).size());
    }

    @Test
    public void accountsAreSeparatedOnlyWithTheOptionOn()
    {
        assertEquals(1, icons());
        p.edit().putBoolean(Prefs.ICON_PRIORITY_CONVO, true).commit();
        assertEquals(3, icons());   // two accounts and the app itself
        List<NotificationItem> items = SimAccounts.items(c);
        assertNotNull(SimAccounts.avatar(items.get(0)));
        assertNull(SimAccounts.avatar(items.get(2)));
    }

    private int icons()
    {
        return AodScene.icons(c, SimAccounts.items(c), new HashMap<>(), false).list.size();
    }
}
