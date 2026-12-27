package com.antigem.mineserver;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static final String NAME = "mineserver_prefs";
    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public String getString(String k, String def) { return sp.getString(k, def); }
    public int getInt(String k, int def) { return sp.getInt(k, def); }
    public boolean getBool(String k, boolean def) { return sp.getBoolean(k, def); }

    public void putString(String k, String v) { sp.edit().putString(k, v).apply(); }
    public void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
    public void putBool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }

    public String serverType() { return getString("server_type", "java"); }
    public void setServerType(String v) { putString("server_type", v); }

    public boolean cracked() { return getBool("cracked", true); }
    public void setCracked(boolean v) { putBool("cracked", v); }

    public String motd() { return getString("motd", "MineServer - Free Android Server"); }
    public void setMotd(String v) { putString("motd", v); }

    public int port() { return getInt("port", 25565); }
    public void setPort(int v) { putInt("port", v); }

    public int maxPlayers() { return getInt("max_players", 20); }
    public void setMaxPlayers(int v) { putInt("max_players", v); }

    public int ramMb() { return getInt("ram_mb", 1024); }
    public void setRamMb(int v) { putInt("ram_mb", v); }

    public String javaPath() { return getString("java_path", ""); }
    public void setJavaPath(String v) { putString("java_path", v); }

    public String jarName() { return getString("jar_name", "server.jar"); }
    public void setJarName(String v) { putString("jar_name", v); }

    public String owner() { return getString("owner", ""); }
    public void setOwner(String v) { putString("owner", v); }

    public String admins() { return getString("admins", ""); }
    public void setAdmins(String v) { putString("admins", v); }

    public String whitelist() { return getString("whitelist", ""); }
    public void setWhitelist(String v) { putString("whitelist", v); }

    public boolean whitelistEnabled() { return getBool("whitelist_enabled", false); }
    public void setWhitelistEnabled(boolean v) { putBool("whitelist_enabled", v); }
}
