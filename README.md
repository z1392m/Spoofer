# Spoofer — privacy lab

A clean-room Android 10+ LSPosed module with a dark-green native Android UI. The reference is the [Device Emulator feature list](https://github.com/Xposed-Modules-Repo/dev.device.emulator); no original implementation is copied.

**Experimental 0.1.0** — source and CI configuration, not a device-tested release. This project is for privacy controls and authorized application testing, not identity fabrication, attestation or anti-abuse bypass.

## Compatibility
- Android 10+ (minSdk 29), compile SDK 36, target SDK 36.
- Modern libxposed API 101 minimum and target (SDK 36-compatible dependencies); requires a framework with modern remote preferences. API 102 framework compatibility depends on its backward-compatibility support. Classic API 82-only and experimental API 100 frameworks are not supported.
- Java 17, Android Gradle Plugin 9.2.1, Gradle 9.4.1.
- No root shell, network permission, or system-server hooks.

## Feature coverage
These hooks attempt to redact public API results **after** original calls, keeping platform permission errors. A hook may be unavailable on some devices or obfuscated SDKs. The app does not change the real hardware identifiers.
| Reference feature | Implementation |
|---|---|
| Android ID | Settings.Secure.getString redaction |
| GSF ID | Empty cursor for explicit android_id query |
| Advertising ID | Standard zeroed value on public GMS client class |
| App ID | App Set ID public client class redaction; other app IDs not covered |
| Media DRM ID | Empty deviceUniqueId byte array |
| Manufacturer code / TAC | Public TelephonyManager methods when present |
| Phone number | Public line and subscription methods |
| Emergency number | Not modified for safety |
| Serial | Build.getSerial redaction; not static fields or native reads |
| Network carrier | Public operator name/code methods |
| Wi-Fi name / MAC | Public WifiInfo methods |
| Bluetooth name / MAC | Local adapter methods only |
| Fake Wi-Fi scan list | Empty scan list instead of invented networks |
| Fake Bluetooth scan list | Not implemented; callbacks and discovered-device identifiers untouched |

## Install
Download the debug APK from a successful [Actions run](https://github.com/z1392m/Spoofer/actions), install, enable the module in a modern LSPosed manager and select only apps you intend to test. Open Spoofer, confirm framework connection, turn on individual controls and the master switch, save, then force-stop and reopen scoped apps. Controls are disabled by default. Restore defaults to remove redactions at next app start. System/updated-system apps and the module itself are excluded. Some apps may malfunction with redacted results.

## Build
Install JDK 17, Gradle 9.4.1 and Android SDK platform 36/build-tools 36.0.0.
```sh
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```
The CI job checks module metadata and the APK signature before uploading Spoofer-debug with a SHA-256 checksum. Debug signing is for testing only; configure a persistent signing key before distribution. The project uses a CI-provisioned Gradle distribution rather than a committed wrapper.

## Validation
Unit tests cover the scope guard and feature registry. Runtime validation requires a rooted device with a supported LSPosed implementation; test each hook on Android 10, 12, 14, 15, 16 and newer versions before relying on it. No claim of full feature parity or runtime compatibility is made.
