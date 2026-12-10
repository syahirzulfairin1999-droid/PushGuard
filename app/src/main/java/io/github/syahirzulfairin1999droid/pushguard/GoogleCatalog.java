package io.github.syahirzulfairin1999droid.pushguard;

import android.content.Context;
import android.os.Build;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class GoogleCatalog {
    record Item(String title, String packageName, boolean playListing, String caveat) {}
    static final List<Item> ITEMS = Collections.unmodifiableList(Arrays.asList(
            new Item("Contacts Sync", "com.google.android.syncadapters.contacts", false,
                    "May be bundled. Verify actual contact sync in Google account settings."),
            new Item("Calendar Sync", "com.google.android.syncadapters.calendar", false,
                    "May be bundled. Verify actual calendar sync in Google account settings."),
            new Item("Google Autofill", "com.google.android.gms", false,
                    "Check the selected system autofill provider. Presence of Play services alone does not show the selection."),
            new Item("Google Location Services", "com.google.android.gms", false,
                    "Check Location services and Google Location Accuracy in Settings."),
            new Item("Google Backup", "com.google.android.gms", false,
                    "Check the Backup page in system Settings. The account and last backup are not read by PushGuard."),
            new Item("Google Maps Timeline", "com.google.android.apps.maps", true,
                    "Maps package only. Timeline is an account and app setting."),
            new Item("Google Wallet", "com.google.android.apps.walletnfcrel", true,
                    "Package only. Payments depend on device, region, account and Google eligibility."),
            new Item("Android Auto", "com.google.android.projection.gearhead", true,
                    "Package only. Car connection can depend on the ROM and privileged integration."),
            new Item("Quick Share", "com.google.android.gms", false,
                    "May be integrated into Play services or the ROM. Verify the option in Settings."),
            new Item("Google Find Hub", "com.google.android.apps.adm", true,
                    "Optional client app. Remote finding depends on device and account configuration."),
            new Item("Google Gemini", "com.google.android.apps.bard", true,
                    "Optional app. Availability also depends on region and account."),
            new Item("Circle to Search", "com.google.android.googlequicksearchbox", true,
                    "Google app package only. The gesture requires support from the device and ROM.")
    ));

    private GoogleCatalog() {}

    static String device() {
        return Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nBuild display: " + Build.DISPLAY
                + "\nFirmware build: " + Build.VERSION.INCREMENTAL
                + "\nCPU: " + String.join(", ", Build.SUPPORTED_ABIS)
                + "\nROM region hint: " + regionHint(Build.VERSION.INCREMENTAL, Build.DISPLAY);
    }

    static String regionHint(String incremental, String display) {
        java.util.regex.Matcher region = java.util.regex.Pattern.compile(
                "\\bOS[0-9]+(?:\\.[0-9]+)+\\.[A-Z0-9]{3}(CN|MI|EU|IN|ID|RU|TR|TW|JP)XM\\b")
                .matcher((incremental + " " + display).toUpperCase(java.util.Locale.ROOT));
        if (!region.find()) return "unverified from the public build fields";
        return switch (region.group(1)) {
            case "CN" -> "China (CNXM suffix)";
            case "MI" -> "Global (MIXM suffix)";
            case "EU" -> "Europe (EUXM suffix)";
            default -> region.group(1) + "XM firmware suffix";
        };
    }

    static String detail(Context context, Item item) {
        ServicesScan.Component component = ServicesScan.readPackage(context, item.packageName());
        return item.title() + "\nPackage indicator: " + component.state() + "\n" + item.caveat();
    }
}
