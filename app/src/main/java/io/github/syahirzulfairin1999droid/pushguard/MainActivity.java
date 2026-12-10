package io.github.syahirzulfairin1999droid.pushguard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

public final class MainActivity extends Activity {
    private static final String GMS = "com.google.android.gms";
    private static final String STORE = "com.android.vending";
    private static final String CHANNEL = "pushguard_display_test";
    private static final int TEST_PERMISSION = 1;
    private static final int BACKGROUND = Color.rgb(16, 24, 19);
    private static final int PANEL = Color.rgb(27, 40, 33);
    private static final int INK = Color.rgb(238, 248, 241);
    private static final int MUTED = Color.rgb(184, 203, 191);
    private static final int MINT = Color.rgb(140, 232, 189);
    private static final int AMBER = Color.rgb(255, 206, 143);

    private final ExecutorService probes = Executors.newSingleThreadExecutor();
    private LinearLayout body;
    private TextView summary;
    private TextView network;
    private TextView google;
    private TextView notificationStatus;
    private TextView powerStatus;
    private TextView probeStatus;
    private Button probeButton;
    private NotificationManager notifications;
    private ConnectivityManager connectivity;
    private boolean monitoring;
    private Network observedNetwork;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long PROBE_UI_TIMEOUT_MS = 12000;
    private Future<?> activeProbe;
    private final Runnable probeTimeout = () -> {
        cancelProbe();
        probeStatus.setText("Endpoint check timed out. Try again or compare another network.");
        refresh();
    };
    private int probeGeneration;
    private boolean networkSnapshotTaken;

    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network available) {
            runOnUiThread(MainActivity.this::refreshWhileVisible);
        }

        @Override public void onLost(Network lost) {
            runOnUiThread(MainActivity.this::refreshWhileVisible);
        }

        @Override public void onCapabilitiesChanged(Network changed, NetworkCapabilities capabilities) {
            runOnUiThread(MainActivity.this::refreshWhileVisible);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        connectivity = getSystemService(ConnectivityManager.class);
        notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Local display tests", NotificationManager.IMPORTANCE_HIGH));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                body.setPadding(dp(20) + bars.left, dp(24) + bars.top,
                        dp(20) + bars.right, dp(24) + bars.bottom);
            } else {
                body.setPadding(dp(20), dp(24), dp(20), dp(24));
            }
            return insets;
        });
        setContentView(scroll);

        TextView title = label("PushGuard", 38, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        body.addView(title);
        body.addView(label("Push notification diagnostics", 16, MUTED));
        summary = label("", 16, MINT);
        summary.setPadding(0, dp(20), 0, dp(4));
        summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(summary);
        button(body, "Optimize Google Services",
                () -> startActivity(new Intent(this, OptimizationActivity.class)));

        LinearLayout card = card("Network");
        network = detail(card);
        probeStatus = detail(card);
        probeStatus.setText("The on-demand TCP check contacts Google's FCM endpoint.");
        probeButton = button(card, "Check FCM endpoint", this::probe);
        button(card, "Open Wi-Fi settings",
                () -> open(new Intent(Settings.ACTION_WIFI_SETTINGS), Settings.ACTION_SETTINGS));

        card = card("Google Play services");
        google = detail(card);
        button(card, getString(R.string.gms_settings_action), () -> appSettings(GMS));
        button(card, getString(R.string.gms_guide_action), this::showGoogleServicesGuide);

        card = card("Notification display");
        notificationStatus = detail(card);
        card.addView(label("Send a harmless local notification to check PushGuard's display and sound. "
                + "This test uses Android's notification tray directly.", 14, MUTED));
        button(card, "Send local test", this::requestLocalTest);
        button(card, "Open test channel settings", () -> open(
                new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL),
                Settings.ACTION_SETTINGS));

        card = card("Background and lock screen");
        powerStatus = detail(card);
        button(card, "HyperOS optimization guide", this::showGuide);
        button(card, "Open battery settings", () -> open(
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                Settings.ACTION_SETTINGS));
        button(card, "Open installed apps", () -> open(
                new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), Settings.ACTION_SETTINGS));
    }

    @Override protected void onStart() {
        super.onStart();
        connectivity.registerDefaultNetworkCallback(networkCallback);
        monitoring = true;
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override protected void onStop() {
        monitoring = false;
        if (activeProbe != null) {
            cancelProbe();
            probeStatus.setText("Check stopped when PushGuard left the screen.");
        }
        connectivity.unregisterNetworkCallback(networkCallback);
        super.onStop();
    }

    @Override protected void onDestroy() {
        probes.shutdownNow();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && monitoring) refresh();
    }

    private void refreshWhileVisible() {
        if (monitoring) refresh();
    }

    private void refresh() {
        Network active = connectivity.getActiveNetwork();
        if (networkSnapshotTaken && !Objects.equals(observedNetwork, active)) {
            cancelProbe();
            probeStatus.setText("Network changed. Run a fresh endpoint check for this connection.");
        }
        networkSnapshotTaken = true;
        observedNetwork = active;
        NetworkCapabilities capabilities = active == null ? null
                : connectivity.getNetworkCapabilities(active);
        boolean validated = capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        String transport = transport(capabilities);
        String networkResult = active == null ? "No default network"
                : transport + (validated ? " · internet validated" : " · internet unverified");
        if (capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
            networkResult += "\nNetwork sign-in required";
        }
        String dataSaver = switch (connectivity.getRestrictBackgroundStatus()) {
            case ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "on for PushGuard";
            case ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "PushGuard exempt";
            default -> "off";
        };
        network.setText(networkResult + "\nData Saver: " + dataSaver);
        probeButton.setEnabled(active != null && activeProbe == null);

        ApplicationInfo gms = packageInfo(GMS);
        ApplicationInfo store = packageInfo(STORE);
        google.setText("Play services: " + packageStatus(GMS, gms)
                + "\nPlay Store: " + packageStatus(STORE, store));
        boolean appNotifications = notifications.areNotificationsEnabled();
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL);
        int importance = channel == null ? NotificationManager.IMPORTANCE_UNSPECIFIED : channel.getImportance();
        notificationStatus.setText("PushGuard notifications: " + (appNotifications ? "allowed" : "blocked")
                + "\nTest channel: " + channelStatus(importance)
                + "\nDo Not Disturb: " + interruptionStatus());

        PowerManager power = getSystemService(PowerManager.class);
        powerStatus.setText("Battery Saver: " + (power.isPowerSaveMode() ? "on" : "off")
                + "\nDevice idle now: " + (power.isDeviceIdleMode() ? "yes" : "no")
                + "\nPushGuard battery optimization: "
                + (power.isIgnoringBatteryOptimizations(getPackageName()) ? "exempt" : "active")
                + "\nPlay services battery optimization: " + (gms == null ? "unknown"
                : power.isIgnoringBatteryOptimizations(GMS) ? "exempt" : "active"));

        int findings = 0;
        if (!validated) findings++;
        if (gms == null || !gms.enabled) findings++;
        if (!appNotifications) findings++;
        if (importance != NotificationManager.IMPORTANCE_UNSPECIFIED
                && importance <= NotificationManager.IMPORTANCE_LOW) findings++;
        if (power.isPowerSaveMode()) findings++;
        summary.setText(findings == 0 ? "No issues in the current snapshot"
                : findings == 1 ? "1 item to review" : findings + " items to review");
        summary.setTextColor(findings == 0 ? MINT : AMBER);
    }

    private static String transport(NetworkCapabilities capabilities) {
        if (capabilities == null) return "Connection details unavailable";
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile data";
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
        return "Other network";
    }

    @SuppressWarnings("deprecation")
    private ApplicationInfo packageInfo(String name) {
        try {
            return getPackageManager().getApplicationInfo(name, 0);
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private String packageStatus(String name, ApplicationInfo info) {
        if (info == null) return "missing or unavailable in this profile";
        String state = info.enabled ? "enabled" : "disabled";
        try {
            String version = getPackageManager().getPackageInfo(name, 0).versionName;
            return version == null || version.isEmpty() ? state : state + " · " + version;
        } catch (PackageManager.NameNotFoundException ignored) {
            return state;
        }
    }

    private static String channelStatus(int importance) {
        if (importance == NotificationManager.IMPORTANCE_UNSPECIFIED) return "unavailable";
        if (importance == NotificationManager.IMPORTANCE_NONE) return "blocked";
        if (importance <= NotificationManager.IMPORTANCE_LOW) return "silent";
        return "allowed";
    }

    private String interruptionStatus() {
        return switch (notifications.getCurrentInterruptionFilter()) {
            case NotificationManager.INTERRUPTION_FILTER_ALL -> "off";
            case NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                    NotificationManager.INTERRUPTION_FILTER_ALARMS,
                    NotificationManager.INTERRUPTION_FILTER_NONE -> "on";
            default -> "unknown";
        };
    }

    private void probe() {
        refresh();
        Network target = observedNetwork;
        if (!monitoring || target == null || activeProbe != null) return;
        int generation = ++probeGeneration;
        probeStatus.setText("Checking mtalk.google.com on port 5228…");
        probeButton.setEnabled(false);
        WeakReference<MainActivity> owner = new WeakReference<>(this);
        activeProbe = probes.submit(() -> runProbe(owner, generation, target));
        MAIN.postDelayed(probeTimeout, PROBE_UI_TIMEOUT_MS);
    }

    private static void runProbe(WeakReference<MainActivity> owner, int generation, Network target) {
        String result = EndpointProbe.check(target);
        MAIN.post(() -> {
            MainActivity activity = owner.get();
            if (activity != null) activity.finishProbe(generation, target, result);
        });
    }

    private void finishProbe(int generation, Network target, String result) {
        if (!monitoring || probeGeneration != generation) return;
        MAIN.removeCallbacks(probeTimeout);
        activeProbe = null;
        refresh();
        if (target.equals(observedNetwork)) probeStatus.setText(result);
    }

    private void cancelProbe() {
        if (activeProbe == null) return;
        probeGeneration++;
        MAIN.removeCallbacks(probeTimeout);
        activeProbe.cancel(true);
        activeProbe = null;
    }

    private void requestLocalTest() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, TEST_PERMISSION);
            return;
        }
        sendLocalTest();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request != TEST_PERMISSION) return;
        refresh();
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            sendLocalTest();
        } else {
            showNotificationSettings();
        }
    }

    private void sendLocalTest() {
        NotificationChannel channel = notifications.getNotificationChannel(CHANNEL);
        if (!notifications.areNotificationsEnabled() || channel == null
                || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
            showNotificationSettings();
            return;
        }
        try {
            notifications.notify(1, new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_shield)
                    .setContentTitle("PushGuard display test")
                    .setContentText("This is a local notification from PushGuard.")
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .build());
        } catch (SecurityException permissionChanged) {
            refresh();
            showNotificationSettings();
            return;
        }
        refresh();
        notificationStatus.setText(notificationStatus.getText() + "\nTest requested. Check the notification tray.");
    }

    private void showNotificationSettings() {
        new AlertDialog.Builder(this)
                .setTitle("Test notification blocked")
                .setMessage("Enable PushGuard notifications and its Local display tests channel in Settings.")
                .setNegativeButton("Close", null)
                .setPositiveButton("Open settings", (dialog, which) -> open(
                        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()),
                        Settings.ACTION_SETTINGS))
                .show();
    }

    private void showGoogleServicesGuide() {
        ApplicationInfo services = packageInfo(GMS);
        int advice;
        if (services == null) {
            advice = R.string.gms_guide_missing;
        } else if (!services.enabled) {
            advice = R.string.gms_guide_disabled;
        } else {
            advice = R.string.gms_guide_enabled;
        }
        AlertDialog.Builder guide = new AlertDialog.Builder(this)
                .setTitle(R.string.gms_guide_action)
                .setMessage(getString(R.string.gms_guide_message,
                        getString(advice)))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.gms_apps_action, (dialog, which) -> open(
                        new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), Settings.ACTION_SETTINGS));
        if (services != null) {
            guide.setPositiveButton(R.string.gms_settings_action, (dialog, which) -> appSettings(GMS));
        }
        guide.show();
    }

    private void showGuide() {
        new AlertDialog.Builder(this)
                .setTitle("HyperOS optimization guide")
                .setMessage("1. Open Settings → Apps and select the affected app. Allow its notifications "
                        + "and check its categories and lock-screen display.\n\n"
                        + "2. Look for Background autostart and turn it on for the affected app if needed. "
                        + "If delays continue, try No restrictions in that app's battery settings if offered. "
                        + "This can increase battery use.\n\n"
                        + "3. Make sure Google Play services is enabled if the affected app uses FCM. "
                        + "Compare the endpoint check on Wi-Fi and mobile data.\n\n"
                        + "4. Ask a trusted sender for a harmless test. Record the send and display times "
                        + "with the screen on, locked, idle, and after a network switch. Change one setting at a time.\n\n"
                        + "Menu names vary by HyperOS build. PushGuard checks its own display settings "
                        + "and cannot read other apps' notification channels or Xiaomi's private background rules.")
                .setNeutralButton("Open installed apps", (dialog, which) -> open(
                        new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), Settings.ACTION_SETTINGS))
                .setPositiveButton("Done", null)
                .show();
    }

    private void appSettings(String packageName) {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)), Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
    }

    private void open(Intent intent, String fallback) {
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException | SecurityException error) {
            try {
                startActivity(new Intent(fallback));
            } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
                new AlertDialog.Builder(this).setMessage("Open the system Settings app to continue.")
                        .setPositiveButton("Close", null).show();
            }
        }
    }

    private LinearLayout card(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(12));
        GradientDrawable background = new GradientDrawable();
        background.setColor(PANEL);
        background.setCornerRadius(dp(18));
        card.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(12);
        body.addView(card, params);
        TextView heading = label(title, 21, INK);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        card.addView(heading);
        return card;
    }

    private TextView detail(LinearLayout parent) {
        TextView view = label("", 15, MUTED);
        view.setPadding(0, dp(8), 0, dp(8));
        parent.addView(view);
        return view;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(new android.content.res.ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{MUTED, MINT}));
        button.setMinHeight(dp(48));
        button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        button.setPadding(0, 0, 0, 0);
        button.setOnClickListener(view -> action.run());
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
