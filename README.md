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
2. Open Pair device with pairing code. Enter its IP, pairing port and six-digit code in the app.
3. Return to the Wireless debugging screen and enter its main connection port (not the pairing port).
4. Select an APK or open an APK file in the file manager and choose APK Installer.
5. Tap Install using ADB.

The app and target device must be on the same local network. The usual supported setup is installing to a separately paired Android device. Android may restrict connecting an ADB client to its own adbd instance on the same phone.

## Important limitations
- The app UI is local and can open without Internet. This initial repository version does not yet include a verified offline component updater.
- Updates to native Kotlin/ADB code require a new signed APK; Android will require user confirmation to install it.
- Android may refuse deletion of a shared APK file; the app reports whether deletion succeeded.
- This project has not yet been confirmed to compile or run on a physical device. Check the Actions build result before installing.
