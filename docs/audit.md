# PushGuard 1.1.0 technical audit

## Scope

The audit covers the application source, manifest, resources, build configuration, package contents, release workflow, and documented behavior. Robolectric runs the native activity on a JVM with simulated Android services. The TCP tests open local sockets. The device procedure below covers Xiaomi-specific behavior, radio transitions, idle delivery, and battery consumption.

## Automated and source verification

- **Android activity simulation.** Seven Robolectric cases on Android 12L and Android 13 cover public settings intents and dialog actions, local posting to the expected channel, blocking behavior, the Android 13 permission request, refreshing after network loss, registering and unregistering on lifecycle transitions, and missing/disabled Play services.
- **TCP tests.** Two JVM cases exercise socket fallback with a listening loopback server and check the no-address case. Google's real endpoint and the phone's radio were outside these tests.
- **Source review and build checks.** Android lint, manifest/package inspection, and signature checks complement the tests. Source review found no scheduled background activity or permissions unrelated to the network and notification features. This is not a runtime leak or battery profile.
- **Fixes applied.** Invalidate stale endpoint results and cancel the displayed check when the activity stops or the network changes. Try multiple DNS results within a bounded TCP time budget. Report unavailable notification channels and handle a permission change between checking and posting.

## Feature and control inventory

| Feature or control | How it works | Recommended use on Xiaomi 17 Pro Max |
| --- | --- | --- |
| Network status | Automatically shows Android's default transport, validation, captive-portal flag, and Data Saver status for PushGuard. It listens for changes while the dashboard is visible. | Check whether the expected transport and internet status appear. Sign into a captive portal before testing. |
| **Check FCM endpoint** | On tap, resolves `mtalk.google.com` using the current network and tries TCP port 5228. It tries up to four returned addresses within a 3.5-second TCP connect budget. The dashboard gives up waiting after 12 seconds, cancels obsolete work, and ignores late results. DNS is managed by Android and may take time to unwind after cancellation. | Run once on Wi-Fi and once on mobile data when comparing delayed notifications. A success confirms a TCP handshake on this network at that moment. |
| **Open Wi-Fi settings** | Opens the system Wi-Fi screen. | Keep your usual configuration and compare with mobile data when a network-specific problem is suspected. |
| Google components | Automatically queries package presence, enabled state, and version for Play services and Play Store in the current Android profile. | If a suspected FCM-dependent app is affected, check whether Play services is enabled. Presence, version, and enablement provide context about the installation. |
| **Open Play services settings** | Opens system application details for Play services, with an installed-apps fallback when the intent is unavailable. | Inspect its state. Leave its data and security controls intact. |
| Notification diagnostics | Shows PushGuard's notification grant, test-channel importance, and Do Not Disturb state. The summary counts selected snapshot findings. | Allow notifications if you want the local test. Check Do Not Disturb if delivery appears silent. |
| **Send local test** | On Android 13+, requests notification permission on tap if needed. Posts one local notification to the test channel. Repeated tests replace the current test entry. If blocked, offers a settings shortcut. | Confirm the entry in the tray. For a sound check, use an audible channel and test when Do Not Disturb permits sound. |
| **Open test channel settings** | Opens the system settings for the **Local display tests** channel. | Leave the channel enabled. Choose whether it should make sound or appear on the lock screen according to your preference. |
| Background snapshot | Shows system Battery Saver, current idle state, and standard Android battery-optimization state for PushGuard and Play services. | Treat it as a snapshot. Xiaomi's private background policy can differ from Android's battery-optimization state. |
| **HyperOS optimization guide** | Opens instructions and an installed-apps shortcut. | Start with notification categories and lock-screen display for the affected app. Try background autostart for that app if needed. |
| **Open battery settings** | Opens the system battery-optimization list. | Keep standard optimization for PushGuard. Try **No restrictions** through the affected app's HyperOS battery settings only if delays persist, then compare and restore the previous setting if it makes no difference. |
| **Open installed apps** | Opens the system app-management list. | Select the affected app and check notifications, background autostart, and battery settings when available. Menu labels depend on the ROM. |

PushGuard has no saved preferences screen or always-on mode. System settings remain under your control. The app has no service, scheduled job, wake lock, or boot receiver. Opening it starts a fresh snapshot. Leaving the dashboard unregisters its network callback, and a stopped or superseded probe cannot update the dashboard. Those design properties reduce background work. Power consumption has not been measured on HyperOS.

