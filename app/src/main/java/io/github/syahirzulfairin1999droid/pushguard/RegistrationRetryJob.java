package io.github.syahirzulfairin1999droid.pushguard;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.TimeUnit;

public final class RegistrationRetryJob extends JobService {
    private static final int JOB_ID = 121;
    static final int MAX_ATTEMPTS = 3;
    private final Handler main = new Handler(Looper.getMainLooper());
    private JobParameters running;
    private final Runnable deadline = () -> {
        JobParameters params = running;
        if (params == null) return;
        DiagnosticLog.add(this, "Scheduled FCM attempt exceeded its observation window.");
        finish(params, mayRetry());
    };

    static boolean enabled(Context context) {
        return preferences(context).getBoolean("enabled", false);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean("enabled", enabled).apply();
        if (!enabled) cancel(context);
    }

    static boolean queueAfterFailure(Context context, Exception error) {
        if (!enabled(context) || !FcmTestConfig.enabled(context) || !FcmRegistration.temporary(error)) return false;
        // Preserve the platform's existing backoff window for an already-scheduled series.
        if (scheduler(context).getPendingJob(JOB_ID) != null) return true;
        preferences(context).edit().putInt("attempts", 0).apply();
        JobInfo info = new JobInfo.Builder(JOB_ID, new ComponentName(context, RegistrationRetryJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .setMinimumLatency(TimeUnit.MINUTES.toMillis(1))
                .setBackoffCriteria(TimeUnit.MINUTES.toMillis(1), JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build();
        return scheduler(context).schedule(info) == JobScheduler.RESULT_SUCCESS;
    }

    static void cancel(Context context) {
        scheduler(context).cancel(JOB_ID);
        preferences(context).edit().remove("attempts").apply();
    }

    private static JobScheduler scheduler(Context context) {
        return context.getSystemService(JobScheduler.class);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("registration_retry", Context.MODE_PRIVATE);
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (!mayRetry()) return false;
        running = params;
        int attempt = preferences(this).getInt("attempts", 0) + 1;
        preferences(this).edit().putInt("attempts", attempt).apply();
        if (FcmRegistration.busy()) {
            main.post(() -> {
                if (running == params) finish(params, mayRetry());
            });
            return true;
        }
        main.postDelayed(deadline, TimeUnit.SECONDS.toMillis(45));
        FcmRegistration.request(this, false).addOnCompleteListener(result -> {
            if (running != params) return;
            if (result.isSuccessful()) {
                DiagnosticLog.add(this, "PushGuard FCM registration token is available after scheduled retry. Test receipt still needs verification.");
                finish(params, false);
            } else {
                boolean retry = mayRetry() && FcmRegistration.temporary(result.getException());
                DiagnosticLog.add(this, "PushGuard FCM registration attempt " + attempt
                        + (retry ? " failed temporarily; Android may retry." : " failed; no further automatic retry queued."));
                finish(params, retry);
            }
        });
        return true;
    }

    private boolean mayRetry() {
        return enabled(this) && FcmTestConfig.enabled(this)
                && preferences(this).getInt("attempts", 0) < MAX_ATTEMPTS;
    }

    private void finish(JobParameters params, boolean retry) {
        main.removeCallbacks(deadline);
        running = null;
        jobFinished(params, retry);
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running == params) {
            main.removeCallbacks(deadline);
            running = null;
        }
        return mayRetry();
    }

    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        running = null;
        super.onDestroy();
    }
}
