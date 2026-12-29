package com.zoffcc.applications.aod;

import android.content.Context;
import android.content.res.Resources;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits the one title of Now Playing ("Umbrella by Rihanna") into song and
 * artist, for two lines like on the Pixel's lock screen. The phone builds it
 * from a translated pattern, so that pattern is asked for first.
 */
final class SongText
{
    private SongText() {}

    /** The pattern in the Now Playing app: %1$s is the song, %2$s the artist. */
    private static final String FORMAT = "song_format_string";

    /** Without the pattern: the word between song and artist, by language. */
    private static String joint(String language)
    {
        switch (language)
        {
            case "it": return "di";
            case "de": return "von";
            case "fr": case "es": return "de";
            case "pt": return "de";
            case "nl": return "van";
            case "sv": case "da": case "no": case "nb": return "av";
            default: return "by";
        }
    }

    /** Song and artist; the artist is null when the text cannot be split. */
    static String[] split(Context c, String text)
    {
        List<String> formats = new ArrayList<>();
        for (String pkg : new String[]{NowPlaying.PKG_APP, NowPlaying.PKG_SYSTEM})
        {
            try
            {
                Resources r = c.getPackageManager().getResourcesForApplication(pkg);
                int id = r.getIdentifier(FORMAT, "string", pkg);
                if (id != 0) { formats.add(r.getString(id)); }
            }
            catch (Exception ignored) {}
        }
        String word = joint(Locale.getDefault().getLanguage());
        formats.add("%1$s " + word + " %2$s");
        if (!"by".equals(word)) { formats.add("%1$s by %2$s"); }
        return split(text, formats);
    }

    static String[] split(String text, List<String> formats)
    {
        for (String f : formats)
        {
            int song = f.indexOf("%1$s");
            int artist = f.indexOf("%2$s");
            if (song < 0 || artist < 0) { continue; }
            int first = Math.min(song, artist);
            int second = Math.max(song, artist);
            String between = f.substring(first + 4, second);
            if (between.trim().isEmpty()) { continue; }
            // the first group takes all it can: "Stand by Me by Ben E. King"
            Matcher m = Pattern.compile(Pattern.quote(f.substring(0, first)) + "(.+)"
                    + Pattern.quote(between) + "(.+)" + Pattern.quote(f.substring(second + 4)),
                    Pattern.DOTALL).matcher(text);
            if (!m.matches()) { continue; }
            String a = m.group(1).trim();
            String b = m.group(2).trim();
            if (a.isEmpty() || b.isEmpty()) { continue; }
            return song < artist ? new String[]{a, b} : new String[]{b, a};
        }
        return new String[]{text, null};
    }
}
