# Isla para Android TV

Isla es un inicio en español con accesos a aplicaciones de TV, favoritos editables con el mando, temas, fondo local y un temporizador dentro de la isla. La APK de prueba se abre como una aplicación de Google TV.

## Compilar en Windows

Abre esta carpeta en Android Studio. El proyecto usa Kotlin 2.3.0, Android Gradle Plugin 8.13.2, Gradle 8.13 y Android SDK 36. La aplicación requiere Android 9 o posterior y apunta a la API 34 de la TCL objetivo.

Configura **Gradle JDK** en **Settings → Build, Execution, Deployment → Build Tools → Gradle**. En esta PC, selecciona el JDK 21 instalado en `%LOCALAPPDATA%\Programs\Isla-JDK\jdk-21.0.13.1+2`. El JDK 25 incluido con Android Studio requiere una versión de Gradle posterior.

Para compilar también desde PowerShell, en esta carpeta:

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Isla-JDK\jdk-21.0.13.1+2"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

El archivo de prueba se genera en `app\build\outputs\apk\debug\app-debug.apk`.

## Instalar por Wi-Fi

Conecta la TCL por Wi-Fi a la misma red local que la PC. En **Depuración inalámbrica → Vincular dispositivo con código**, copia la IP y el puerto de ese cuadro. Ejecuta `adb pair IP:PUERTO_DE_VINCULACIÓN` e introduce el código cuando ADB lo pida.

Ejecuta `adb devices -l`. Si la TV sigue sin aparecer, usa `adb connect IP:PUERTO_DE_CONEXIÓN` con el puerto de la pantalla principal de **Depuración inalámbrica**. Los dos puertos pueden ser distintos y cambiar cuando se vuelve a activar la depuración.

```powershell
adb -s ID_DEL_DISPOSITIVO install -r .\app\build\outputs\apk\debug\app-debug.apk
adb -s ID_DEL_DISPOSITIVO shell am start -n mx.isla.tv/.MainActivity
```

Usa como `ID_DEL_DISPOSITIVO` el valor mostrado por `adb devices -l`. También puedes abrir **Isla** desde las aplicaciones de Google TV.

## Usar el mando

- **Editar favoritos** permite seleccionar una app, añadirla, quitarla o moverla. Los cambios se guardan al momento.
- **Temporizador** abre la isla y muestra las duraciones. **Ocultar isla** la repliega. Si el tiempo se acaba fuera de Isla, el aviso aparece cuando vuelves.
- **Apariencia** permite elegir tema, tamaño de tarjeta y una imagen privada mediante el selector de archivos de la TV, si está disponible.
- **Atrás** vuelve a la pantalla principal de Isla desde sus ajustes. El botón **Inicio** abre el Inicio predeterminado de Google TV.

## Compatibilidad y alcance de la prueba

- TCL identificada por Android como **Smart TV Pro**. Código comercial pendiente.
- Android TV 14, compilación `G10-user 14 UTT2.250416.001 AU02 release-keys`. Software TCL `V8-0008T01-LF1V648.002249` según el plan y las fotos.
- ADB 37.0.3 vinculado por Wi-Fi. Aproximadamente 17 GB libres en la partición de datos antes de instalar.
- En la prueba del 5 de diciembre de 2026, la APK se instaló y abrió en la TCL. Con las teclas del mando enviadas por ADB, se abrió Configuración desde el catálogo, se recuperó el foco de su tarjeta al volver y se conservó el orden de los favoritos después de cerrar y abrir Isla.
- El temporizador siguió contando al visitar Configuración y mostró «Tiempo cumplido» al reabrir Isla después del vencimiento.
- El selector de imágenes se abrió desde Apariencia. Queda pendiente probar la selección y persistencia de una imagen concreta.
- El botón Inicio abrió Google TV. El firmware ofrece una pantalla de selección de Inicio y la APK de esta etapa se registra como aplicación de TV.
- Quedan para etapas posteriores la prueba de Inicio alternativo, las sesiones multimedia, la isla flotante, la exportación e importación y la APK personal de distribución.

Referencias oficiales: [ADB y depuración inalámbrica](https://developer.android.com/tools/adb), [compatibilidad del plugin de Android](https://developer.android.com/build/releases/agp-8-13-0-release-notes) y [Compose en TV](https://developer.android.com/training/tv/playback/compose).
