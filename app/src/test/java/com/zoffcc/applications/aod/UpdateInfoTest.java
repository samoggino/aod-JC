package com.zoffcc.applications.aod;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.net.URL;

@RunWith(RobolectricTestRunner.class)
public class UpdateInfoTest
{
    private static final String SHA = "ab".repeat(32);

    private static String json(String file, String sha)
    {
        return "{\"versionCode\":100078,\"versionName\":\"1.1.5\",\"file\":\"" + file +
                "\",\"size\":10,\"sha256\":\"" + sha + "\",\"notes\":[\"one\",\"two\"]}";
    }

    @Test
    public void readsTheFile() throws Exception
    {
        UpdateInfo i = UpdateInfo.parse(json("aod-100078.apk", SHA));
        assertEquals("- one\n- two", i.notes);
        assertTrue(i.newerThan(100077));
        assertFalse(i.newerThan(100078));
        assertFalse(i.newerThan(100079));
    }

    @Test
    public void refusesPathsAndBadHashes()
    {
        assertThrows(JSONException.class, () -> UpdateInfo.parse(json("../x.apk", SHA)));
        assertThrows(JSONException.class, () -> UpdateInfo.parse(json("https://evil/x.apk", SHA)));
        assertThrows(JSONException.class, () -> UpdateInfo.parse(json("x.apk", "12")));
        assertThrows(JSONException.class, () -> UpdateInfo.parse("{}"));
    }

    @Test
    public void takesTheApkFromItsCommit() throws Exception
    {
        String json = json("aod.apk", SHA);
        String commit = "0123456789".repeat(4);
        assertEquals("aggiornamenti", UpdateInfo.parse(json).commit);
        assertEquals(commit, UpdateInfo.parse(json.replace("{", "{\"commit\":\"" + commit + "\",")).commit);
        assertThrows(JSONException.class, () -> UpdateInfo.parse(json.replace("{", "{\"commit\":\"../../x\",")));
    }

    @Test
    public void onlyGithubOverHttps() throws Exception
    {
        assertTrue(UpdateNet.github(new URL("https://github.com/a")));
        assertTrue(UpdateNet.github(new URL("https://release-assets.githubusercontent.com/a")));
        assertFalse(UpdateNet.github(new URL("http://github.com/a")));
        assertFalse(UpdateNet.github(new URL("https://evilgithubusercontent.com/a")));
        assertFalse(UpdateNet.github(new URL("https://github.com.evil.org/a")));
        assertFalse(UpdateNet.github(new URL("https://github.com@evil.org/a")));
    }
}
