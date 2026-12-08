# Spoofer — privacy lab

A clean-room Android 10+ LSPosed module with a low-glare charcoal and sage native Android UI. The reference is the [Device Emulator feature list](https://github.com/Xposed-Modules-Repo/dev.device.emulator); no original implementation is copied.

**Experimental 0.3.4** — source and CI configuration, not a device-tested release. This project is for privacy controls and authorized application testing, not identity fabrication, attestation or anti-abuse bypass.

## Compatibility
- Android 10+ (minSdk 29), compile SDK 36, target SDK 36.
- Modern libxposed API 101 minimum and target (SDK 36-compatible dependencies); requires a framework with modern remote preferences. API 102 framework compatibility depends on its backward-compatibility support. Classic API 82-only and experimental API 100 frameworks are not supported.
- Java 17, Android Gradle Plugin 9.2.1, Gradle 9.4.1.
- No root shell, network permission, or system-server hooks.

## Fluid dashboard
The main dashboard has no ROM & Framework section. Framework status stays visible, while ROM details, scope and copyable diagnostics are accessible from Info. Rounded surfaces, a restrained gradient and short system-animation-aware transitions provide a low-glare interface. The profile card and Info dialog display a locally generated 16-character lowercase hexadecimal test reference. Randomize test reference changes it independently; Randomize All also regenerates it. The value is stored in Spoofer's private preferences and is never exposed to hooked applications or used for authentication. This is not a device UDID or a fix for the game's null-array exception.

## Android ID crash prevention
The former Android ID redaction hook has been retired for all scoped applications. It returned null even when Android supplied a valid identifier, which can trigger unsafe legacy hardware-address fallback code. The module now leaves Settings.Secure Android ID untouched. The old preference is ignored and removed on the next save. Randomize All no longer enables this redaction. This does not override Android permissions or fix a null identifier genuinely returned by the OS. The game-specific exclusion below remains in place.

## Crash compatibility exclusion
`net.roslegacy.prod` is excluded from both early model replacement and all privacy hooks. The original API behavior and app security checks remain untouched. The scope dialog marks the exclusion. For a clean baseline, remove the game from LSPosed scope, force-stop, and relaunch. The exclusion prevents this module's value modifications in the game but does not guarantee that unrelated game, ROM or other module failures are resolved. No game shutdown, authentication or integrity checks are intercepted.

## Custom ROM compatibility
The app uses public Android APIs and does not require Google Play services to launch or configure. ROM detection is a read-only best-effort hint based on the public build display/host labels; a ROM that does not expose its name will appear as unidentified Android. crDroid, LineageOS, Evolution X, PixelOS and AOSP hints are supported, with no change to the host ROM. GMS client hooks are optional and absent libraries are logged rather than treated as errors. Framework connection, negotiated API, remote preferences capability, API protection and scope count are shown in the dashboard. Diagnostics can be copied without collecting unique hardware identifiers. The module explicitly uses protective exception handling for hook failures, preserves original permission exceptions, and excludes system processes. No verified runtime certification for any custom ROM is claimed.

## Device profiles
Choose from 15 public Google Pixel and Samsung model labels. Randomize All selects a different model and enables the existing privacy redactions, then saves with confirmation. The preview displays the requested profile, not observed values inside another app. At early package load the module attempts to update only the public Build.MODEL, BRAND and MANUFACTURER fields in eligible app processes and checks readback. Android may reject static final field writes; logs report failures and the module attempts rollback. No changes to device fingerprints, OS version, attestation, hardware identifiers or system services. Use this for authorized compatibility tests only.

To verify runtime behavior, scope a user-installed test app, force-stop it after saving, reopen it, and inspect the LSPosed module logs for the Spoofer tag. Look for "Model label fields updated and read back", "Profile skipped", or "Model label update unavailable". Directly cached values and native/system API reads are not covered. Restore defaults and restart scoped apps to remove the changes.

## Feature coverage
These hooks attempt to redact public API results **after** original calls, keeping platform permission errors. A hook may be unavailable on some devices or obfuscated SDKs. The app does not change the real hardware identifiers.
| Reference feature | Implementation |
|---|---|
| Android ID | Original platform value retained; null-producing hook retired |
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
