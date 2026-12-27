package com.antigem.mineserver;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

public class ServerManager {
    public interface LogListener { void onLog(String line); void onStatus(boolean running); }

    private static ServerManager instance;
    public static synchronized ServerManager get(Context ctx) {
        if (instance == null) instance = new ServerManager(ctx.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder logBuf = new StringBuilder();
    private final List<LogListener> listeners = new ArrayList<LogListener>();
    private Process process;
    private BufferedWriter stdin;
    private volatile boolean running = false;

    private ServerManager(Context app) {
        this.app = app;
        this.prefs = new Prefs(app);
    }

    public synchronized void addListener(LogListener l) {
        if (!listeners.contains(l)) listeners.add(l);
        l.onStatus(running);
    }
    public synchronized void removeListener(LogListener l) { listeners.remove(l); }

    public synchronized String getLog() { return logBuf.toString(); }
    public synchronized boolean isRunning() { return running; }

    public File baseDir() { return app.getExternalFilesDir("server"); }
    public File javaDir() { File f = new File(baseDir(), "java"); if (!f.exists()) f.mkdirs(); return f; }
    public File bedrockDir() { File f = new File(baseDir(), "bedrock"); if (!f.exists()) f.mkdirs(); return f; }
    public File pluginsDir() { File f = new File(javaDir(), "plugins"); if (!f.exists()) f.mkdirs(); return f; }
    public File modsDir() { File f = new File(javaDir(), "mods"); if (!f.exists()) f.mkdirs(); return f; }

    public File activeDir() { return "bedrock".equals(prefs.serverType()) ? bedrockDir() : javaDir(); }

    public void log(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        final String line = "[" + ts + "] " + msg;
        synchronized (this) {
            logBuf.append(line).append("\n");
            if (logBuf.length() > 60000) logBuf.delete(0, logBuf.length() - 50000);
        }
        main.post(new Runnable() { public void run() { emitLog(line); } });
    }

    private synchronized void emitLog(String line) {
        for (int i = 0; i < listeners.size(); i++) listeners.get(i).onLog(line);
    }
    private void emitStatus(final boolean r) {
        main.post(new Runnable() { public void run() { emitStatusSync(r); } });
    }
    private synchronized void emitStatusSync(boolean r) {
        for (int i = 0; i < listeners.size(); i++) listeners.get(i).onStatus(r);
    }

    public synchronized boolean start() {
        if (running) { log("Server is already running."); return false; }
        try {
            File dir = activeDir();
            dir.mkdirs();
            if ("bedrock".equals(prefs.serverType())) {
                startBedrock(dir);
            } else {
                startJava(dir);
            }
            running = true;
            emitStatus(true);
            log("Server start requested.");
            return true;
        } catch (Exception e) {
            log("Failed to start: " + e.getMessage());
            running = false;
            emitStatus(false);
            return false;
        }
    }

    private void startJava(File dir) throws Exception {
        String jarName = prefs.jarName().trim();
        if (jarName.isEmpty()) jarName = "server.jar";
        File jar = new File(dir, jarName);
        if (!jar.exists()) {
            throw new IOException("Java server jar not found: " + jar.getAbsolutePath() + "\nImport a Paper/Purpur/Fabric server jar in the Plugins/Mods tab.");
        }
        applyJavaServerProperties(dir);
        writeEula(dir);
        writeOps(dir);
        writeWhitelist(dir);

        String java = resolveJava();
        if (java == null) {
            throw new IOException("Java runtime not found. Install Java on the device or set a custom Java path in Settings. (On Android, a compatible JRE like Termux/Ubuntu proot may be required.)");
        }

        List<String> cmd = new ArrayList<String>();
        cmd.add(java);
        cmd.add("-Xms" + Math.max(256, prefs.ramMb() / 2) + "M");
        cmd.add("-Xmx" + Math.max(512, prefs.ramMb()) + "M");
        cmd.add("-jar");
        cmd.add(jar.getAbsolutePath());
        cmd.add("nogui");

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(dir);
        pb.redirectErrorStream(true);
        process = pb.start();
        stdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));
        startReaderThread(process);
        log("Java command: " + join(cmd, " "));
    }

