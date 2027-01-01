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
    static volatile double writtenMeters = 0;
    static volatile double targetMeters = 0;
    static volatile long startedAtMs = 0;
    static volatile long totalMs = 0;

    private static final String CHANNEL = "feeder";
    private static final int NOTIF_ID = 41;

    private volatile boolean running;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static String fmt(long ms) {
        long s = Math.max(0, ms + 999) / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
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
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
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
            progressText = "Stopped at " + Math.round(writtenMeters) + " m";
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        final double km = intent == null ? 1.0 : intent.getDoubleExtra(EXTRA_KM, 1.0);
        final double speed = intent == null ? 9.0 : intent.getDoubleExtra(EXTRA_SPEED, 9.0);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification("starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, notification("starting"));
        }
        if (running) {
            return START_NOT_STICKY;
        }
        running = true;
        active = true;
        writtenMeters = 0;
        targetMeters = km * 1000.0;
        double mpm = Math.max(1.0, Feeder.metresPerMin(speed));
        totalMs = Math.max(Feeder.BUCKET_MS, Math.round(targetMeters / mpm * 60000.0));
        startedAtMs = System.currentTimeMillis();
        progressText = "Starting · " + fmt(totalMs) + " total";
        Thread t = new Thread(() -> drip(speed), "feeder-drip");
        t.start();
        return START_NOT_STICKY;
    }

    private void drip(double speedKmh) {
        double written = 0;
        long finishAt = startedAtMs + totalMs;
        long bucketStart = startedAtMs;
        long lastNotify = 0;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            while (running && written < targetMeters) {
                long scheduledEnd = Math.min(bucketStart + Feeder.BUCKET_MS, finishAt);
                while (running && System.currentTimeMillis() < scheduledEnd) {
                    long now = System.currentTimeMillis();
                    if (now - lastNotify >= 500) {
                        lastNotify = now;
                        long remaining = Math.max(0, finishAt - now);
                        progressText = String.format(Locale.US, "Feeding · %.0f / %.0f m · %s left",
                                written, targetMeters, fmt(remaining));
                        nm.notify(NOTIF_ID, notification(progressText));
                    }
                    Thread.sleep(200);
                }
                if (!running) break;
                long end = Math.min(System.currentTimeMillis(), scheduledEnd + 1500);
                boolean last = scheduledEnd >= finishAt;
                double override = last ? Math.max(0, targetMeters - written) : -1;
                double metres = Feeder.writeBucket(this, bucketStart, end, speedKmh, override);
                written += metres;
                writtenMeters = written;
                bucketStart = end;
                long now = System.currentTimeMillis();
                long remaining = Math.max(0, finishAt - now);
                progressText = String.format(Locale.US, "Feeding · %.0f / %.0f m · %s left",
                        written, targetMeters, fmt(remaining));
                lastNotify = now;
                nm.notify(NOTIF_ID, notification(progressText));
            }
            if (written >= targetMeters) {
                progressText = String.format(Locale.US, "Done · %.0f m written", written);
                nm.notify(NOTIF_ID, notification(progressText));
            }
        } catch (Exception e) {
            progressText = "Error: " + e;
        } finally {
            running = false;
            active = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }
}
