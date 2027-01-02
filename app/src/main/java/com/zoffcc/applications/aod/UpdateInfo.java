package com.zoffcc.applications.aod;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.regex.Pattern;

/**
 * versione.json, which CI publishes next to the APK (tools/publish_update.py):
 * version, file name, size, SHA-256 and what is new.
 */
public final class UpdateInfo
{
    private static final Pattern FILE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");

    /** Where the updates are published. */
    static final String BRANCH = "aggiornamenti";
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}|" + BRANCH);

    final long versionCode;
    final String versionName;
    /** Plain file name: the address is always built by UpdateNet. */
    final String file;
    /**
     * The commit that holds the APK. GitHub may serve a file of a branch up to
     * five minutes old, so right after a release the old APK could come with
     * the new versione.json; a file of a commit never changes.
     */
    final String commit;
    final long size;
    final String sha256;
    final String notes;

    private UpdateInfo(JSONObject o) throws JSONException
    {
        versionCode = o.getLong("versionCode");
        versionName = o.getString("versionName");
        file = o.getString("file");
        commit = o.optString("commit", BRANCH);
        size = o.getLong("size");
        sha256 = o.getString("sha256");
        if (!FILE.matcher(file).matches() || !COMMIT.matcher(commit).matches() ||
                !SHA.matcher(sha256).matches() || size <= 0)
        {
            throw new JSONException("bad versione.json");
        }
        StringBuilder s = new StringBuilder();
        JSONArray list = o.optJSONArray("notes");
        for (int i = 0; list != null && i < list.length(); i++)
        {
            s.append(i > 0 ? "\n" : "").append("- ").append(list.getString(i));
        }
        notes = s.toString();
    }

    static UpdateInfo parse(String json) throws JSONException
    {
        return new UpdateInfo(new JSONObject(json));
    }

    boolean newerThan(long installed)
    {
        return versionCode > installed;
    }
}
