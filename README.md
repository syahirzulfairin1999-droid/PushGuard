# PushGuard

PushGuard is a native Android app for troubleshooting delayed or missing push notifications on HyperOS China ROM, with the Xiaomi 17 Pro Max as the intended test device. It works on Android 8.0 and later.

## Advanced Google Services and FCM

Open **Optimize Google Services** for firmware details, the Google component scan, official installation links, diagnostic reports, scheduled checks, and an optional real FCM test. See the [1.4 functional audit and recovery comparison](docs/functional-audit-1.4.md) and the [advanced setup report](docs/advanced.md).

## What it checks

| Check | What you can learn |
| --- | --- |
| Live network status | Default transport, Android internet validation, captive portal, and Data Saver status for PushGuard. Updates while the dashboard is open. |
| FCM endpoint | An on-demand DNS lookup and TCP handshake to Google's `mtalk.google.com:5228` on the current network. Compare Wi-Fi and mobile data. |
| Google components | Installation, enabled state, and version of Google Play services and the Play Store in the current profile. The Play services guide explains its role in FCM and suggests checks based on the detected state. |
| Local notification | Whether PushGuard can post to its own test channel. The dashboard checks the app permission, channel importance, and Do Not Disturb. |
| Power and HyperOS | Current battery saver and idle state, Android battery optimization status, and a guided settings checklist for affected apps. |

## Install

For a direct APK, use the latest [GitHub release](https://github.com/syahirzulfairin1999-droid/PushGuard/releases/latest). The Actions build is also available as a ZIP:

1. Open the repository's **Actions** tab and select a successful **Android** run.
2. Download and extract the **PushGuard-debug** artifact. Open `app-debug.apk` with Android's package installer. If prompted, Android may require you to allow installation from your chosen download or file manager app.
3. Open PushGuard and tap **Send local test**. Grant notification permission if prompted, then check the notification tray.
4. Tap **Check FCM endpoint** on Wi-Fi and again on mobile data. Follow the **HyperOS optimization guide** and compare the same harmless push test with the screen on, locked, idle, and after a network switch.

The direct release APK is signed and non-debuggable. The Actions artifact is a separate debug-signed APK. Android requires matching signatures for in-place updates. If you installed the earlier Actions APK, uninstall PushGuard before switching to the direct release APK.

## Android and HyperOS limits

Google Play services presence and one reachable FCM endpoint are preliminary checks. They cannot confirm delivery, registration, or the health of an existing FCM connection. A failed probe can also reflect DNS, routing, a temporary outage, or availability of that specific port or endpoint. The local test exercises Android notification display without Firebase.

Android sandboxes other apps' notification channels and FCM registrations. HyperOS may impose additional background controls that public Android APIs cannot inspect. PushGuard opens normal Android settings for user-directed changes and cannot keep Google Play services alive or enforce a change in background policy. Monitoring pauses when the dashboard closes, and the current idle state can change as soon as the phone wakes.

PushGuard does not read other apps' notifications, messages, passwords, or OTPs. It uses no privileged access, debugging mode, hidden APIs, account access, or system writes. Endpoint scans use DNS and a TCP handshake. The optional Firebase test sends the registration traffic required by the Firebase SDK after you configure your own project. Diagnostic logs stay local unless you export them. There is no analytics SDK.

See the [technical audit and device acceptance procedure](docs/audit.md), and [research and device validation](docs/research.md) for the upstream projects, Android references, and manual test procedure.

## Build

Install JDK 17 and Android SDK Platform 36 with Build Tools 36.0.0. Set `ANDROID_HOME` or specify `sdk.dir` in `local.properties`.

```sh
./gradlew lintDebug testDebugUnitTest assembleDebug
```

APK path: `app/build/outputs/apk/debug/app-debug.apk`.
