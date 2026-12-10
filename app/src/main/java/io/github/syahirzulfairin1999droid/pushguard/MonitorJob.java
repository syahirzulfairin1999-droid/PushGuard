package io.github.syahirzulfairin1999droid.pushguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class MonitorJob extends JobService {
    private static final int JOB_ID = 120;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private JobParameters running;
    private Future<?> work;

    static boolean enabled(Context context) {
        return scheduler(context).getPendingJob(JOB_ID) != null;
    }

    static boolean schedule(Context context, int minutes, boolean afterReboot) {
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, MonitorJob.class))
                .setPersisted(afterReboot)
                .setPeriodic(TimeUnit.MINUTES.toMillis(minutes), TimeUnit.MINUTES.toMillis(10))
                .setRequiresBatteryNotLow(true)
                .build();
        return scheduler(context).schedule(job) == JobScheduler.RESULT_SUCCESS;
    }

    static void disable(Context context) {
        scheduler(context).cancel(JOB_ID);
        context.getSystemService(NotificationManager.class).cancel(3);
        preferences(context).edit().remove("last_issue").apply();
    }

    static boolean alertsEnabled(Context context) {
        return preferences(context).getBoolean("alerts", false);
    }

    static void setAlertsEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean("alerts", enabled).remove("last_issue").apply();
        if (!enabled) context.getSystemService(NotificationManager.class).cancel(3);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("scheduled_monitor", Context.MODE_PRIVATE);
    }

    private static void reportIssue(Context context, ServicesScan.Result snapshot) {
        if (!alertsEnabled(context)) return;
        String issue = !snapshot.availability().equals("available")
                ? "Play services: " + snapshot.availability() : "";
        SharedPreferences storage = preferences(context);
        if (issue.equals(storage.getString("last_issue", ""))) return;
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (issue.isEmpty()) {
            storage.edit().remove("last_issue").apply();
            notifications.cancel(3);
            return;
        }
        if (!notifications.areNotificationsEnabled()) return;
        String channelId = "pushguard_monitor_issues";
        notifications.createNotificationChannel(new NotificationChannel(
                channelId, "Google services scan alerts", NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel channel = notifications.getNotificationChannel(channelId);
        if (channel == null || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return;
        PendingIntent details = PendingIntent.getActivity(context, 3,
                new Intent(context, OptimizationActivity.class), PendingIntent.FLAG_IMMUTABLE);
        try {
            notifications.notify(3, new Notification.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_shield)
                    .setContentTitle("PushGuard · review Google services")
                    .setContentText(issue)
                    .setContentIntent(details)
                    .setAutoCancel(true)
                    .build());
            storage.edit().putString("last_issue", issue).apply();
        } catch (SecurityException permissionChanged) {
            DiagnosticLog.add(context, "Scheduled alert could not be posted after a permission change.");
        }
    }

    private static JobScheduler scheduler(Context context) {
        return context.getSystemService(JobScheduler.class);
    }

    @Override public boolean onStartJob(JobParameters params) {
        running = params;
        Context app = getApplicationContext();
        work = worker.submit(() -> {
            ServicesScan.Result snapshot;
            String observation;
            try {
                snapshot = ServicesScan.run(app);
                observation = snapshot.summary();
            } catch (RuntimeException error) {
                snapshot = null;
                observation = "scan interrupted (" + error.getClass().getSimpleName() + ")";
            }
            String result = observation;
            ServicesScan.Result completed = snapshot;
            main.post(() -> {
                if (running != params) return;
                running = null;
                work = null;
                DiagnosticLog.add(app, "Scheduled scan · " + result);
                if (completed != null) reportIssue(app, completed);
                jobFinished(params, false);
            });
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running == params) cancelWork();
        return false;
    }

    @Override public void onDestroy() {
        cancelWork();
        worker.shutdownNow();
        super.onDestroy();
    }

    private void cancelWork() {
        running = null;
        if (work != null) {
            work.cancel(true);
            work = null;
        }
    }
}
