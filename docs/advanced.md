# PushGuard 1.3.0 · Google Services and FCM

## Start on the Xiaomi

1. Install the signed direct APK. It uses the same key and package as 1.1.0. If the package installer reports a signature conflict with a GitHub Actions debug APK, uninstall that debug copy first.
2. Open **Optimize Google Services** and record the device model, Android release/API level, build display and full incremental firmware string. Check the same fields in **Settings → About phone**. The app recognizes common region suffixes when present. A suffix is a hint, and the public Android fields may omit it. The report of **HyperOS 4.0.8.0** does not establish the full build, underlying Android release, or regional firmware image on this specific handset.
3. Opening **Optimize Google Services** starts a scan. Tap **Scan now** to repeat it. If Play services is disabled, open its app details and use the system **Enable** button if offered. If it is missing or needs an update, use Xiaomi's built-in **Basic Google services** option if available or the official Play listing. Return and PushGuard rescans. On a ROM with no supported installation path, check the vendor's support for that exact build.
4. Run **Send local test** first when narrowing display problems. Then test a delayed app with the screen locked and repeat on Wi-Fi and mobile data. For a single affected app, review its notification categories, lock-screen options, background data, and autostart in HyperOS. Start with the usual optimized battery policy. Try **No restrictions** only where the ROM offers it and a controlled comparison helps.
5. Leave scheduled checks off until needed. During diagnosis start at 30 or 60 minutes and keep the battery-low constraint. Turn on the reboot option if desired. Foreground network rechecks are optional. Stop scheduled checks when finished.

## What the engine can act on

| Area | Evidence or action | User or platform requirement |
| --- | --- | --- |
| Play services | Reads enabled state and version. Google's availability API can report missing, disabled, update required, invalid installation, updating, or available. The update result refers to the Google SDK requirement. | Open system app details or the official Play listing. A successful availability check is evidence for the SDK, not a warranty for every Google service. |
| Service framework and accounts | Checks GSF and the optional standalone Google Account Manager package. Reads the public system auto-sync setting. | Use system account sync settings to verify account-by-account behavior. Some builds bundle account support and require ROM privileges. |
| Play Store and Google apps | Shows package visibility for Play Store and the Google apps in the catalog. For public apps, opens their official Play listings. | The store/system installer handles signature enforcement, Android version, supported CPU ABI, dependencies, and update compatibility. PushGuard does not download, parse or install standalone APKs. |
| Google Basic Services, Autostart, background control | Shows Android Battery Saver, idle state, Play services Doze exemption, PushGuard background restriction and PushGuard Data Saver. Provides normal Settings shortcuts. | Xiaomi Basic Google services, hidden autostart, restricted network state of other apps, and Xiaomi PowerKeeper controls are outside the public platform API. |
| FCM endpoint and interruptions | Checks a network-bound DNS/TCP connection to the documented FCM endpoint on TCP 5228. Foreground network rechecks observe the default network. Jobs recheck snapshots and log observations across time. | A probe can fail on a specific network without proving the FCM session is down. There is no system-wide reconnect call. The Firebase SDK handles delivery and its own transport on supported devices. |
| Optional Google functions | Catalog covers Contacts Sync, Calendar Sync, Location, Backup, Autofill, Maps Timeline, Wallet, Android Auto, Quick Share, Find Hub, Gemini, Circle to Search and Play Protect certification. | Package evidence does not expose selected providers, region eligibility, certification, account data, privileged features, or accessory pairing. Open each feature's official listing or Settings to confirm. |
| Recovery and update observations | Rescans after returning from official settings or installation pages. During scans, compares current firmware and Play services installation/update state with prior observations. | Privileged recovery for another app is outside supported APIs. Firmware and GMS updates are detected at the next scan rather than promised as immediate background events. |
| Background checks | Opt-in Android JobScheduler job with 15/30/60/120-minute interval choices, battery-low constraint, optional reboot persistence and capped local history. No custom always-on service or custom wake lock. | Doze, force-stop, HyperOS and Android scheduling can defer or suspend jobs. Monitoring does not guarantee activity at any specific time. |

### China ROM and Global ROM