    private void startBedrock(File dir) throws Exception {
        String binName = prefs.jarName().trim();
        if (binName.isEmpty()) binName = "bedrock_server";
        File bin = new File(dir, binName);
        if (!bin.exists()) {
            throw new IOException("Bedrock server binary not found: " + bin.getAbsolutePath() + "\nImport the official bedrock_server for your platform into the server folder and name it '" + binName + "'.");
        }
        try { bin.setExecutable(true, false); } catch (Throwable ignored) {}
        applyBedrockProperties(dir);

        ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath());
        pb.directory(dir);
        pb.redirectErrorStream(true);
        // Bedrock server often needs LD_LIBRARY_PATH=.
        pb.environment().put("LD_LIBRARY_PATH", dir.getAbsolutePath() + ":" + (pb.environment().get("LD_LIBRARY_PATH") == null ? "" : pb.environment().get("LD_LIBRARY_PATH")));
        process = pb.start();
        stdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));
        startReaderThread(process);
        log("Bedrock command: " + bin.getAbsolutePath());
    }

    private void startReaderThread(final Process p) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    String line;
                    while ((line = br.readLine()) != null) {
                        log(line);
                    }
                } catch (Exception e) {
                    log("Reader stopped: " + e.getMessage());
                } finally {
                    int code = -1;
                    try { code = p.waitFor(); } catch (Exception ignored) {}
                    final int fc = code;
                    synchronized (ServerManager.this) {
                        running = false;
                        process = null;
                        stdin = null;
                    }
                    log("Server exited (code " + fc + ").");
                    emitStatus(false);
                }
            }
        }, "server-log-reader");
        t.setDaemon(true);
        t.start();
    }

    public synchronized void stop() {
        if (!running || process == null) { log("Server is not running."); return; }
        try {
            log("Stopping server...");
            sendCommand("stop");
            // For bedrock "stop" works too; give it a moment then destroy if needed.
            final Process p = process;
            Thread killer = new Thread(new Runnable() {
                public void run() {
                    try { Thread.sleep(8000); } catch (InterruptedException ignored) {}
                    try {
                        if (p.isAlive()) {
                            log("Force killing server process...");
                            p.destroy();
                        }
                    } catch (Throwable ignored) {}
                }
            });
            killer.setDaemon(true);
            killer.start();
        } catch (Exception e) {
            log("Stop error: " + e.getMessage());
            try { process.destroy(); } catch (Throwable ignored) {}
        }
    }

    public synchronized void sendCommand(String cmd) {
        if (!running || stdin == null) { log("Cannot send command: server not running."); return; }
        try {
            stdin.write(cmd);
            stdin.write("\n");
            stdin.flush();
            log("> " + cmd);
        } catch (Exception e) {
            log("Command error: " + e.getMessage());
        }
    }

    private String resolveJava() {
        String custom = prefs.javaPath().trim();
        if (!custom.isEmpty()) {
            File f = new File(custom);
            if (f.exists() && f.canExecute()) return f.getAbsolutePath();
        }
        String[] candidates = new String[] {
            "/usr/bin/java",
            "/system/bin/java",
            "/data/user/0/ai.antigem/files/usr/bin/java",
            "/data/data/com.termux/files/usr/bin/java"
        };
        for (int i = 0; i < candidates.length; i++) {
            File f = new File(candidates[i]);
            if (f.exists() && f.canExecute()) return f.getAbsolutePath();
        }
        // try PATH via `which`-style check
        try {
            Process p = new ProcessBuilder("sh", "-c", "command -v java").start();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            p.waitFor();
            if (line != null && !line.trim().isEmpty()) {
                File f = new File(line.trim());
                if (f.exists()) return f.getAbsolutePath();
            }
        } catch (Exception ignored) {}
        return null;
    }

    public void writeEula(File dir) throws IOException {
        File eula = new File(dir, "eula.txt");
        FileOutputStream fos = new FileOutputStream(eula);
        fos.write(("# By using this app you agree to the Minecraft EULA.\neula=true\n").getBytes("UTF-8"));
        fos.close();
    }

    public void applyJavaServerProperties(File dir) throws IOException {
        File propFile = new File(dir, "server.properties");
        Properties p = new Properties();
        if (propFile.exists()) {
            FileInputStream fis = new FileInputStream(propFile);
            try { p.load(fis); } finally { fis.close(); }
        }
        p.setProperty("online-mode", prefs.cracked() ? "false" : "true");
        p.setProperty("motd", prefs.motd());
        p.setProperty("server-port", String.valueOf(prefs.port()));
        p.setProperty("max-players", String.valueOf(prefs.maxPlayers()));
        p.setProperty("white-list", prefs.whitelistEnabled() ? "true" : "false");
        p.setProperty("enforce-whitelist", prefs.whitelistEnabled() ? "true" : "false");
        p.setProperty("spawn-protection", "0");
        p.setProperty("enable-command-block", "true");
        FileOutputStream fos = new FileOutputStream(propFile);
        try { p.store(fos, "MineServer managed properties"); } finally { fos.close(); }
        log("Updated server.properties (online-mode=" + p.getProperty("online-mode") + ", port=" + p.getProperty("server-port") + ")");
    }

    public void applyBedrockProperties(File dir) throws IOException {
        File propFile = new File(dir, "server.properties");
        Properties p = new Properties();
        if (propFile.exists()) {
            FileInputStream fis = new FileInputStream(propFile);
            try { p.load(fis); } finally { fis.close(); }
        }
        p.setProperty("online-mode", prefs.cracked() ? "false" : "true");
        p.setProperty("server-name", prefs.motd());
        p.setProperty("server-port", String.valueOf(prefs.port()));
        p.setProperty("max-players", String.valueOf(prefs.maxPlayers()));
        p.setProperty("allow-cheats", "true");
        FileOutputStream fos = new FileOutputStream(propFile);
        try { p.store(fos, "MineServer managed properties"); } finally { fos.close(); }
        log("Updated bedrock server.properties (port=" + p.getProperty("server-port") + ")");
    }

    public void writeOps(File dir) throws IOException {
        // Java ops.json format
        Set<String> names = new LinkedHashSet<String>();
        String owner = prefs.owner().trim();
        if (!owner.isEmpty()) names.add(owner);
        String[] admins = prefs.admins().split("\\r?\\n");
        for (int i = 0; i < admins.length; i++) {
            String n = admins[i].trim();
            if (!n.isEmpty()) names.add(n);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("[\n");
        int idx = 0;
        for (String name : names) {
            if (idx > 0) sb.append(",\n");
            sb.append("  {\n");
            sb.append("    \"uuid\": \"").append(offlineUuid(name)).append("\",\n");
            sb.append("    \"name\": \"").append(escapeJson(name)).append("\",\n");
            sb.append("    \"level\": 4,\n");
            sb.append("    \"bypassesPlayerLimit\": true\n");
            sb.append("  }");
            idx++;
        }
        sb.append("\n]\n");
        FileOutputStream fos = new FileOutputStream(new File(dir, "ops.json"));
        fos.write(sb.toString().getBytes("UTF-8"));
        fos.close();
        log("Wrote ops.json (" + names.size() + " admin(s)).");
    }

    public void writeWhitelist(File dir) throws IOException {
        String[] lines = prefs.whitelist().split("\\r?\\n");
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < lines.length; i++) {
            String n = lines[i].trim();
            if (!n.isEmpty()) names.add(n);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("[\n");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) sb.append(",\n");
            String name = names.get(i);
            sb.append("  {\"uuid\": \"").append(offlineUuid(name)).append("\", \"name\": \"").append(escapeJson(name)).append("\"}");
        }
        sb.append("\n]\n");
        FileOutputStream fos = new FileOutputStream(new File(dir, "whitelist.json"));
        fos.write(sb.toString().getBytes("UTF-8"));
        fos.close();
        log("Wrote whitelist.json (" + names.size() + " entries).");
    }

    private static String offlineUuid(String name) {
        // Deterministic offline-mode UUID (version 3 style from name) for convenience.
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(("OfflinePlayer:" + name.toLowerCase(Locale.ROOT)).getBytes("UTF-8"));
            bytes[6] = (byte) ((bytes[6] & 0x0f) | 0x30);
            bytes[8] = (byte) ((bytes[8] & 0x3f) | 0x80);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) sb.append(String.format("%02x", bytes[i]));
            String hex = sb.toString();
            return hex.substring(0,8) + "-" + hex.substring(8,12) + "-" + hex.substring(12,16) + "-" + hex.substring(16,20) + "-" + hex.substring(20);
        } catch (Exception e) {
            return "00000000-0000-3000-8000-000000000000";
        }
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String join(List<String> parts, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) sb.append(sep); sb.append(parts.get(i)); }
        return sb.toString();
    }
}
