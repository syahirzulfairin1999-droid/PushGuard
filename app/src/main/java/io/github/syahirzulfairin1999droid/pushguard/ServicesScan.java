package io.github.syahirzulfairin1999droid.pushguard;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.PowerManager;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailabilityLight;

final class ServicesScan {
    static final String PLAY_SERVICES = "com.google.android.gms";
    static final String FRAMEWORK = "com.google.android.gsf";
    static final String PLAY_STORE = "com.android.vending";
    static final String LEGACY_ACCOUNT_MANAGER = "com.google.android.gsf.login";

    private ServicesScan() {}

    record Component(String state, boolean installed) {}
    record Result(Component playServices, Component framework, Component store, Component account,
                  String availability, String internet, String dataSaver, String sync, String power,
                  String endpoint, int playServicesCode) {
        String details() {
            return "Google Play services: " + playServices.state()
                    + "\nGoogle Services Framework: " + framework.state()
                    + "\nGoogle Play Store: " + store.state()
                    + "\nSeparate Google Account Manager: " + account.state()
                    + "\nPlay services API check: " + availability
                    + "\nInternet: " + internet
                    + "\nData Saver (PushGuard): " + dataSaver
                    + "\nAuto-sync (system): " + sync
                    + "\n" + power
                    + "\nFCM endpoint: " + endpoint;
        }

        String summary() {
            return "Play services " + availability + "; internet " + internet + "; " + endpoint;
        }
    }

    static Result run(Context context) {
        recordVersionChanges(context);
        Component play = readPackage(context, PLAY_SERVICES);
        Component framework = readPackage(context, FRAMEWORK);
        Component store = readPackage(context, PLAY_STORE);
        Component account = readPackage(context, LEGACY_ACCOUNT_MANAGER);
        int code = GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context);
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        Network active = connectivity.getActiveNetwork();
        NetworkCapabilities capabilities = active == null ? null : connectivity.getNetworkCapabilities(active);
        boolean validated = capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        String internet = active == null ? "no default network" : validated ? "validated" : "unverified";
        String dataSaver = switch (connectivity.getRestrictBackgroundStatus()) {
            case ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "restricted";
            case ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "exempt";
            case ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> "off";
            default -> "unknown";
        };
        String sync = ContentResolver.getMasterSyncAutomatically() ? "on" : "off";
        PowerManager power = context.getSystemService(PowerManager.class);
        ActivityManager activity = context.getSystemService(ActivityManager.class);
        String background = "Battery Saver: " + (power.isPowerSaveMode() ? "on" : "off")
                + "\nDevice idle at scan: " + (power.isDeviceIdleMode() ? "yes" : "no")
                + "\nBackground restriction (PushGuard): "
                + (android.os.Build.VERSION.SDK_INT < 28 ? "unavailable"
                        : activity.isBackgroundRestricted() ? "restricted" : "not restricted")
                + "\nBattery optimization (Play services): " + (!play.installed() ? "unknown"
                        : power.isIgnoringBatteryOptimizations(PLAY_SERVICES) ? "exempt" : "active");
        String endpoint = active == null ? "not checked (offline)"
                : Thread.currentThread().isInterrupted() ? "check cancelled" : EndpointProbe.check(active);
        if (active != null && !active.equals(connectivity.getActiveNetwork())) {
            endpoint = "network changed during check";
        }
        return new Result(play, framework, store, account, availability(code), internet,
                dataSaver, sync, background, endpoint, code);
    }

    @SuppressWarnings("deprecation")
    private static synchronized void recordVersionChanges(Context context) {
        SharedPreferences versions = context.getSharedPreferences("observed_versions", Context.MODE_PRIVATE);
        String firmware = Build.FINGERPRINT;
        String previousFirmware = versions.getString("firmware", null);
        long servicesUpdated;
        try {
            servicesUpdated = context.getPackageManager().getPackageInfo(PLAY_SERVICES, 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException unavailable) {
            servicesUpdated = -1;
        }
        long previousServices = versions.getLong("play_services", servicesUpdated);
        if (previousFirmware != null && !firmware.equals(previousFirmware)) {
            DiagnosticLog.add(context, "The Android firmware changed since the previous scan.");
        }
        if (previousServices != servicesUpdated) {
            DiagnosticLog.add(context, "Google Play services installation or update time changed since the previous scan.");
        }
        versions.edit().putString("firmware", firmware).putLong("play_services", servicesUpdated).apply();
    }

    @SuppressWarnings("deprecation")
    static Component readPackage(Context context, String name) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(name, 0);
            String availability = info.applicationInfo == null ? "state unknown"
                    : info.applicationInfo.enabled ? "enabled" : "disabled";
            return new Component(availability + (info.versionName == null ? "" : " · " + info.versionName), true);
        } catch (PackageManager.NameNotFoundException unavailable) {
            return new Component("not visible in this profile", false);
        }
    }

    static String availability(int code) {
        return switch (code) {
            case ConnectionResult.SUCCESS -> "available";
            case ConnectionResult.SERVICE_MISSING -> "missing";
            case ConnectionResult.SERVICE_DISABLED -> "disabled";
            case ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> "update required by the Google SDK";
            case ConnectionResult.SERVICE_INVALID -> "invalid or incompatible installation";
            case ConnectionResult.SERVICE_UPDATING -> "update in progress";
            default -> "unverified (Google result " + code + ")";
        };
    }
}
