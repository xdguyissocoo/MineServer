package com.antigem.mineserver;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Downloads official Paper, Geyser and Floodgate jars so Java + Bedrock crossplay works. */
public class Downloader {
    public interface Callback {
        void onProgress(String message);
        void onDone(boolean success, String message);
    }

    private static final String PAPER_API = "https://api.papermc.io/v2/projects/paper";
    private static final String GEYSER_API = "https://download.geysermc.org/v2/projects/geyser/versions/latest/builds/latest/downloads/spigot";
    private static final String FLOODGATE_API = "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/spigot";

    private final ServerManager mgr;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());

    public Downloader(ServerManager mgr, Prefs prefs) {
        this.mgr = mgr;
        this.prefs = prefs;
    }

    public void downloadPaperAndCrossplay(final Callback cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    post(cb, "Fetching latest Paper version...");
                    String versionsJson = httpGet(PAPER_API);
                    JSONArray versions = new JSONObject(versionsJson).getJSONArray("versions");
                    List<String> sorted = new ArrayList<String>();
                    for (int i = 0; i < versions.length(); i++) sorted.add(versions.getString(i));
                    Collections.sort(sorted, new java.util.Comparator<String>() {
                        public int compare(String a, String b) { return versionCompare(b, a); }
                    });
                    String version = sorted.isEmpty() ? "1.21.1" : sorted.get(0);

                    post(cb, "Finding latest Paper build for " + version + "...");
                    String buildsJson = httpGet(PAPER_API + "/versions/" + version + "/builds");
                    JSONArray builds = new JSONObject(buildsJson).getJSONArray("builds");
                    JSONObject latest = builds.getJSONObject(builds.length() - 1);
                    int build = latest.getInt("build");
                    String jar = latest.getJSONObject("downloads").getJSONObject("application").getString("name");

                    String url = PAPER_API + "/versions/" + version + "/builds/" + build + "/downloads/" + jar;
                    File dir = mgr.javaDir();
                    File target = new File(dir, "paper-" + version + "-" + build + ".jar");
                    if (!target.exists()) {
                        post(cb, "Downloading Paper " + version + " build " + build + " (~45 MB)...");
                        download(url, target, cb);
                    }
                    prefs.setJarName(target.getName());
                    mgr.writeEula(dir);
                    mgr.applyJavaServerProperties(dir);
                    mgr.writeOps(dir);
                    mgr.writeWhitelist(dir);
                    mgr.log("Paper ready: " + target.getName());

                    post(cb, "Downloading Geyser (Bedrock bridge)...");
                    download(GEYSER_API, new File(mgr.pluginsDir(), "Geyser-Spigot.jar"), cb);
                    mgr.log("Geyser ready. Bedrock players can join on UDP port 19132.");

                    post(cb, "Downloading Floodgate (cracked Bedrock auth)...");
                    download(FLOODGATE_API, new File(mgr.pluginsDir(), "floodgate-spigot.jar"), cb);
                    mgr.log("Floodgate ready.");

                    done(cb, true, "Paper " + version + " + Geyser + Floodgate installed! Start the server now.");
                } catch (final Exception e) {
                    done(cb, false, "Download failed: " + e.getMessage());
                }
            }
        }, "mineserver-download").start();
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "MineServer-Android/1.0");
        InputStream in = conn.getInputStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    private void download(String urlStr, File dest, Callback cb) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "MineServer-Android/1.0");
        conn.setInstanceFollowRedirects(true);
        int code = conn.getResponseCode();
        if (code >= 400) throw new Exception("HTTP " + code + " for " + urlStr);
        long total = conn.getContentLength();
        InputStream in = conn.getInputStream();
        dest.getParentFile().mkdirs();
        File tmp = new File(dest.getAbsolutePath() + ".part");
        OutputStream out = new FileOutputStream(tmp);
        byte[] buf = new byte[16384];
        long got = 0;
        int n;
        int lastPct = -1;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            got += n;
            if (total > 0) {
                int pct = (int) (got * 100 / total);
                if (pct / 10 != lastPct / 10) {
                    lastPct = pct;
                    post(cb, "Downloading " + dest.getName() + "... " + pct + "%");
                }
            }
        }
        out.close();
        in.close();
        conn.disconnect();
        if (!tmp.renameTo(dest)) {
            dest.delete();
            tmp.renameTo(dest);
        }
    }

    private static int versionCompare(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? parseNum(pa[i]) : 0;
            int y = i < pb.length ? parseNum(pb[i]) : 0;
            if (x != y) return x - y;
        }
        return 0;
    }
    private static int parseNum(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) sb.append(c); else break;
        }
        try { return sb.length() == 0 ? 0 : Integer.parseInt(sb.toString()); } catch (Exception e) { return 0; }
    }

    private void post(final Callback cb, final String msg) {
        main.post(new Runnable() { public void run() { cb.onProgress(msg); } });
    }
    private void done(final Callback cb, final boolean ok, final String msg) {
        main.post(new Runnable() { public void run() { cb.onDone(ok, msg); } });
    }
}
