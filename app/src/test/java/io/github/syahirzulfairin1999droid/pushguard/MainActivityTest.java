package io.github.syahirzulfairin1999droid.pushguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class MainActivityTest {
    private static final String CHANNEL = "pushguard_display_test";

    @Test public void optimizeButtonOpensAdvancedDashboard() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            Intent intent = tapForIntent(activity, "Optimize Google Services");
            assertEquals(OptimizationActivity.class.getName(), intent.getComponent().getClassName());
        }
    }

    @Test public void settingsButtonsSendExpectedPublicIntents() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            assertEquals(Settings.ACTION_WIFI_SETTINGS,
                    tapForIntent(activity, "Open Wi-Fi settings").getAction());
            Intent play = tapForIntent(activity, "Open Play services settings");
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, play.getAction());
            assertEquals("package:com.google.android.gms", play.getDataString());
            Intent channel = tapForIntent(activity, "Open test channel settings");
            assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, channel.getAction());
            assertEquals(activity.getPackageName(), channel.getStringExtra(Settings.EXTRA_APP_PACKAGE));
            assertEquals(CHANNEL, channel.getStringExtra(Settings.EXTRA_CHANNEL_ID));
            assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                    tapForIntent(activity, "Open battery settings").getAction());
            assertEquals(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
                    tapForIntent(activity, "Open installed apps").getAction());
            button(activity, "HyperOS optimization guide").performClick();
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
                    shadowOf(activity).getNextStartedActivity().getAction());
        }
    }

    @Test public void testButtonPostsOnlyToThePushGuardChannelWhenAllowed() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            NotificationManager manager = activity.getSystemService(NotificationManager.class);
            shadowOf(manager).setNotificationsEnabled(true);
            button(activity, "Send local test").performClick();
            assertEquals(1, shadowOf(manager).size());
            assertEquals(CHANNEL, shadowOf(manager).getNotification(1).getChannelId());
        }
    }

    @Test public void blockedNotificationOffersSettingsWithoutPosting() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            NotificationManager manager = activity.getSystemService(NotificationManager.class);
            shadowOf(manager).setNotificationsEnabled(false);
            button(activity, "Send local test").performClick();
            assertEquals(0, shadowOf(manager).size());
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                    shadowOf(activity).getNextStartedActivity().getAction());
        }
    }

    @Test
    @Config(sdk = 33)
    public void android13RequestsNotificationPermissionBeforePosting() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            shadowOf(activity.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
            button(activity, "Send local test").performClick();
            assertNotNull(shadowOf(activity).getLastRequestedPermission());
            assertEquals(0, shadowOf(activity.getSystemService(NotificationManager.class)).size());
        }
    }

    @Test public void networkCallbackRefreshesDashboardWhenDefaultNetworkDisappears() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            ConnectivityManager manager = activity.getSystemService(ConnectivityManager.class);
            Network network = manager.getActiveNetwork();
            assertNotNull(network);
            assertTrue(button(activity, "Check FCM endpoint").isEnabled());
            shadowOf(manager).setActiveNetworkInfo(null);
            shadowOf(manager).getNetworkCallbacks().forEach(callback -> callback.onLost(network));
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(button(activity, "Check FCM endpoint").isEnabled());
            assertNotNull(findText(activity.findViewById(android.R.id.content), "Network changed."));
        }
    }

    @Test public void missingNetworkDisablesProbeAndStopsObservingWithActivity() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            ConnectivityManager manager = activity.getSystemService(ConnectivityManager.class);
            assertEquals(1, shadowOf(manager).getNetworkCallbacks().size());
            shadowOf(manager).setActiveNetworkInfo(null);
            controller.pause().stop().restart().start().resume();
            assertFalse(button(activity, "Check FCM endpoint").isEnabled());
            assertNotNull(findText(activity.findViewById(android.R.id.content), "No default network"));
            assertEquals(1, shadowOf(manager).getNetworkCallbacks().size());
            controller.pause().stop();
            assertEquals(0, shadowOf(manager).getNetworkCallbacks().size());
        }
    }

    @Test public void playServicesSnapshotDistinguishesMissingAndDisabledPackages() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            View root = activity.findViewById(android.R.id.content);
            assertNotNull(findText(root, "Play services: missing or unavailable"));
            PackageInfo gms = new PackageInfo();
            gms.packageName = "com.google.android.gms";
            gms.versionName = "99.1";
            gms.applicationInfo = new ApplicationInfo();
            gms.applicationInfo.packageName = gms.packageName;
            gms.applicationInfo.enabled = false;
            shadowOf(activity.getPackageManager()).installPackage(gms);
            activity.onWindowFocusChanged(true);
            assertNotNull(findText(root, "Play services: disabled · 99.1"));
        }
    }

    @Test public void googleServicesGuideUsesTheCurrentPackageStateAndPublicSettings() {
        try (ActivityController<MainActivity> controller = launch()) {
            MainActivity activity = controller.get();
            Button guideButton = button(activity, activity.getString(R.string.gms_guide_action));

            guideButton.performClick();
            AlertDialog guide = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(shadowOf(guide).getMessage().toString().contains(
                    activity.getString(R.string.gms_guide_missing)));
            guide.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
                    shadowOf(activity).getNextStartedActivity().getAction());

            PackageInfo services = new PackageInfo();
            services.packageName = "com.google.android.gms";
            services.applicationInfo = new ApplicationInfo();
            services.applicationInfo.packageName = services.packageName;
            services.applicationInfo.enabled = false;
            shadowOf(activity.getPackageManager()).installPackage(services);

            guideButton.performClick();
            guide = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(shadowOf(guide).getMessage().toString().contains(
                    activity.getString(R.string.gms_guide_disabled)));
            guide.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            Intent details = shadowOf(activity).getNextStartedActivity();
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, details.getAction());
            assertEquals("package:com.google.android.gms", details.getDataString());

            activity.getPackageManager().setApplicationEnabledSetting(services.packageName,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
            guideButton.performClick();
            guide = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(shadowOf(guide).getMessage().toString().contains(
                    activity.getString(R.string.gms_guide_enabled)));
        }
    }

    private static ActivityController<MainActivity> launch() {
        return Robolectric.buildActivity(MainActivity.class).setup();
    }

    private static Intent tapForIntent(MainActivity activity, String label) {
        button(activity, label).performClick();
        return shadowOf(activity).getNextStartedActivity();
    }

    private static Button button(MainActivity activity, String label) {
        return (Button) findText(activity.findViewById(android.R.id.content), label);
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView label && label.getText().toString().startsWith(text)) {
            return label;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView match = findText(group.getChildAt(i), text);
                if (match != null) return match;
            }
        }
        return null;
    }
}
