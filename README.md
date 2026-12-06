# Horizon TV

Horizon TV is the project behind Isla, a Spanish-language launcher for Android TV. Use the remote to open TV apps, organize favorites, browse 4K wallpapers, and control media from the dynamic island. Google TV Home redirection is optional.

![Isla appearance settings on a TCL TV](docs/apariencia.png)

## Build on Windows

Open the repository in Android Studio. The project uses Kotlin 2.3.0, Android Gradle Plugin 8.13.2, Gradle 8.13, and Android SDK 36. It requires Android 9 or later and targets API 34.

Select JDK 21 as the Gradle JDK in Android Studio, or set `JAVA_HOME` to your JDK 21 installation and `ANDROID_HOME` to your Android SDK before running the Gradle wrapper.

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. To build the optimized personal variant, run `.\gradlew.bat :app:assemblePersonal`. Its APK is generated at `app/build/outputs/apk/personal/app-personal.apk`. Both variants use the local development signing key so you can switch between them with `adb install -r` when they were built with the same key.

## Install over Wi-Fi

Connect the TV and your computer to the same local network. Open **Wireless debugging → Pair device with pairing code** on the TV. Run `adb pair IP:PAIRING_PORT` and enter the displayed code when prompted.

Run `adb devices -l` to find the device ID. If the TV is missing, run `adb connect IP:CONNECTION_PORT` with the address shown on the main **Wireless debugging** screen. Android may assign separate ports for pairing and connecting.

```powershell
adb -s DEVICE_ID install -r .\app\build\outputs\apk\debug\app-debug.apk
adb -s DEVICE_ID shell am start -n mx.isla.tv/.MainActivity
```

You can also launch **Isla** from the Google TV apps screen. [Android ADB documentation](https://developer.android.com/tools/adb)

## Use the remote

- **Editar favoritos** adds, removes, and reorders favorites. Changes are saved immediately.
- **OK** expands the island to reveal available media controls and the timer. **Ocultar isla** hides it. An expired timer is shown the next time you open Isla.
- **Apariencia → Temas de color** offers 12 presets and **Automático**. Automatic mode samples the wallpaper and adapts the controls and focus outline. The wallpaper keeps its original colors.
- **Acento opcional** lets you fine-tune a preset. Use the left and right arrows to preview, **OK** to save, and **Back** to cancel. Selecting the same preset again restores its original accent.
- **Inicio e isla** controls app tile size, contour animation, and island transparency. App icons and names stay visible, with a thin outline around the focused app.
- **Back** returns to the Isla home screen from its settings.

The theme selector was inspired by Hyprdots. [Hyprdots wiki](https://github.com/prasanthrangan/hyprdots/wiki)

## 4K wallpaper library

Open **Apariencia → Biblioteca de fondos** and search by title, game, character, or subject. The library shows thumbnails for landscape files at exactly **3840 × 2160**. Activate **Solo animados** to see GIFs and videos. MotionBGS and DesktopHut provide video results. Image and GIF results come from Wallhaven, Wikimedia Commons, GifCities, and Sonic Wiki Zone.

Press **OK** on a thumbnail to preview it. Isla checks the downloaded resolution before enabling **Aplicar fondo**. The limits are 32 MiB for images and 160 MiB for videos. Applied files are stored on the TV and remain available offline. Videos loop silently while Isla is open. **Quitar fondo** restores the contours. The local image picker also requires 3840 × 2160.

## Spotify and local audio

Open **Apariencia → Acceso multimedia** and enable **Isla · Multimedia**. Android presents this as notification access. Isla uses the permission to query media sessions and configures the service to exclude notification content. You can revoke it on the same settings screen.

The compact island displays the song title, artist, and artwork when the media session provides them. Expand it for controls supported by the current app. If Android reports active media audio without an accessible session, Isla displays **Audio en reproducción**. Detection runs while Isla is open.

## TCL Home button redirection

On the tested TCL G10 Google TV, Android recorded Isla as the selected Home app but the Home key still opened Google TV. The optional redirection service watches Google TV Home window events and immediately opens Isla. Google TV can appear briefly during the transition.

Use **Botón Inicio → Activar redirección** and enable **Isla · Botón Inicio** under Accessibility services. **Volver a Google TV** pauses redirection. **App predeterminada** opens the Android Home app selector. The implementation was informed by the G10 profile in CleanYourTV. [CleanYourTV reference](https://github.com/Gathin23/cleanyourtv/tree/4f3576552871be4485e3e093220687adbc576028)

On the tested firmware, the accessibility service needed TCL's `AUTO_START` permission after an APK update. To revoke that setting for Isla, run the following commands with the relevant device ID.

```powershell
adb -s DEVICE_ID shell cmd appops set --user 0 mx.isla.tv AUTO_START ignore
adb -s DEVICE_ID shell cmd appops write-settings
```

## Restore TCL showroom demos

Two showroom apps were disabled on the test TV during authorized device testing. The restore script checks the TCL model and build before restoring the default state of T-Exhibition and the display-mode demo. Use `-Verify` to inspect their state.

```powershell
.\tools\Restaurar-DemosTcl.ps1 -DeviceId DEVICE_ID
```

## Tested hardware

Testing was performed on a TCL Smart TV Pro with Android TV 14, build `G10-user 14 UTT2.250416.001 AU02 release-keys`. Tests covered app launching and focus, saved favorites and themes, the timer, Spotify playback and local audio detection, 4K wallpaper search and playback, and switching between Isla and Google TV. Home redirection was verified with ADB input. A full reboot with the redirection service enabled and the physical Home button remain to be tested.
