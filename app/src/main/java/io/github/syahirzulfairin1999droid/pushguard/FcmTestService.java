package io.github.syahirzulfairin1999droid.pushguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.PowerManager;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.concurrent.TimeUnit;
import java.util.Date;
import java.text.DateFormat;

public final class FcmTestService extends FirebaseMessagingService {
    static final String CHANNEL = "pushguard_fcm_test";

    static String latest(Context context) {
        android.content.SharedPreferences history = history(context);
        long armed = history.getLong("armed", 0L);
        long received = history.getLong("last_receipt", 0L);
        String last = history.getString("latest", "No FCM test receipt recorded.");
        if (armed > 0 && armed > received) {
            long wait = Math.max(0, TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - armed));
            return "No test receipt recorded since the current test was started (" + wait + " s).\n" + last;
        }
        return last;
    }

    static void arm(Context context) {
        history(context).edit().putLong("armed", System.currentTimeMillis()).apply();
    }

    static int delayAlertSeconds(Context context) {
        return history(context).getInt("delay_threshold", 0);
    }

    static void setDelayAlertSeconds(Context context, int seconds) {
        history(context).edit().putInt("delay_threshold", seconds).apply();
    }

    private static android.content.SharedPreferences history(Context context) {
        return context.getSharedPreferences("fcm_test_history", Context.MODE_PRIVATE);
    }

    @Override public void onMessageReceived(RemoteMessage message) {
        if (!FcmTestConfig.enabled(this) || !"1".equals(message.getData().get("pushguard_test"))) {
            return;
        }

        long sent = message.getSentTime();
        long now = System.currentTimeMillis();
        long delay = sent > 0 && sent <= now ? TimeUnit.MILLISECONDS.toSeconds(now - sent) : -1;
        String timing = delay >= 0 ? delay + " s after the FCM sent timestamp" : "delay unavailable";
        PowerManager power = getSystemService(PowerManager.class);
        String device = (power.isInteractive() ? "interactive" : "screen inactive")
                + (power.isDeviceIdleMode() ? ", idle" : "");
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "FCM delivery tests", NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        boolean allowed = manager.areNotificationsEnabled() && channel != null
                && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
        int threshold = delayAlertSeconds(this);
        boolean delayed = threshold > 0 && delay >= threshold;
        if (allowed) {
            try {
                manager.notify(2, new Notification.Builder(this, CHANNEL)
                        .setSmallIcon(R.drawable.ic_shield)
                        .setContentTitle(delayed ? "PushGuard FCM test delayed" : "PushGuard FCM test received")
                        .setContentText(timing)
                        .build());
            } catch (SecurityException permissionChanged) {
                allowed = false;
            }
        }
        String observation = "FCM test received · " + timing + " · " + device
                + (allowed ? " · notification requested" : " · notification blocked");
        history(this).edit().putLong("last_receipt", now)
                .putString("latest", DateFormat.getDateTimeInstance().format(new Date(now)) + "\n" + observation)
                .apply();
        DiagnosticLog.add(this, observation);
    }

    @Override public void onDeletedMessages() {
        if (FcmTestConfig.enabled(this)) {
            DiagnosticLog.add(this, "Firebase reported that one or more queued messages were deleted.");
        }
    }
}
