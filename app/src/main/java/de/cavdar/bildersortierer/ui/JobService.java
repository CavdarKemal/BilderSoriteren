package de.cavdar.bildersortierer.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import de.cavdar.bildersortierer.R;

/** Hält den Prozess während langer Arbeiten am Leben und zeigt den Fortschritt an. */
public class JobService extends Service {
    private static final String CHANNEL = "arbeit";
    private static final String STOP = "stop";
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;

    private final Runnable update = new Runnable() {
        @Override
        public void run() {
            getSystemService(NotificationManager.class).notify(1, notification());
            main.postDelayed(this, 1000);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification notification() {
        Store store = Store.get(this);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent cancel = PendingIntent.getService(this, 1,
                new Intent(this, JobService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_job)
                .setContentTitle("Bilder-Sortierer")
                .setContentText(store.busyText)
                .setProgress(store.total, store.done, store.total == 0)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Abbrechen", cancel).build())
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Store store = Store.get(this);
        if (intent != null && STOP.equals(intent.getAction())) {
            store.stop.set(true);
            if (!store.busy) stopSelf();
            return START_NOT_STICKY;
        }
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Laufende Arbeiten", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        Store.Job job = store.pending;
        store.pending = null;
        if (job == null) return START_NOT_STICKY;
        wake = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bildersortierer:arbeit");
        wake.acquire(60 * 60 * 1000L);
        main.postDelayed(update, 1000);
        new Thread(() -> {
            Runnable result = null;
            Throwable error = null;
            try {
                result = job.run();
            } catch (Throwable x) {
                error = x;
            }
            Runnable apply = result;
            Throwable failed = error;
            main.post(() -> {
                main.removeCallbacks(update);
                if (wake.isHeld()) wake.release();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                store.finish(apply, failed);
            });
        }, "arbeit").start();
        return START_NOT_STICKY;
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        Store.get(this).stop.set(true);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
}
