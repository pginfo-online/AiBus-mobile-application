# AiBus Android

## USB sandbox

The debug app enforces sandbox sessions. The release app enforces production sessions. The default debug URL points to the remote API, which can reject test checkout when configured for live payments. For checkout testing use a sandbox backend and a separate package on the phone.

Start the backend with simulated SMS, demo inventory and sandbox credentials as described in the [USB verification report](verification/usb-dec25/README.md). Run these commands from the mobile directory.

```sh
adb devices
adb reverse tcp:4187 tcp:4187
./gradlew -PAIBUS_USB_UAT=true :app:installDebug :app:installDebugAndroidTest
adb shell am start -n com.worknai.aibus.uat/com.worknai.aibus.MainActivity
```

Reapply the port forwarding after a USB reconnect. The UAT application expects the local server on port 4187. For a remote sandbox, set the Gradle property AIBUS_API to its HTTPS API root ending in /api/v1/ and omit AIBUS_USB_UAT. Install the debug package with `./gradlew :app:installDebug`.

## Build checks

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Use the release signing and distribution workflow for store builds. Keep payment credentials on the backend.

See the [Cashfree checkout verification report](verification/cashfree/2026-12-26.md) for sandbox results, repeatable checks and release requirements.

## Debugging against the live API

Use this configuration for non-payment checks only. The debug app refuses production checkout.

```sh
adb devices
./gradlew clean :app:installDebug \
  -PAIBUS_API=https://api.aibus.store/api/v1/ \
  -PAIBUS_USB_UAT=false

adb shell am start -n com.worknai.aibus.debug/com.worknai.aibus.MainActivity
```
