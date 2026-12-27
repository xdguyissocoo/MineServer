package com.antigem.mineserver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class ServerService extends Service {
    public static final String CHANNEL_ID = "mineserver";
    public static final String ACTION_START = "com.antigem.mineserver.START";
    public static final String ACTION_STOP = "com.antigem.mineserver.STOP";

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, ServerService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void stop(Context ctx) {
        Intent i = new Intent(ctx, ServerService.class);
        i.setAction(ACTION_STOP);
        ctx.startService(i);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            ServerManager.get(this).stop();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        startForeground(1, buildNotification("Minecraft server is running"));
        ServerManager.get(this).start();
        return START_STICKY;
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "MineServer", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps your Minecraft server running");
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL_ID);
        else b = new Notification.Builder(this);
        b.setContentTitle("MineServer");
        b.setContentText(text);
        b.setSmallIcon(android.R.drawable.ic_menu_manage);
        b.setContentIntent(pi);
        b.setOngoing(true);
        return b.build();
    }
}
