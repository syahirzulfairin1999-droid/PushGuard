package io.github.syahirzulfairin1999droid.pushguard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.gms.common.ConnectionResult;

import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class OptimizationActivity extends Activity {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int FCM_PERMISSION = 4;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout page;
    private TextView results;
    private TextView applied;
    private Button repairServicesButton;
    private int playServicesCode = ConnectionResult.UNKNOWN;
    private Button scanButton;
    private Button monitorButton;
    private TextView fcmHistory;
    private Future<?> scan;
    private int scanGeneration;
    private boolean verifyOnReturn;
    private boolean observingNetworks;
    private Network lastNetwork;
    private ConnectivityManager connectivity;
    private Button networkButton;
    private final Runnable networkScan = this::refreshNetwork;
    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network network) {
            MAIN.post(networkScan);
        }

        @Override public void onLost(Network network) {
            MAIN.post(networkScan);
        }
    };
    private final Runnable scanTimeout = () -> {
        cancelScan();
        results.setText("Scan timed out. Try again or switch network.");
        scanButton.setEnabled(true);
        DiagnosticLog.add(this, "Manual scan timed out.");
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        connectivity = getSystemService(ConnectivityManager.class);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        setContentView(scroll);
        page.setPadding(dp(20), dp(20), dp(20), dp(20));
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                page.setPadding(dp(20) + bars.left, dp(20) + bars.top,
                        dp(20) + bars.right, dp(20) + bars.bottom);
                return insets;
            });
        }
        heading("Optimize Google Services");
        detail(GoogleCatalog.device());
        scanButton = button("Scan now", this::startScan);
        results = detail("Scan Google components, Android settings and FCM endpoint reachability.");
        applied = detail("");
        repairServicesButton = button("Open official Play services fix", this::openServicesRepair);
        repairServicesButton.setEnabled(false);
        button("Google installation & updates", this::installationHelp);
        button("Google features & compatibility", this::showCatalog);
        button("Open Wi-Fi settings", () -> system(Settings.ACTION_WIFI_SETTINGS));
        button("Open Play services settings", () -> packageSettings(ServicesScan.PLAY_SERVICES));
        button("Open installed apps", () -> system(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        button("Open account sync settings", () -> system(Settings.ACTION_SYNC_SETTINGS));
        button("Open battery settings", () -> system(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));

        heading("Scheduled monitoring");
        detail("Optional local checks at the chosen interval when Android permits. Jobs wait when the battery is low. "
                + "Choose whether the configured schedule should be retained across ordinary reboots.");
        monitorButton = button("", this::monitorSettings);
        button("Monitoring after reboot", this::rebootSettings);
        button("Scheduled issue alerts", this::monitorAlerts);
        networkButton = button("", this::toggleNetworkChecks);
        button("View diagnostic log", this::showLog);
        button("Export diagnostic report", this::shareLog);

        heading("Real FCM delivery test");
        detail("Use a Firebase project you control to test actual push delivery to PushGuard, including while locked.");
        fcmHistory = detail("");
        button("Set up or run FCM test", this::fcmDialog);
        button("Renew PushGuard FCM registration", this::confirmRenewRegistration);
        button("Retry temporary FCM registration failures", this::retrySettings);
        button("Start a timed delivery check", this::startDeliveryCheck);
        button("Refresh FCM receipt", () -> fcmHistory.setText(FcmTestService.latest(this)));
        button("FCM delay alert threshold", this::delaySettings);
        prepareNotificationChannels();
        startScan();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshMonitorLabel();
        updateNetworkChecks();
        fcmHistory.setText(FcmTestService.latest(this));
        if (verifyOnReturn) {
            verifyOnReturn = false;
            startScan();
        }
    }

    @Override protected void onStop() {
        disableNetworkCallback();
        if (scan != null) {
            cancelScan();
            scanButton.setEnabled(true);
            results.setText("Scan paused. Return and tap Scan now.");
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void prepareNotificationChannels() {
        int created = NotificationChannels.prepare(this, FcmTestConfig.enabled(this),
                MonitorJob.alertsEnabled(this));
        if (created > 0) DiagnosticLog.add(this, "Prepared " + created + " missing PushGuard notification channel(s).");
        applied.setText(created > 0 ? "Applied: prepared " + created + " PushGuard notification channel(s)."
                : "No missing PushGuard channels. System permissions and channel restrictions still apply.");
    }

    private void startScan() {
        if (scan != null) return;
        scanButton.setEnabled(false);
        repairServicesButton.setEnabled(false);
        results.setText("Checking Google components and the current network…");
        Context app = getApplicationContext();
        WeakReference<OptimizationActivity> owner = new WeakReference<>(this);
        int generation = ++scanGeneration;
        scan = worker.submit(() -> runScan(app, owner, generation));
        MAIN.postDelayed(scanTimeout, 15000);
    }

    private static void runScan(Context app, WeakReference<OptimizationActivity> owner, int generation) {
        String details;
        String summary;
        int playServicesCode;
        try {
            ServicesScan.Result scan = ServicesScan.run(app);
            details = scan.details();
            summary = scan.summary();
            playServicesCode = scan.playServicesCode();
        } catch (RuntimeException error) {
            details = "Scan could not be completed (" + error.getClass().getSimpleName() + ").";
            summary = details;
            playServicesCode = ConnectionResult.UNKNOWN;
        }
        int observedCode = playServicesCode;
        String report = details;
        String observation = summary;
        MAIN.post(() -> {
            OptimizationActivity activity = owner.get();
            if (activity != null && activity.scanGeneration == generation) {
                activity.finishScan(report, observation, observedCode);
            }
        });
    }

    private void finishScan(String report, String observation, int observedCode) {
        MAIN.removeCallbacks(scanTimeout);
        playServicesCode = observedCode;
        repairServicesButton.setEnabled(GoogleServicesRepair.resolution(this, observedCode) != null);
        scan = null;
        results.setText(report + "\n\nReview recommended settings or installation below. Autostart, "
                + "Basic Google services and account-specific sync require checking in HyperOS Settings.");
        scanButton.setEnabled(true);
        DiagnosticLog.add(this, "Manual scan · " + observation);
    }

    private void cancelScan() {
        scanGeneration++;
        MAIN.removeCallbacks(scanTimeout);
        if (scan != null) {
            scan.cancel(true);
            scan = null;
        }
    }

    private void openServicesRepair() {
        Intent official = GoogleServicesRepair.resolution(this, playServicesCode);
        if (official == null) return;
        Intent fallback = playServicesCode == ConnectionResult.SERVICE_DISABLED
                ? new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
                : new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://play.google.com/store/apps/details?id=com.google.android.gms"));
        open(official, fallback);
    }

    private void installationHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Official installation and updates")
                .setMessage("On a China ROM, look for Basic Google services in HyperOS Settings. "
                        + "If your variant offers Google component installation, use Xiaomi’s built-in option.\n\n"
                        + "Use the official Google Play listing below if Play Store is already installed. "
                        + "The store or system installer selects a compatible build and enforces update signatures. "
                        + "Google Services Framework and Google account support can be bundled with the ROM. "
                        + "A missing standalone account package may be normal.\n\n"
                        + "When neither official route is available, contact Xiaomi for your ROM build. "
                        + "Rescan after any installation or update.")
                .setNegativeButton("Close", null)
                .setNeutralButton("HyperOS Settings", (dialog, which) -> system(Settings.ACTION_SETTINGS))
                .setPositiveButton("Official Play listing", (dialog, which) -> openPlay(ServicesScan.PLAY_SERVICES))
                .show();
    }

    private void openPlay(String packageName) {
        open(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName))
                        .setPackage(ServicesScan.PLAY_STORE),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + packageName)));
    }

    private void packageSettings(String packageName) {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)),
                new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
    }

    private void system(String action) {
        open(new Intent(action), new Intent(Settings.ACTION_SETTINGS));
    }

    private void open(Intent primary, Intent fallback) {
        verifyOnReturn = true;
        try {
            startActivity(primary);
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            try {
                startActivity(fallback);
            } catch (android.content.ActivityNotFoundException | SecurityException alsoUnavailable) {
                verifyOnReturn = false;
                message("Settings unavailable", "Open the system Settings app to continue.");
            }
        }
    }

    private void toggleNetworkChecks() {
        getPreferences(MODE_PRIVATE).edit().putBoolean("network_checks", !observingNetworks).apply();
        updateNetworkChecks();
    }

    private void updateNetworkChecks() {
        boolean enabled = getPreferences(MODE_PRIVATE).getBoolean("network_checks", false);
        networkButton.setText(enabled ? "Recheck network changes: on" : "Recheck network changes: off");
        if (enabled && !observingNetworks) {
            lastNetwork = connectivity.getActiveNetwork();
            connectivity.registerDefaultNetworkCallback(networkCallback);
            observingNetworks = true;
        } else if (!enabled) {
            disableNetworkCallback();
        }
    }

    private void disableNetworkCallback() {
        if (!observingNetworks) return;
        observingNetworks = false;
        connectivity.unregisterNetworkCallback(networkCallback);
        MAIN.removeCallbacks(networkScan);
    }

    private void refreshNetwork() {
        if (!observingNetworks) return;
        Network current = connectivity.getActiveNetwork();
        if (java.util.Objects.equals(lastNetwork, current)) return;
        lastNetwork = current;
        cancelScan();
        DiagnosticLog.add(this, "Default network changed while optimization was visible.");
        startScan();
    }

    private void refreshMonitorLabel() {
        monitorButton.setText(MonitorJob.enabled(this) ? "Scheduled checks: on" : "Scheduled checks: off");
    }

    private void monitorAlerts() {
        new AlertDialog.Builder(this).setTitle("Alert when a scheduled scan finds a Play services issue")
                .setSingleChoiceItems(new String[]{"Off", "On"}, MonitorJob.alertsEnabled(this) ? 1 : 0,
                        (dialog, choice) -> {
                            MonitorJob.setAlertsEnabled(this, choice == 1);
                            dialog.dismiss();
                            if (choice == 1) requestFcmPermission();
                        }).setNegativeButton("Cancel", null).show();
    }

    private void rebootSettings() {
        boolean resume = monitorAfterReboot();
        new AlertDialog.Builder(this).setTitle("Keep monitoring after a reboot")
                .setSingleChoiceItems(new String[]{"Off", "On"}, resume ? 1 : 0, (dialog, choice) -> {
                    boolean requested = choice == 1;
                    int interval = getPreferences(MODE_PRIVATE).getInt("check_interval", 30);
                    if (!MonitorJob.enabled(this) || MonitorJob.schedule(this, interval, requested)) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("monitor_after_reboot", requested).apply();
                    } else {
                        message("Scheduling unavailable", "Android did not accept the updated schedule.");
                    }
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private boolean monitorAfterReboot() {
        return getPreferences(MODE_PRIVATE).getBoolean("monitor_after_reboot", true);
    }

    private void monitorSettings() {
        String[] choices = {"Off", "Every 15 minutes", "Every 30 minutes", "Every hour", "Every 2 hours"};
        int[] minutes = {0, 15, 30, 60, 120};
        new AlertDialog.Builder(this).setTitle("Scheduled check interval")
                .setItems(choices, (dialog, index) -> {
                    if (minutes[index] == 0) {
                        MonitorJob.disable(this);
                        DiagnosticLog.add(this, "Scheduled checks turned off.");
                    } else if (MonitorJob.schedule(this, minutes[index], monitorAfterReboot())) {
                        getPreferences(MODE_PRIVATE).edit().putInt("check_interval", minutes[index]).apply();
                        DiagnosticLog.add(this, "Android accepted scheduled checks every " + minutes[index] + " min.");
                    } else {
                        message("Scheduling unavailable", "Android did not accept the scheduled job.");
                    }
                    refreshMonitorLabel();
                }).setNegativeButton("Cancel", null).show();
    }

    private void showCatalog() {
        String[] titles = GoogleCatalog.ITEMS.stream().map(GoogleCatalog.Item::title).toArray(String[]::new);
        String[] sections = java.util.Arrays.copyOf(titles, titles.length + 1);
        sections[titles.length] = "Play Protect certification and ROM";
        new AlertDialog.Builder(this).setTitle("Google features & compatibility")
                .setItems(sections, (dialog, index) -> {
                    if (index == titles.length) {
                        message(sections[index], "Open Play Store → Settings → About → Play Protect certification. "
                                + "Check the device's full build and region under About phone. "
                                + "Some Google features require Global ROM integration, device certification or account eligibility. "
                                + "Package presence alone cannot verify them.");
                        return;
                    }
                    GoogleCatalog.Item item = GoogleCatalog.ITEMS.get(index);
                    AlertDialog.Builder info = new AlertDialog.Builder(this).setTitle(item.title())
                            .setMessage(GoogleCatalog.detail(this, item))
                            .setNegativeButton("Close", null);
                    if (item.playListing()) {
                        info.setPositiveButton("Official Play listing", (notice, which) -> openPlay(item.packageName()));
                    } else {
                        info.setPositiveButton("System settings", (notice, which) -> system(Settings.ACTION_SETTINGS));
                    }
                    info.show();
                }).setNegativeButton("Close", null).show();
    }

    private void shareLog() {
        Intent report = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "PushGuard diagnostic report")
                .putExtra(Intent.EXTRA_TEXT, DiagnosticLog.read(this));
        startActivity(Intent.createChooser(report, "Export diagnostic report"));
    }

    private void showLog() {
        new AlertDialog.Builder(this).setTitle("Diagnostic log")
                .setMessage(DiagnosticLog.read(this))
                .setNegativeButton("Clear log", (dialog, which) -> DiagnosticLog.clear(this))
                .setPositiveButton("Close", null).show();
    }

    private void startDeliveryCheck() {
        if (!FcmTestConfig.enabled(this)) {
            configureFcm();
            return;
        }
        FcmTestService.arm(this);
        fcmHistory.setText(FcmTestService.latest(this));
        message("Delivery check started", "Send the FCM test from your trusted sender. Return here and refresh the receipt. "
                + "If no receipt is recorded, verify that your sender actually accepted the test message.");
    }

    private void delaySettings() {
        int[] seconds = {0, 30, 60, 120};
        String[] labels = {"Off", "30 seconds", "60 seconds", "120 seconds"};
        int current = 0;
        for (int i = 0; i < seconds.length; i++) {
            if (seconds[i] == FcmTestService.delayAlertSeconds(this)) current = i;
        }
        new AlertDialog.Builder(this).setTitle("Mark a received FCM test as delayed")
                .setSingleChoiceItems(labels, current, (dialog, index) -> {
                    FcmTestService.setDelayAlertSeconds(this, seconds[index]);
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private void fcmDialog() {
        if (!FcmTestConfig.enabled(this)) {
            configureFcm();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("FCM test project")
                .setMessage("Enable PushGuard notifications, then get its test token. Send a data-only FCM "
                        + "message with pushguard_test set to 1 from your Firebase project. Keep credentials "
                        + "on your trusted sender. Check the diagnostic log after sending.")
                .setNeutralButton("Remove project", (dialog, which) -> {
                    if (FcmRegistration.busy()) {
                        message("Registration in progress", "Wait for the current request to finish before removing the project.");
                        return;
                    }
                    FcmTestConfig.disable(getApplicationContext());
                    message("Test disabled", "PushGuard has stopped recording test delivery for this project.");
                })
                .setNegativeButton("Allow notifications", (dialog, which) -> requestFcmPermission())
                .setPositiveButton("Get test token", (dialog, which) -> requestToken())
                .show();
    }

    private void configureFcm() {
        LinearLayout form = new LinearLayout(this);
        form.setPadding(dp(24), 0, dp(24), 0);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText project = field(form, "Firebase project ID");
        EditText appId = field(form, "Firebase Android app ID");
        EditText key = field(form, "Firebase Android API key");
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Connect your Firebase project")
                .setMessage("Register " + getPackageName() + " in your Firebase project. "
                        + "Use the Android app values from Firebase. Keep service-account keys off the phone.")
                .setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Connect", null).create();
        dialog.setOnShowListener(event -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                FcmTestConfig.configure(this, project.getText().toString().trim(),
                        appId.getText().toString().trim(), key.getText().toString().trim());
                dialog.dismiss();
                prepareNotificationChannels();
                fcmDialog();
            } catch (IllegalArgumentException | IllegalStateException invalid) {
                project.setError("Use valid Firebase values. If you just removed a project, reopen PushGuard before reconnecting.");
            }
        }));
        dialog.show();
    }

    private void confirmRenewRegistration() {
        if (!FcmTestConfig.enabled(this)) {
            configureFcm();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Renew PushGuard registration")
                .setMessage("This asks Firebase to delete PushGuard’s current test token and obtain another. "
                        + "Update your trusted sender with the returned token. This applies to PushGuard test notifications.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Renew my test token", (dialog, which) -> requestToken(true))
                .show();
    }

    private void retrySettings() {
        if (!FcmTestConfig.enabled(this)) {
            configureFcm();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Retry temporary registration errors")
                .setMessage((RegistrationRetryJob.enabled(this) ? "Automatic retry is on. " : "Automatic retry is off. ")
                        + "After a temporary token request failure, Android can make up to three retries "
                        + "when a network is available and the battery is healthy. Retries keep the existing registration.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Turn off", (dialog, which) -> RegistrationRetryJob.setEnabled(this, false))
                .setPositiveButton("Turn on", (dialog, which) -> {
                    RegistrationRetryJob.setEnabled(this, true);
                    requestToken(false);
                }).show();
    }

    private void requestToken() {
        requestToken(false);
    }

    private void requestToken(boolean renew) {
        if (FcmRegistration.busy()) {
            message("Registration in progress", "Wait for the current token request to finish.");
            return;
        }
        Context app = getApplicationContext();
        var request = FcmRegistration.request(app, renew);
        request.addOnCompleteListener(task -> {
            if (!FcmTestConfig.enabled(app)) return;
            if (task.isSuccessful()) {
                RegistrationRetryJob.cancel(app);
                DiagnosticLog.add(app, renew
                        ? "PushGuard FCM token was renewed. Update the sender and verify delivery."
                        : "PushGuard FCM registration token is available. Test receipt still needs verification.");
            } else {
                boolean queued = !renew && RegistrationRetryJob.queueAfterFailure(app, task.getException());
                DiagnosticLog.add(app, queued
                        ? "Temporary PushGuard FCM registration failure. A network-constrained retry is queued."
                        : "PushGuard FCM registration request did not complete.");
            }
        });
        request.addOnCompleteListener(this, task -> {
            if (!FcmTestConfig.enabled(this)) return;
            if (!task.isSuccessful()) {
                message("Token unavailable", renew
                        ? "Renewal did not finish. If the old token was deleted, obtain a token before retesting."
                        : "Check the Firebase project values, Google Play services and network. See the log for retry status.");
                return;
            }
            String token = task.getResult();
            new AlertDialog.Builder(this).setTitle("FCM test token")
                    .setMessage("Copy this token to your trusted test sender. It identifies this PushGuard installation.")
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Copy token", (dialog, which) -> copyToken(token)).show();
        });
    }

    private void copyToken(String token) {
        ClipData clip = ClipData.newPlainText("PushGuard test token", token);
        if (Build.VERSION.SDK_INT >= 24) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
    }

    private void requestFcmPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, FCM_PERMISSION);
        } else {
            open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()),
                    new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void heading(String title) {
        TextView view = detail(title);
        view.setTextSize(23);
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
    }

    private TextView detail(String text) {
        TextView view = new TextView(this);
        view.setTextSize(15);
        view.setText(text);
        view.setPadding(0, dp(12), 0, dp(8));
        page.addView(view);
        return view;
    }

    private Button button(String caption, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> action.run());
        page.addView(button);
        return button;
    }

    private EditText field(LinearLayout parent, String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        parent.addView(field);
        return field;
    }

    private void message(String title, String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
                .setPositiveButton("Close", null).show();
    }

    private int dp(int amount) {
        return Math.round(getResources().getDisplayMetrics().density * amount);
    }
}
