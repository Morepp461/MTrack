# Install MTrack on Android

This guide applies to the debug APK produced by the Android CI workflow. A debug APK is for installation and testing; it is not the signed Google Play release package.

## Download the build

1. Open the Morepp461/MTrack repository in GitHub.
2. Open **Actions** and select the latest successful **Android CI** run for the active implementation branch.
3. In the run's **Artifacts** section, download `mtrack-debug-apk`.
4. Extract the ZIP on the Android device. It should contain `app-debug.apk`.
5. Open the APK and follow Android's installation prompt. If Android asks, allow the file manager or browser used for this one installation to install unknown apps. Turn that permission back off afterward if you do not need it.

Only install builds from the official MTrack repository and verify the workflow run is successful.

## Signed release APK

After the publisher configures the required GitHub Actions signing secrets and the signed release workflow succeeds:

1. Open the successful **MTrack Signed Android Release** workflow run.
2. Download the `mtrack-release-apk` artifact.
3. Extract the ZIP and install the contained release APK.
4. Keep the APK and signing key private; do not share the upload keystore or passwords.

The release workflow intentionally fails if the publisher signing key is missing or invalid. A debug APK remains available for development testing and is not interchangeable with the signed release build.

## First launch

1. Open MTrack.
2. Grant precise location access when starting a journey. Location permission is used to record the route during an active session.
3. Allow notifications so Android can display the ongoing tracking notification and its controls.
4. Enable Text-to-Speech in Settings if spoken updates are wanted. Choose the voice language, frequency, and spoken fields.
5. Select the transport mode and start a journey while stationary.
6. Keep the ongoing notification visible. Use its controls or the app to pause, resume, and stop.

## Background tracking

- MTrack uses an Android foreground location service during an active journey.
- Battery Saver or device-specific battery restrictions can affect background location updates. MTrack shows a Battery Saver warning and links to Android's app settings.
- Do not force-stop MTrack during a journey. If Android or the device restarts the service, reopen MTrack and follow the interrupted-session recovery prompt.
- Journey recording is local-first and does not require map connectivity. The live map may not show tiles without internet access.

## Important limitations

- A debug APK is not a Play Store release and may be replaced by later test builds.
- The app has not been declared ready for public release until the release checklist is complete.
- Physical-device testing is still required for GPS accuracy, screen-off tracking, notifications, audio ducking, auto-pause/resume, recovery, widgets, battery behavior, and the target device's Android/OEM version.