## What this means for other apps

- **WhatsApp.** Check WhatsApp's own notification preferences and the relevant message, group, or call category in Android. A local PushGuard test gives a separate display baseline. Use a trusted sender and compare message and call timing if both are affected.
- **Gmail.** Check Gmail notifications for the affected account and label, and confirm mail synchronization is enabled. Use a harmless test email. FCM endpoint reachability alone cannot show whether Gmail synchronized or displayed it.
- **Telegram.** Check in-app notification preferences, muted conversations, and Android categories. Distribution builds can differ in delivery behavior. Compare the specific installed build using a harmless message.
- **Other apps.** The same display, settings, and Wi-Fi/mobile comparison can help regardless of push provider. The endpoint probe is relevant only as a network clue when an app depends on FCM.

Correcting an app's blocked notification category, lock-screen policy, or restrictive background setting can improve that app's behavior. PushGuard cannot read another app's notifications, FCM registration, delivery logs, or connection state. It cannot reconnect Google Play services, change message priority, deliver another app's pending messages, or enforce Xiaomi exemptions. A TCP failure could reflect DNS, transport, an IP address, a firewall, or temporary endpoint availability. FCM uses other endpoints and ports as well. [Firebase network configuration](https://firebase.google.com/docs/cloud-messaging/network-configuration)

## Security and banking compatibility

| Manifest permission | Why it is present |
| --- | --- |
| `ACCESS_NETWORK_STATE` | Reads and observes the default network while the dashboard is visible. |
| `INTERNET` | Performs the user-requested DNS and TCP check. The app sends no application payload and stores no diagnostic history. |
| `POST_NOTIFICATIONS` | On Android 13+, allows the user-requested local test notification. Dashboard checks still work when permission is declined. |

Package visibility is limited to Play services and the Play Store. The launcher is the sole exported component. The app requests no notification-listener, accessibility, VPN, overlay, package-install, or settings-write privileges. No feature requires root, Shizuku, Android debugging, Developer Options, bootloader unlocking, or private APIs. The source contains no banking integrations, account access, device-integrity overrides, or operations on banking app data. Code review found no direct interference pathway. A specific banking app's device policy and behavior on this ROM still require physical verification. PushGuard cannot change the device's Play Integrity verdict.

## Comparison with FCM Guard

[FCM Guard for HyperOS](https://github.com/ReedGAOOO/FCMGuard-HyperOS) documents a watchdog that restores Play services to a Xiaomi-managed background exemption list. Related projects describe legacy settings privileges or Shizuku for vendor-policy changes. Their approach can act on vendor settings on supported builds and depends on access to those settings. PushGuard uses public APIs for symptom isolation, and the user applies any changes through ordinary settings. Locked, idle, and rebooted behavior of either approach depends on the ROM and installed build. [Project and platform research](research.md)

## Physical-device acceptance procedure

Use ordinary installation and settings on the Xiaomi. Record HyperOS build, Android version, app version and source, network type, and whether Battery Saver and Do Not Disturb are enabled. Use harmless test messages and record send and arrival timestamps with the same clocks. A push counts as delayed only relative to your chosen timing threshold and baseline.

1. **Foreground baseline.** Open PushGuard, exercise every shortcut, return to the dashboard, and run the local test with notifications allowed and blocked. Compare notification tray, sound, and lock-screen settings. Compare the displayed Play services state with system app details.
2. **Network handoff.** Run the endpoint test on Wi-Fi and mobile data. Switch during a probe. Check that the old result clears and rerun on the new connection. Compare several harmless app messages before and after each switch.
3. **Screen off and idle.** Use another device to send harmless messages after a short locked interval and again after a realistic unplugged idle interval. Record whether each appeared before unlock. Avoid waking the phone just to inspect its idle indicator.
4. **Closed and restarted.** Separate pressing Home, removing PushGuard from Recents, and rebooting. Unlock once after reboot. Repeat the same app-message baseline with PushGuard closed, then reopen it and verify the snapshot reflects the current network.
5. **Battery and banking.** Compare the phone's battery usage page over comparable periods, first with standard settings and then with a single affected-app exemption if needed. Leave bank app settings alone and verify normal launch and your usual basic workflow privately.

The audit environment had no Xiaomi handset. Real HyperOS menu availability, sound and tray delivery, WhatsApp/Gmail/Telegram delivery, overnight idle and reboot behavior, banking behavior, and measured power and memory remain pending.
