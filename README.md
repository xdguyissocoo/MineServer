# MineServer

A native Android app for hosting a Minecraft server directly on your phone — free, with cracked/offline-mode support, Java + Bedrock crossplay, username-based owner/admin roles, and plugins/mods support.

## Features

- **Java Edition server** — one-tap auto-setup downloads the latest official **Paper** server jar via PaperMC's API.
- **Bedrock Edition crossplay** — auto-setup installs **Geyser-Spigot** + **Floodgate**, so Bedrock players can join the Java server on UDP port 19132. You can also run a standalone `bedrock_server` binary instead.
- **Cracked / non-premium players** — sets `online-mode=false` in `server.properties` (and Floodgate for cracked Bedrock accounts).
- **Owner & admin roles by username** — set an owner username and a list of extra admins; writes `ops.json` with OP level 4 and deterministic offline UUIDs. Optional whitelist.
- **Plugins & mods** — import `.jar` files into `plugins/` or `mods/` from any file picker (Paper plugins, Geyser, Floodgate, Fabric mods, etc.).
- **Live console** — read server output and send commands like `op <name>`, `whitelist add <name>`, `save-all`, `stop`.
- **Foreground service** — keeps the server running in the background with a persistent notification.
- **LAN / port info** — shows your phone's local IP and the port to connect to.

## Getting started

1. Install `MineServer.apk` from the Releases page.
2. Open **MineServer** and tap **AUTO-SETUP JAVA + BEDROCK (PAPER + GEYSER)**. This downloads Paper + Geyser + Floodgate into the app's server folder.
3. Go to **Roles**, enter your in-game username as Owner, add any extra admins, tap **SAVE ROLES**.
4. In **Settings**, confirm **Cracked / allow non-premium players** is checked (on by default) and save.
5. Tap **START SERVER**. Wait until the console shows `Done` / `For help, type "help"`.
6. Connect to your phone's IP shown on the Dashboard:
   - **Java:** `phone-ip:25565`
   - **Bedrock:** `phone-ip:19132` (via Geyser)
7. To let friends outside your Wi-Fi join, forward the ports on your router or use a free tunnel such as playit.gg or Tailscale.

## Java runtime requirement (important)

Java Edition servers require a **Java 21+ runtime** (for current Paper versions). Android does not ship with a system JVM, so MineServer looks for `java` in:
- a custom path you set in **Settings → Java path**
- common Termux/proot paths (`/data/data/com.termux/files/usr/bin/java`, `/usr/bin/java`)
- `java` on `PATH`

On a rooted device or in Termux you can install OpenJDK 21 (e.g. `pkg install openjdk-21` in Termux, or a proot Ubuntu environment) and set its `java` path in Settings. The app can start any Java process it can execute; if no JRE is found it will tell you in the console. Older Paper versions (1.16–1.20.4) work with Java 8–17.

Standalone **Bedrock** mode: import the official `bedrock_server` binary for your CPU architecture into the server folder (Plugins/Mods → IMPORT SERVER JAR / BINARY), switch **Settings → Server type → Bedrock**, and start. Bedrock `server.properties` is generated automatically.

## Building from source

The included `build.sh` builds the signed APK using `aapt2`, `javac`, `d8` and `apksigner` (no Gradle required):

```sh
ANDROID_JAR=/path/to/android.jar ./build.sh
```

Output: `MineServer.apk`.

## Notes & legal

- You must accept Mojang/Microsoft's Minecraft EULA to run a server; auto-setup writes `eula=true`. MineServer is an unofficial tool and is not affiliated with Mojang or Microsoft.
- Hosting a public server from a phone uses significant battery/RAM/data. Disable battery optimization for MineServer for best results.
- "Cracked" mode disables authentication; only use it on networks you trust.

## License

MIT
