# APK-ADB-installer

Android app for direct APK installation through Android Wireless Debugging (ADB TLS), without Google Play or an external adb binary.

## Included
- Wireless ADB pairing using the six-digit Android pairing code.
- Direct APK streaming installation through ADB.
- APK file association so Android can offer this app from a file manager.
- Optional attempt to delete the original APK after a successful install (off by default).
- Local native UI; it opens offline.
- GitHub Actions workflow to build a debug APK.

## Build
Open the **Actions** tab and run **Build APK**, or push a commit to `main`. Download the `APK-ADB-installer-debug` artifact from the completed workflow.

## Use
1. Enable Developer options > Wireless debugging on the Android device to be managed.
2. If APK Installer is running on the same phone, use 127.0.0.1 as the host. The local-device detector fills this automatically. If you are pairing a different phone, use that phone's LAN IP.
3. Open Pair device with pairing code and enter its pairing port and six-digit code. Then return to the Wireless debugging screen and enter its separate main connection port.
4. Select an APK or open an APK file in the file manager and choose APK Installer.
5. Tap Install using ADB.

The app and target device must be on the same local network. The app supports both same-phone and separate-device ADB TLS connections. For the same phone, connect through loopback (127.0.0.1), not the phone's Wi-Fi address; Android may reject a connection routed back through its own Wi-Fi interface. For a separate phone, use its LAN address. The app uses the standard ADB TLS pairing and transport protocol (Android 11+); Android 17 / ADB Wi-Fi 2.0 changes service discovery and network handling, not the underlying TLS ADB transport. Keep the app's target SDK below 37 unless ACCESS_LOCAL_NETWORK runtime permission support is added; Android 17 grants legacy apps with INTERNET local-network access implicitly.

## Important limitations
- The app UI is local and can open without Internet. This initial repository version does not yet include a verified offline component updater.
- Updates to native Kotlin/ADB code require a new signed APK; Android will require user confirmation to install it.
- Android may refuse deletion of a shared APK file; the app reports whether deletion succeeded.
- This project has not yet been confirmed to compile or run on a physical device. Check the Actions build result before installing.