Global GMS integration depends on the exact OEM firmware and certification. Having a visible Play Store or sideloaded app is insufficient to establish system privileges, account sync, Wallet eligibility or Android Auto integration. On a China ROM, some builds expose a Basic Google services switch and some Google components may be pre-integrated. The exact licensed integration and firmware configuration are model and build specific. PushGuard does not attempt to upgrade the ROM, replace privileged packages, change Play Protect, or spoof certification. Check certification under **Play Store → Settings → About**. [Google Play Protect certification](https://support.google.com/googleplay/answer/7165974)

[FCM Guard](https://github.com/ReedGAOOO/FCMGuard-HyperOS/tree/399af21) documents restoring a Xiaomi-private allowlist entry with an older Android target and settings-write permission. PushGuard's measurable additions are official Play services status checks, package and firmware reporting, recommended official installation channels, battery-constrained scheduled checks, exportable logs and an isolated FCM receipt test. The private allowlist mechanism is outside this release's authorized Android surface. A phone-specific comparison of delivery latency and reliability remains to be measured.

For reported HyperOS 4.0.8.0 delays, compare a known affected app and PushGuard's own FCM test on the same network and lock interval. Multiple FCM clients failing can implicate a shared Play services or network path. A single affected app can still be blocked from fetching content or posting to its own channel. The exact firmware and controlled observations are required before attributing a cause.

## Real FCM delivery test

1. Create or use a **Firebase project you control**. Register Android package `io.github.syahirzulfairin1999droid.pushguard`. Under **Set up or run FCM test**, enter its project ID, Android app ID and Android API key from Firebase project settings. If the API key is restricted to Android signing certificates, use the release APK's current signing certificate. The API key is client configuration. Keep OAuth credentials and service-account keys on the trusted sender.
2. Tap **Allow notifications** if needed and **Get test token**. Copy the token to the trusted sender. Treat the token as private. It is excluded from diagnostic logs and reports.
3. Optionally tap **Start a timed delivery check**. From your trusted FCM HTTP v1 sender, send a **data-only** test containing the marker below. Use high priority only for a time-sensitive, user-visible test. A missing receipt on the app's dashboard is an observation. The sender's submission result is needed to distinguish failure before delivery.
4. Tap **Refresh FCM receipt** or open the diagnostic log. An actual callback records receipt time, the delay from the FCM-supplied sent timestamp where usable, whether the device was interactive or idle, and whether the app asked Android to display the notification. The measured delay depends on the device clock. Use the optional delay threshold to label a received test as delayed.
5. To stop the test, open **Set up or run FCM test → Remove project**. PushGuard stops recording test deliveries, clears local project values and asks Firebase to delete its test registration token.

Example HTTP v1 message body for your own authorized sender:

```json
{
  "message": {
    "token": "<PushGuard test registration token>",
    "data": {"pushguard_test": "1"},
    "android": {"priority": "HIGH", "ttl": "120s"}
  }
}
```

This tests the PushGuard installation and its own notification channel. Testing WhatsApp, Gmail, Telegram or Instagram requires separate harmless messages. A push receipt is distinct from successful display on the lock screen. [Firebase HTTP v1](https://firebase.google.com/docs/cloud-messaging/migrate-v1) · [Message priority](https://firebase.google.com/docs/cloud-messaging/android/message-priority) · [FCM network configuration](https://firebase.google.com/docs/cloud-messaging/network-configuration)

## Permissions and data

PushGuard's own manifest uses network state/internet for probes, notifications for user-requested tests, boot completion permission for jobs with reboot persistence, and read-only sync settings for Android's master sync state. The official Firebase SDK merges an FCM receive permission, a signature-protected receiver integration and a wake-lock permission used by its delivery stack. PushGuard adds no custom wake locks, no package-install permission, no account permission, no notification listener, and no system settings write permission. Device state and up to 40 observations are stored locally. The share sheet exports only on request. FCM uses Google servers only when configured for PushGuard, and token copying is user-initiated. The Play services SDK is used for local package availability validation.

## Verification boundary

Automated tests exercise Android UI and local APIs using Robolectric, plus real local TCP sockets. The firmware-specific result, real remote FCM delivery, Doze and boot execution timing, device power use, Play Protect certification, car and payment features, and bank app compatibility require the actual device. No build has been approved as equivalent to Global ROM from package presence alone.

[Android Build fields](https://developer.android.com/reference/android/os/Build) · [Android job scheduling](https://developer.android.com/reference/android/app/job/JobInfo.Builder) · [Android Doze](https://developer.android.com/training/monitoring-device-state/doze-standby) · [GoogleApiAvailability](https://developers.google.com/android/reference/com/google/android/gms/common/GoogleApiAvailability) · [Xiaomi background autostart](https://www.mi.com/global/support/faq/details/KA-507611/)
