# Spoofer — privacy lab

An experimental Android 10+ modern LSPosed module and fluid native Android configuration UI. **Not device-certified.** Use only for your own controlled applications and authorized privacy/compatibility testing.

## Runtime support
- Android API 29+; compile/target SDK 36; Java 17, AGP 9.2.1, Gradle 9.4.1.
- Compiles with libxposed API 102.0.0 and service 101.0.0, with `minApiVersion=101`, `targetApiVersion=102`.
- Requires a modern LSPosed-compatible framework advertising remote preferences. Only the module's app process writes Xposed service preferences; hooked app processes read them.
- `net.roslegacy.prod` is eligible for scoped lifecycle diagnostics, but remains **diagnostics-only**: no model, device identity, or privacy value hook is installed in the game. Security, ban, attestation, and application identity mechanisms are not bypassed.

## Configuration
The low-glare, scrollable Android UI keeps the original profile picker, all privacy toggles, configuration save/reset, scope display, and diagnostics. After saving, force-stop and restart an appropriately scoped test app. The current values shown in the UI are requested settings, **not evidence** that hooks executed in another app.

Remote preferences are read-only when accessed from injected applications. Every privacy hook is initialized independently. A missing, invalid, or unreadable preference must never cause identifier generation or abort unrelated registration. Per-feature logs report `DISABLED`, `CONFIG_ERROR`, `REGISTERED`, `PARTIAL`, `UNAVAILABLE`, or `FAILED`. `REGISTERED` means hook installation succeeded, **not** that a runtime call was intercepted or modified.

## Identifier behavior
The UDID control works **only** for the locally controlled `dev.spoofer.privacy.fixture` test application. The module UI provisions the fixture's test UUID on save when enabled; Randomize All re-rolls it. Hooked applications never call `SharedPreferences.edit()`. An absent, malformed, or wrongly typed UUID leaves original Android APIs untouched. In the fixture, original getter calls run first so their security checks, exceptions, and unavailable/null results remain intact.

The game-specific diagnostics-only mode and fixture-only guard prevent this control from fabricating security-sensitive identifiers for third-party apps. Other privacy redactions remain opt-in and API-dependent; only values returned by successful original Android API calls can be redacted. Optional Google SDK APIs may not exist in some app classloaders.

## Registered privacy families
- Public model labels (best effort, with readback and rollback).
- Explicit GSF Android ID queries; Google Advertising ID and App Set ID when SDK types exist.
- MediaDrm deviceUniqueId; public telephony manufacturer, TAC, line and subscription numbers, hardware serial, and carrier methods.
- Wi-Fi identity and scans, Bluetooth identity.
- UDID test override for the controlled fixture only.

The module does not change hardware, attestations, permissions, native identifiers, or unrelated applications' security logic. It does not intercept emergency calls.

## Build and tests
Install JDK 17, Gradle 9.4.1, Android SDK platform 36 and build-tools 36.0.0:

```sh
gradle --no-daemon --stacktrace :app:testDebugUnitTest
gradle --no-daemon --stacktrace :app:assembleDebug
$ANDROID_HOME/build-tools/36.0.0/apksigner verify app/build/outputs/apk/debug/app-debug.apk
```

To build the separate local test fixture (not included in the module distribution artifact):

```sh
gradle --no-daemon :fixture:assembleDebug
```

The GitHub Actions build runs JUnit tests, assembles the module APK, verifies `META-INF/xposed/java_init.list` and target API version, then checks the APK signature and publishes the debug APK and SHA-256 checksum. CI cannot verify live LSPosed hooking.

## Game lifecycle diagnostics
`net.roslegacy.prod` is now eligible under the package scope guard. When scoped,
the module logs both early package-load and package-ready milestones. It performs
a read-only check of remote preference availability and master-switch state at
package-ready, but does not install value-changing hooks into the game. A
successful log entry is *not* proof of identifier spoofing. This distinction
lets you distinguish framework loading, package eligibility, and hook behavior
without weakening game identification or security protections.

## Device verification
1. Install the module, enable its LSPosed scope only for a dedicated test app, connect the service in the UI, save the desired settings.
2. Force-stop and relaunch the test app after each setting change. Check the Xposed log for `Spoofer` registration status and any exception stack traces.
3. Read relevant public Android APIs in the test application and compare with the original results. Verify an unconfigured fixture has unchanged values and no preference writes from its process.
4. Verify the original permission exceptions still occur, test nullable API returns, and ensure disabling a single feature does not disable others.
5. Test separately on Android 10, 12, 14, 15, and 16. No runtime results are claimed without device logs.

## Scope
Never select system services or applications that you do not own or have permission to test. If a feature is logged `UNAVAILABLE`, the appropriate behavior is to retain original Android functionality; do not infer successful spoofing from a successful compilation.
