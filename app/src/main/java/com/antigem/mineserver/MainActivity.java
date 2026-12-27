package com.antigem.mineserver;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;

public class MainActivity extends Activity implements ServerManager.LogListener {
    private static final int REQ_IMPORT_PLUGIN = 1001;
    private static final int REQ_IMPORT_MOD = 1002;
    private static final int REQ_IMPORT_SERVER = 1003;
    private static final int REQ_PERMISSIONS = 1004;

    private Prefs prefs;
    private ServerManager manager;
    private int activeTab = 0;

    private TextView statusText, ipText, consoleText, versionBadge, serverTypeLabel, serverDetails;
    private ScrollView consoleScroll;
    private Button[] tabs;
    private View[] panels;
    private EditText ownerInput, adminsInput, whitelistInput, motdInput, portInput, maxPlayersInput, ramInput, javaPathInput, jarNameInput;
    private CheckBox crackedCheck, whitelistEnabled;
    private RadioButton typeJava, typeBedrock;
    private TextView pluginsList, modsList, serverFilesList, filesPathText, downloadStatus;
    private Button btnAutoSetup;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);
        manager = ServerManager.get(this);

        statusText = findViewById(R.id.statusText);
        ipText = findViewById(R.id.ipText);
        versionBadge = findViewById(R.id.versionBadge);
        consoleText = findViewById(R.id.consoleText);
        consoleScroll = findViewById(R.id.consoleScroll);
        serverTypeLabel = findViewById(R.id.serverTypeLabel);
        serverDetails = findViewById(R.id.serverDetails);

        tabs = new Button[] {
            findViewById(R.id.tabDashboard), findViewById(R.id.tabConsole),
            findViewById(R.id.tabRoles), findViewById(R.id.tabFiles), findViewById(R.id.tabSettings)
        };
        panels = new View[] {
            findViewById(R.id.panelDashboard), findViewById(R.id.panelConsole),
            findViewById(R.id.panelRoles), findViewById(R.id.panelFiles), findViewById(R.id.panelSettings)
        };
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { selectTab(idx); } });
        }

        ownerInput = findViewById(R.id.ownerInput);
        adminsInput = findViewById(R.id.adminsInput);
        whitelistInput = findViewById(R.id.whitelistInput);
        whitelistEnabled = findViewById(R.id.whitelistEnabled);
        motdInput = findViewById(R.id.motdInput);
        portInput = findViewById(R.id.portInput);
        maxPlayersInput = findViewById(R.id.maxPlayersInput);
        ramInput = findViewById(R.id.ramInput);
        javaPathInput = findViewById(R.id.javaPathInput);
        jarNameInput = findViewById(R.id.jarNameInput);
        crackedCheck = findViewById(R.id.crackedCheck);
        typeJava = findViewById(R.id.typeJava);
        typeBedrock = findViewById(R.id.typeBedrock);
        pluginsList = findViewById(R.id.pluginsList);
        modsList = findViewById(R.id.modsList);
        serverFilesList = findViewById(R.id.serverFilesList);
        filesPathText = findViewById(R.id.filesPathText);
        downloadStatus = findViewById(R.id.downloadStatus);
        btnAutoSetup = findViewById(R.id.btnAutoSetup);

        loadPrefsToUi();

        findViewById(R.id.btnStart).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onStartClicked(); }
        });
        findViewById(R.id.btnStop).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onStopClicked(); }
        });
        findViewById(R.id.btnSend).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { sendCommand(); }
        });
        findViewById(R.id.commandInput).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { selectTab(1); }
        });
        ((EditText) findViewById(R.id.commandInput)).setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { sendCommand(); return true; }
                return false;
            }
        });
        findViewById(R.id.btnSaveRoles).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { saveRoles(); }
        });
        findViewById(R.id.btnSaveSettings).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { saveSettings(); }
        });
        findViewById(R.id.btnApplyProps).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { applyProperties(); }
        });
        findViewById(R.id.btnOpenFolder).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showFolderInfo(); }
        });
        findViewById(R.id.btnImportPlugin).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile(REQ_IMPORT_PLUGIN); }
        });
        findViewById(R.id.btnImportMod).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile(REQ_IMPORT_MOD); }
        });
        findViewById(R.id.btnImportServer).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile(REQ_IMPORT_SERVER); }
        });
        btnAutoSetup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { runAutoSetup(); }
        });

        requestPermissionsIfNeeded();
        selectTab(0);
        refreshInfo();
    }

    @Override protected void onResume() {
        super.onResume();
        manager.addListener(this);
        consoleText.setText(manager.getLog());
        onStatus(manager.isRunning());
        refreshInfo();
    }

    @Override protected void onPause() {
        super.onPause();
        manager.removeListener(this);
    }

    private void requestPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_PERMISSIONS);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) {
                // optional: allow accessing shared storage to copy jars from Downloads
                // not required for app-private server folder
            }
        }
    }

    private void loadPrefsToUi() {
        ownerInput.setText(prefs.owner());
        adminsInput.setText(prefs.admins());
        whitelistInput.setText(prefs.whitelist());
        whitelistEnabled.setChecked(prefs.whitelistEnabled());
        motdInput.setText(prefs.motd());
        portInput.setText(String.valueOf(prefs.port()));
        maxPlayersInput.setText(String.valueOf(prefs.maxPlayers()));
        ramInput.setText(String.valueOf(prefs.ramMb()));
        javaPathInput.setText(prefs.javaPath());
        jarNameInput.setText(prefs.jarName());
        crackedCheck.setChecked(prefs.cracked());
        if ("bedrock".equals(prefs.serverType())) typeBedrock.setChecked(true);
        else typeJava.setChecked(true);
    }

    private void selectTab(int idx) {
        activeTab = idx;
        for (int i = 0; i < tabs.length; i++) {
            panels[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            tabs[i].setTextColor(i == idx ? getResources().getColor(R.color.accent) : getResources().getColor(R.color.textDim));
        }
        if (idx == 3) refreshInfo();
    }

    private void onStartClicked() {
        if (manager.isRunning()) { toast("Server already running"); return; }
        ServerService.start(this);
    }

    private void onStopClicked() {
        ServerService.stop(this);
    }

    private void sendCommand() {
        EditText input = findViewById(R.id.commandInput);
        String cmd = input.getText().toString().trim();
        if (cmd.isEmpty()) return;
        manager.sendCommand(cmd);
        input.setText("");
    }

    private void saveRoles() {
        prefs.setOwner(ownerInput.getText().toString().trim());
        prefs.setAdmins(adminsInput.getText().toString().trim());
        prefs.setWhitelist(whitelistInput.getText().toString().trim());
        prefs.setWhitelistEnabled(whitelistEnabled.isChecked());
        try {
            manager.writeOps(manager.javaDir());
            manager.writeWhitelist(manager.javaDir());
        } catch (Exception e) {
            toast("Could not write ops/whitelist: " + e.getMessage());
        }
        toast("Roles saved!");
        refreshInfo();
    }

    private void saveSettings() {
        prefs.setServerType(typeBedrock.isChecked() ? "bedrock" : "java");
        prefs.setCracked(crackedCheck.isChecked());
        prefs.setMotd(motdInput.getText().toString().trim());
        try { prefs.setPort(Integer.parseInt(portInput.getText().toString().trim())); } catch (Exception ignored) {}
        try { prefs.setMaxPlayers(Integer.parseInt(maxPlayersInput.getText().toString().trim())); } catch (Exception ignored) {}
        try { prefs.setRamMb(Integer.parseInt(ramInput.getText().toString().trim())); } catch (Exception ignored) {}
        prefs.setJavaPath(javaPathInput.getText().toString().trim());
        String jar = jarNameInput.getText().toString().trim();
        prefs.setJarName(jar.isEmpty() ? (typeBedrock.isChecked() ? "bedrock_server" : "server.jar") : jar);
        applyProperties();
        loadPrefsToUi();
        refreshInfo();
        toast("Settings saved!");
    }

    private void applyProperties() {
        try {
            if ("bedrock".equals(prefs.serverType())) manager.applyBedrockProperties(manager.bedrockDir());
            else manager.applyJavaServerProperties(manager.javaDir());
            manager.writeEula(manager.javaDir());
            manager.writeOps(manager.javaDir());
            manager.writeWhitelist(manager.javaDir());
            toast("server.properties updated");
            refreshInfo();
        } catch (Exception e) {
            toast("Error applying properties: " + e.getMessage());
        }
    }

    private void runAutoSetup() {
        if (manager.isRunning()) { toast("Stop the server before auto-setup"); return; }
        btnAutoSetup.setEnabled(false);
        new Downloader(manager, prefs).downloadPaperAndCrossplay(new Downloader.Callback() {
            public void onProgress(String message) { downloadStatus.setText(message); }
            public void onDone(boolean success, String message) {
                btnAutoSetup.setEnabled(true);
                downloadStatus.setText(message);
                loadPrefsToUi();
                refreshInfo();
                toast(message);
            }
        });
    }

    private void showFolderInfo() {
        String msg = "Server folder:\n" + manager.activeDir().getAbsolutePath()
                + "\n\nJava/plugins: " + manager.pluginsDir().getAbsolutePath()
                + "\nJava/mods: " + manager.modsDir().getAbsolutePath()
                + "\n\nYou can also copy files into this folder from a file manager or PC via adb.";
        new AlertDialog.Builder(this)
                .setTitle("Server folders")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private void pickFile(int req) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(Intent.createChooser(i, "Select file"), req); }
        catch (Exception e) { toast("No file picker available: " + e.getMessage()); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        File destDir;
        String defaultName;
        if (req == REQ_IMPORT_PLUGIN) { destDir = manager.pluginsDir(); defaultName = "plugin.jar"; }
        else if (req == REQ_IMPORT_MOD) { destDir = manager.modsDir(); defaultName = "mod.jar"; }
        else if (req == REQ_IMPORT_SERVER) {
            destDir = manager.activeDir();
            defaultName = "bedrock".equals(prefs.serverType()) ? "bedrock_server" : "server.jar";
        } else return;

        String name = getDisplayName(uri, defaultName);
        if (req == REQ_IMPORT_SERVER) {
            prefs.setJarName(name);
            jarNameInput.setText(name);
        }
        File dest = new File(destDir, name);
        try {
            copyUriToFile(uri, dest);
            if (req == REQ_IMPORT_SERVER) dest.setExecutable(true, false);
            toast("Imported: " + name);
            refreshInfo();
        } catch (Exception e) {
            toast("Import failed: " + e.getMessage());
        }
    }

    private String getDisplayName(Uri uri, String fallback) {
        String name = null;
        try {
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) name = c.getString(idx);
                c.close();
            }
        } catch (Exception ignored) {}
        if (name == null || name.isEmpty()) {
            String p = uri.getPath();
            if (p != null) name = new File(p).getName();
        }
        if (name == null || name.isEmpty()) name = fallback;
        name = name.replace("/", "_").replace("\\", "_");
        return name;
    }

    private void copyUriToFile(Uri uri, File dest) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("Cannot open file");
        dest.getParentFile().mkdirs();
        OutputStream out = new FileOutputStream(dest);
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); total += n; }
        in.close();
        out.close();
        if (total <= 0) throw new Exception("Empty file");
    }

    private void refreshInfo() {
        File dir = manager.activeDir();
        String type = "bedrock".equals(prefs.serverType()) ? "Bedrock" : "Java";
        versionBadge.setText(type + " • " + (prefs.cracked() ? "Cracked ON" : "Premium"));
        serverTypeLabel.setText("Type: " + type + " (" + prefs.jarName() + ")");
        serverDetails.setText("Port: " + prefs.port() + " | Cracked: " + (prefs.cracked() ? "ON" : "OFF")
                + " | Max players: " + prefs.maxPlayers() + " | Owner: " + (prefs.owner().isEmpty() ? "(not set)" : prefs.owner()));
        ipText.setText("Local IP: " + getLocalIp() + ":" + prefs.port());
        filesPathText.setText("Server folder: " + dir.getAbsolutePath());
        pluginsList.setText(listOrEmpty(manager.pluginsDir()));
        modsList.setText(listOrEmpty(manager.modsDir()));
        serverFilesList.setText(listOrEmpty(dir));
    }

    private String listOrEmpty(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) return "(none)";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < files.length && i < 40; i++) {
            if (i > 0) sb.append("\n");
            sb.append(files[i].getName());
            if (files[i].isFile()) sb.append(" (").append(formatSize(files[i].length())).append(")");
        }
        return sb.toString();
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " KB";
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private String getLocalIp() {
        try {
            Enumeration<NetworkInterface> nets = NetworkInterface.getNetworkInterfaces();
            while (nets.hasMoreElements()) {
                NetworkInterface ni = nets.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "-";
    }

    @Override public void onLog(final String line) {
        runOnUiThread(new Runnable() {
            public void run() {
                consoleText.append(line + "\n");
                if (consoleText.length() > 60000) {
                    String s = consoleText.getText().toString();
                    consoleText.setText(s.substring(s.length() - 50000));
                }
                if (activeTab == 1) consoleScroll.post(new Runnable() {
                    public void run() { consoleScroll.fullScroll(ScrollView.FOCUS_DOWN); }
                });
            }
        });
    }

    @Override public void onStatus(final boolean running) {
        runOnUiThread(new Runnable() {
            public void run() {
                statusText.setText(running ? "● Running" : "● Stopped");
                statusText.setTextColor(getResources().getColor(running ? R.color.accent : R.color.danger));
                refreshInfo();
            }
        });
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}
