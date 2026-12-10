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
    static final String CHANNEL = NotificationChannels.FCM;

    static String latest(Context context) {
        android.content.SharedPreferences history = history(context);
        long armed = history.getLong("armed", 0L);
        long matchedSend = history.getLong("matched_send", 0L);
        String last = history.getString("latest", "No FCM test receipt recorded.");
        if (armed > 0 && armed > matchedSend) {
            long wait = Math.max(0, TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - armed));
            return "No test receipt matched to a send since the current test was started (" + wait + " s).\n" + last;
        }
        return last;
    }

    static void arm(Context context) {
        history(context).edit().putLong("armed", System.currentTimeMillis()).remove("matched_send").apply();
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
        NotificationChannels.prepare(this, true, false);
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
        var state = history(this);
        var update = state.edit().putString("latest",
                DateFormat.getDateTimeInstance().format(new Date(now)) + "\n" + observation);
        long armed = state.getLong("armed", 0L);
        if (armed > 0 && sent >= armed && sent <= now) update.putLong("matched_send", sent);
        update.apply();
        DiagnosticLog.add(this, observation);
    }

    @Override public void onNewToken(String token) {
        if (FcmTestConfig.enabled(this)) {
            DiagnosticLog.add(this, "Firebase supplied a PushGuard test token. Check that the trusted sender has the current token.");
        }
    }

    @Override public void onDeletedMessages() {
        if (FcmTestConfig.enabled(this)) {
            DiagnosticLog.add(this, "Firebase reported that one or more queued messages were deleted.");
        }
    }
}
