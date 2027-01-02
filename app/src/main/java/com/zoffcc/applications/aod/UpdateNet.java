package com.zoffcc.applications.aod;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The only class that may use the network; the build fails if another one
 * does (gradle/privacy-guard.gradle, tools/check_apk_privacy.py). It can do
 * two things: fetch versione.json and fetch the APK named in it, both from
 * the branch "aggiornamenti" of this repository. Plain GETs, nothing is sent along.
 * res/xml/network_security.xml makes Android refuse any host but GitHub's.
 */
final class UpdateNet
{
    interface Progress
    {
        void at(int percent);
    }

    private static final String UPDATES =
            "https://raw.githubusercontent.com/samoggino/owlways-on/";
    private static final int MAX_INFO = 64 * 1024;

    /** Runs on a worker thread. */
    static String info() throws IOException
    {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        get(UpdateInfo.BRANCH + "/apk/versione.json", out, MAX_INFO, null);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Downloads the APK and checks its size and SHA-256. */
    static void apk(UpdateInfo info, File to, Progress progress) throws IOException
    {
        MessageDigest digest;
        try
        {
            digest = MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IOException(e);
        }
        long n;
        try (OutputStream out = new DigestOutputStream(new FileOutputStream(to), digest))
        {
            n = get(info.commit + "/apk/" + info.file, out, info.size, progress);
        }
        if (n != info.size)
        {
            throw new IOException("incomplete download");
        }
        if (!hex(digest.digest()).equals(info.sha256))
        {
            throw new IOException("checksum mismatch");
        }
    }

    static String hex(byte[] bytes)
    {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes)
        {
            s.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return s.toString();
    }

    static boolean github(URL url)
    {
        String host = url.getHost();
        return "https".equals(url.getProtocol()) &&
                (host.equals("github.com") || host.endsWith(".githubusercontent.com"));
    }

    private static long get(String path, OutputStream out, long max, Progress progress) throws IOException
    {
        URL url = new URL(UPDATES + path);
        // GitHub may answer with a redirect to another of its hosts
        for (int hop = 0; hop < 5; hop++)
        {
            if (!github(url))
            {
                throw new IOException("not GitHub: " + url.getHost());
            }
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            try
            {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setUseCaches(false);
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 307 || code == 308)
                {
                    url = new URL(url, c.getHeaderField("Location"));
                    continue;
                }
                if (code != 200)
                {
                    throw new IOException("HTTP " + code);
                }
                try (InputStream in = c.getInputStream())
                {
                    return copy(in, out, max, progress);
                }
            }
            finally
            {
                c.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }

    private static long copy(InputStream in, OutputStream out, long max, Progress progress) throws IOException
    {
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        int shown = -1;
        int n;
        while ((n = in.read(buf)) > 0)
        {
            total += n;
            if (total > max)
            {
                throw new IOException("larger than announced");
            }
            out.write(buf, 0, n);
            int percent = (int) (total * 100 / max);
            if (progress != null && percent != shown)
            {
                shown = percent;
                progress.at(percent);
            }
        }
        return total;
    }

    private UpdateNet()
    {
    }
}
