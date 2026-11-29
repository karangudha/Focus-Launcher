# Focus Launcher for Android

## Requirements

- Android Studio with the Android SDK and an emulator or Android 10+ device (API 29+).
- JDK 17, selected as the Gradle JDK in Android Studio.

## Open and run

1. In Android Studio, choose **File → Open** and select this `app-android` folder (the folder containing `settings.gradle.kts` and `app/`).
2. Wait for Gradle sync to finish.
3. Select the `app` run configuration and an emulator or connected device, then click **Run**.
4. On first launch, follow the Setup screen. The limiter requires **Display over other apps** and the **Focus Launcher accessibility service**. Setting Focus Launcher as the default Home app and allowing background operation are recommended for the full launcher experience.

You can continue setup without granting every item. Home displays **Limiter is off** while overlay or accessibility access is missing. Return to Setup to grant the missing access.

## Build and unit tests

From Android Studio's Terminal, with the working directory set to this folder:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Device hardening checklist

Use a test device or emulator and a restricted app. Verify each item manually:

- **Process restart:** Start a session or cooldown, force-stop Focus Launcher from Android Settings, reopen it, and confirm the saved session or cooldown end time is honored.
- **Reboot:** Start a cooldown, reboot the device, unlock it, then open the restricted app. Confirm the remaining cooldown is based on its saved end time.
- **Clock change:** Change the device date across local midnight and reopen the restricted app. Confirm daily usage and session counters reset for the new local date.
- **Time-zone change:** Change the device time zone and reopen the restricted app. Confirm the app uses the device's new local date for daily counters.
- **Battery behavior:** Enable background operation in Setup, leave the device idle, and later open a restricted app. Confirm the limiter is still active. Battery saver and vendor-specific background restrictions may affect service startup.
- **Accessibility revoked:** Turn off the Focus Launcher accessibility service in Android Settings and return to Home. Confirm the limiter-off banner appears and the app remains usable.
- **Overlay revoked:** Revoke Display over other apps access and return to Home. Confirm the limiter-off banner appears and the app remains usable.
- **Permissions restored:** Re-enable both overlay access and accessibility, return to Home, and confirm the banner clears and the limiter resumes.

## Privacy

Version 1 stores app and task data on the device. The app does not request the `INTERNET` permission or send analytics.
