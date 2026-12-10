package io.github.syahirzulfairin1999droid.pushguard;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;

final class NotificationChannels {
    static final String LOCAL = "pushguard_display_test";
    static final String FCM = "pushguard_fcm_test";
    static final String MONITOR = "pushguard_monitor_issues";

    private NotificationChannels() {}

    static int prepare(Context context, boolean includeFcm, boolean includeMonitor) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        int created = createIfMissing(manager, LOCAL, "Local display tests",
                NotificationManager.IMPORTANCE_HIGH) ? 1 : 0;
        if (includeFcm && createIfMissing(manager, FCM, "FCM delivery tests",
                NotificationManager.IMPORTANCE_HIGH)) created++;
        if (includeMonitor && createIfMissing(manager, MONITOR, "Google services scan alerts",
                NotificationManager.IMPORTANCE_DEFAULT)) created++;
        return created;
    }

    private static boolean createIfMissing(NotificationManager manager, String id, String name, int importance) {
        if (manager.getNotificationChannel(id) != null) return false;
        manager.createNotificationChannel(new NotificationChannel(id, name, importance));
        return manager.getNotificationChannel(id) != null;
    }
}
