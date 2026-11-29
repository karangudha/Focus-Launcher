# Android development setup (macOS)

1. Install Android Studio from the official Android developer site.
2. In Android Studio, open **Settings → Languages & Frameworks → Android SDK**. Install Android SDK Platform 35 and the Android SDK Build-Tools offered for it.
3. Set Android Studio's Gradle JDK to its bundled JDK 17 or newer under **Settings → Build, Execution, Deployment → Build Tools → Gradle**.
4. This checkout does not yet include the Gradle wrapper scripts or wrapper JAR. Install Gradle 8.11.1, open Terminal in `app-android`, and run `gradle wrapper --gradle-version 8.11.1` to generate them.
5. Open `app-android` as a project. Let Gradle sync and download the project dependencies.
6. Create an Android 10 (API 29) or newer emulator in **Tools → Device Manager**, or connect an Android phone with USB debugging enabled.
7. Select the device and run the `app` configuration. The first screen is the empty Home skeleton.

The project does not request internet access in its Android manifest. Gradle needs network access on the first sync to download build dependencies.
