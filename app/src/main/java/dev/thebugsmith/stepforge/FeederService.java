package dev.thebugsmith.stepforge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.util.Locale;

/** Foreground service that drips one 30 s bucket per 30 s until the target distance is written. */
public final class FeederService extends Service {
    static final String ACTION_START = "dev.thebugsmith.stepforge.START";
    static final String ACTION_STOP = "dev.thebugsmith.stepforge.STOP";
    static final String EXTRA_KM = "km";
    static final String EXTRA_SPEED = "speed";

    static volatile String progressText = "";
    static volatile boolean active = false;

    private static final String CHANNEL = "feeder";
    private static final int NOTIF_ID = 41;

    private volatile boolean running;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void ensureChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "StepFeeder", NotificationManager.IMPORTANCE_LOW);
        nm.createNotificationChannel(ch);
    }

    private Notification notification(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, FeederService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle("StepFeeder")
                .setContentText(text)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
                .setOngoing(true)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            running = false;
            active = false;
            progressText = "stopped";
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        final double km = intent == null ? 1.0 : intent.getDoubleExtra(EXTRA_KM, 1.0);
        final double speed = intent == null ? 9.0 : intent.getDoubleExtra(EXTRA_SPEED, 9.0);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification("starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
        } else {
            startForeground(NOTIF_ID, notification("starting"));
        }
        if (running) {
            return START_NOT_STICKY;
        }
        running = true;
        active = true;
        Thread t = new Thread(() -> drip(km, speed), "feeder-drip");
        t.start();
        return START_NOT_STICKY;
    }

    private void drip(double km, double speedKmh) {
        final double targetMeters = km * 1000.0;
        double written = 0;
        long bucketStart = System.currentTimeMillis();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            while (running && written < targetMeters) {
                long due = bucketStart + Feeder.BUCKET_MS;
                while (running && System.currentTimeMillis() < due) {
                    Thread.sleep(250);
                }
                if (!running) break;
                long end = Math.min(System.currentTimeMillis(), due + 2000);
                int ids = Feeder.writeSpan(this, bucketStart, end, speedKmh);
                double meters = Feeder.bucketMetres(end - bucketStart, speedKmh);
                written += meters;
                bucketStart = end;
                progressText = String.format(Locale.US, "dripping: %.0f / %.0f m written (last %d records)", written, targetMeters, ids);
                nm.notify(NOTIF_ID, notification(progressText));
            }
            if (written >= targetMeters) {
                progressText = String.format(Locale.US, "done: %.0f m written", written);
            }
        } catch (Exception e) {
            progressText = "drip error: " + e;
        } finally {
            running = false;
            active = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }
}
