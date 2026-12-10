package io.github.syahirzulfairin1999droid.pushguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.RemoteMessage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class ActiveRecoveryTest {
    @Test public void restoresMissingOwnChannelsWithoutChangingBlocking() {
        Context context = RuntimeEnvironment.getApplication();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel blocked = new NotificationChannel(NotificationChannels.LOCAL,
                "Local display tests", NotificationManager.IMPORTANCE_NONE);
        manager.createNotificationChannel(blocked);
        assertEquals(2, NotificationChannels.prepare(context, true, true));
        assertEquals(NotificationManager.IMPORTANCE_NONE,
                manager.getNotificationChannel(NotificationChannels.LOCAL).getImportance());
        assertNotNull(manager.getNotificationChannel(NotificationChannels.FCM));
        assertNotNull(manager.getNotificationChannel(NotificationChannels.MONITOR));
        assertEquals(0, NotificationChannels.prepare(context, true, true));
    }

    @Test public void ordinaryRegistrationDoesNotDeleteExistingToken() {
        FakeTransport transport = new FakeTransport();
        assertEquals("test-token", FcmRegistration.request(transport, false).getResult());
        assertEquals(List.of("get"), transport.calls);
    }

    @Test public void renewalWaitsForDeletionBeforeGettingToken() {
        FakeTransport transport = new FakeTransport();
        Task<String> result = FcmRegistration.request(transport, true);
        assertEquals(List.of("delete"), transport.calls);
        assertFalse(result.isComplete());
        transport.deletion.setResult(null);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("delete", "get"), transport.calls);
        assertEquals("test-token", result.getResult());
    }

    @Test public void failedDeletionDoesNotReportRenewalOrRequestReplacement() {
        FakeTransport transport = new FakeTransport();
        Task<String> result = FcmRegistration.request(transport, true);
        transport.deletion.setException(new IOException("SERVICE_NOT_AVAILABLE"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("delete"), transport.calls);
        assertTrue(result.isComplete());
        assertFalse(result.isSuccessful());
    }

    @Test public void recoveryJobRequiresConsentProjectAndRecognizedTransientError() {
        Context context = RuntimeEnvironment.getApplication();
        IOException temporary = new IOException("SERVICE_NOT_AVAILABLE");
        assertFalse(RegistrationRetryJob.queueAfterFailure(context, temporary));
        RegistrationRetryJob.setEnabled(context, true);
        assertFalse(RegistrationRetryJob.queueAfterFailure(context, temporary));
        configureTestProject(context);
        assertFalse(RegistrationRetryJob.queueAfterFailure(context, new IOException("INVALID_SENDER")));
        assertTrue(RegistrationRetryJob.queueAfterFailure(context, temporary));
        assertTrue(RegistrationRetryJob.queueAfterFailure(context, temporary));
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        assertEquals(1, scheduler.getAllPendingJobs().size());
        JobInfo job = scheduler.getAllPendingJobs().get(0);
        assertEquals(RegistrationRetryJob.class.getName(), job.getService().getClassName());
        assertTrue(job.isPersisted());
        assertTrue(job.isRequireBatteryNotLow());
        assertEquals(JobInfo.NETWORK_TYPE_ANY, job.getNetworkType());
        assertEquals(TimeUnit.MINUTES.toMillis(1), job.getMinLatencyMillis());
        assertEquals(JobInfo.BACKOFF_POLICY_EXPONENTIAL, job.getBackoffPolicy());
        RegistrationRetryJob.setEnabled(context, false);
        assertTrue(scheduler.getAllPendingJobs().isEmpty());
    }

    @Test public void officialRemediationTargetsSettingsOrPlayStore() {
        Context context = RuntimeEnvironment.getApplication();
        Intent enable = GoogleServicesRepair.resolution(context, ConnectionResult.SERVICE_DISABLED);
        assertNotNull(enable);
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, enable.getAction());
        assertEquals("package:com.google.android.gms", enable.getDataString());
        Intent update = GoogleServicesRepair.resolution(context, ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED);
        assertNotNull(update);
        assertEquals("com.android.vending", update.getPackage());
        assertEquals("com.google.android.gms", update.getData().getQueryParameter("id"));
        assertNull(GoogleServicesRepair.resolution(context, ConnectionResult.SUCCESS));
        assertNull(GoogleServicesRepair.resolution(context, ConnectionResult.SERVICE_INVALID));
    }

    @Test public void anOlderFcmMessageDoesNotCompleteNewTest() {
        Context context = RuntimeEnvironment.getApplication();
        configureTestProject(context);
        FcmTestService service = Robolectric.buildService(FcmTestService.class).create().get();
        FcmTestService.arm(context);
        long armed = context.getSharedPreferences("fcm_test_history", Context.MODE_PRIVATE).getLong("armed", 0);
        service.onMessageReceived(receipt(armed - 1000));
        assertTrue(FcmTestService.latest(context).startsWith("No test receipt matched"));
        service.onMessageReceived(receipt(armed));
        assertFalse(FcmTestService.latest(context).startsWith("No test receipt matched"));
    }

    private static void configureTestProject(Context context) {
        context.getSharedPreferences("fcm_test_project", Context.MODE_PRIVATE).edit()
                .putString("app_id", "configured-for-local-test").apply();
    }

    private static RemoteMessage receipt(long sentTime) {
        Bundle data = new Bundle();
        data.putString("pushguard_test", "1");
        data.putLong("google.sent_time", sentTime);
        return new RemoteMessage(data);
    }

    private static final class FakeTransport implements FcmRegistration.Transport {
        final List<String> calls = new ArrayList<>();
        final TaskCompletionSource<Void> deletion = new TaskCompletionSource<>();

        @Override public Task<String> getToken() {
            calls.add("get");
            return Tasks.forResult("test-token");
        }

        @Override public Task<Void> deleteToken() {
            calls.add("delete");
            return deletion.getTask();
        }
    }
}
