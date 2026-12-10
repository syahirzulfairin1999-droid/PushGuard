# PushGuard research

## Existing HyperOS projects

[FCM Guard for HyperOS](https://github.com/ReedGAOOO/FCMGuard-HyperOS) monitors Xiaomi's vendor-managed background exemption list and restores an entry for Google Play services. [NotiGuard](https://github.com/Liuchijang/NotiGuard) documents a legacy Android target for vendor setting writes, with Shizuku for additional changes. [HyperOS FCM Fix](https://github.com/dingwen07/hyperos-fcm-fix) describes shell-level changes to PowerKeeper and Greezer. These approaches depend on system writes or privileges outside PushGuard's requirements. Their observations are useful leads. They do not establish the cause of every delayed notification on a Xiaomi 17 Pro Max.

## Delivery and display

- [Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby) can defer background network access and work. The device's present idle state is a snapshot, and the state observed after unlocking may differ from the state when a push was sent.
- [Firebase message priority](https://firebase.google.com/docs/cloud-messaging/android/message-priority) matters for idle delivery. Normal-priority messages may wait. High priority is intended for time-sensitive, user-visible notifications and may be deprioritized if misused. The sending app or service sets priority.
- [Notification permissions](https://developer.android.com/develop/ui/views/notifications/notification-permission) and [channels](https://developer.android.com/develop/ui/views/notifications/channels) govern display. A local PushGuard notification tests Android's display path for PushGuard. It does not traverse Firebase.
- [Google Play services availability](https://developers.google.com/android/reference/com/google/android/gms/common/GoogleApiAvailability) can be checked independently of FCM delivery. Package presence, version, and enabled state are preliminary observations. Android exposes no public API for reading another app's FCM registration token or the internal FCM socket in Google Play services.
- [FCM network configuration](https://firebase.google.com/docs/cloud-messaging/network-configuration) documents the network access FCM requires. Android's validated-internet indicator is useful during Wi-Fi and mobile-data comparisons, but validation alone does not establish FCM reachability.

## HyperOS checks

[Xiaomi's background autostart guidance](https://www.mi.com/global/support/faq/details/KA-507611/) and [community documentation for Xiaomi](https://dontkillmyapp.com/xiaomi) describe background and notification controls. Availability and menu labels vary by ROM, model, and build. Check the affected app's notification categories, lock-screen display, background autostart, and app battery setting through the visible Settings UI. Compare one change at a time. Battery exemptions can raise power usage.

## Device validation

On the Xiaomi 17 Pro Max, compare several harmless test notifications from the same sender under each condition: screen on, locked briefly, locked for an extended idle period, and after switching between Wi-Fi and mobile data. Record send and visible times manually. Compare with the local display test. Verify that the same affected app is enabled for notifications and that its relevant channel can appear on the lock screen. This requires only ordinary device settings and installation.
