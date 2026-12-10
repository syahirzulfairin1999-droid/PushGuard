package io.github.syahirzulfairin1999droid.pushguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.Context;
import android.net.ConnectivityManager;

import com.google.android.gms.common.ConnectionResult;

import com.google.firebase.messaging.RemoteMessage;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class AdvancedDiagnosticsTest {
    @Test public void scanReportsObservedMissingComponentsAndOfflineState() {
        Context context = RuntimeEnvironment.getApplication();
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        shadowOf(manager).setActiveNetworkInfo(null);
        ServicesScan.Result result = ServicesScan.run(context);
        assertFalse(result.playServices().installed());
        assertFalse(result.framework().installed());
        assertFalse(result.store().installed());
        assertFalse(result.account().installed());
        assertEquals("no default network", result.internet());
        assertEquals("not checked (offline)", result.endpoint());
    }

    @Test public void playServicesAvailabilityDoesNotEquateInvalidAndUpToDate() {
        assertEquals("available", ServicesScan.availability(ConnectionResult.SUCCESS));
        assertEquals("update required by the Google SDK",
                ServicesScan.availability(ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED));
        assertEquals("invalid or incompatible installation",
                ServicesScan.availability(ConnectionResult.SERVICE_INVALID));
    }

    @Test public void monitoringIsOptInPersistedBatteryConstrainedAndCancellable() {
        Context context = RuntimeEnvironment.getApplication();
        assertFalse(MonitorJob.enabled(context));
        assertTrue(MonitorJob.schedule(context, 30, true));
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo job = scheduler.getAllPendingJobs().get(0);
        assertNotNull(job);
        assertTrue(job.isPersisted());
        assertTrue(job.isRequireBatteryNotLow());
        assertEquals(30L * 60 * 1000, job.getIntervalMillis());
        assertTrue(MonitorJob.enabled(context));
        MonitorJob.disable(context);
        assertFalse(MonitorJob.enabled(context));
    }

    @Test public void diagnosticLogKeepsNewestFortyEntriesAndCanBeCleared() {
        Context context = RuntimeEnvironment.getApplication();
        for (int i = 1; i <= 45; i++) DiagnosticLog.add(context, "Observation #" + i + ".");
        String text = DiagnosticLog.read(context);
        assertEquals(40, text.split("\n\n").length);
        assertTrue(text.indexOf("Observation #45.") < text.indexOf("Observation #44."));
        assertFalse(text.contains("Observation #5."));
        DiagnosticLog.clear(context);
        assertEquals("The diagnostic log is empty.", DiagnosticLog.read(context));
    }

    @Test public void regionHintsDependOnAnExplicitHyperOsSuffix() {
        assertEquals("China (CNXM suffix)", GoogleCatalog.regionHint("OS4.0.8.0.WPACNXM", ""));
        assertEquals("Global (MIXM suffix)", GoogleCatalog.regionHint("", "OS3.0.8.0.WPAMIXM"));
        assertEquals("unverified from the public build fields", GoogleCatalog.regionHint("4.0.8.0", ""));
    }

    @Test public void pendingFcmTestDoesNotClaimAReceipt() {
        Context context = RuntimeEnvironment.getApplication();
        FcmTestService.arm(context);
        assertTrue(FcmTestService.latest(context).startsWith("No test receipt recorded"));
    }

    @Test public void fcmServiceRecordsOnlyMarkedReceiptsAfterOptIn() {
        Context context = RuntimeEnvironment.getApplication();
        FcmTestService service = Robolectric.buildService(FcmTestService.class).create().get();
        RemoteMessage test = new RemoteMessage.Builder("test").addData("pushguard_test", "1").build();
        service.onMessageReceived(test);
        assertEquals("No FCM test receipt recorded.", FcmTestService.latest(context));
        context.getSharedPreferences("fcm_test_project", Context.MODE_PRIVATE).edit()
                .putString("app_id", "configured-for-this-test").apply();
        service.onMessageReceived(new RemoteMessage.Builder("test").build());
        assertEquals("No FCM test receipt recorded.", FcmTestService.latest(context));
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        shadowOf(manager).setNotificationsEnabled(true);
        service.onMessageReceived(test);
        assertTrue(FcmTestService.latest(context).contains("FCM test received"));
        assertNotNull(shadowOf(manager).getNotification(2));
    }

    @Test public void firebaseConfigurationRejectsServerCredentialsAndWrongAppIds() {
        String testAndroidKey = "AIza" + "a".repeat(35);
        FcmTestConfig.validate("test-project", "1:12345:android:abcdef", testAndroidKey);
        assertThrows(IllegalArgumentException.class,
                () -> FcmTestConfig.validate("test-project", "1:12345:web:abcdef", testAndroidKey));
        assertThrows(IllegalArgumentException.class,
                () -> FcmTestConfig.validate("test-project", "1:12345:android:abcdef", "service-account"));
    }
}
