# Horizon TV

Horizon TV es el proyecto del launcher Isla. Isla es un inicio en español con accesos a aplicaciones de TV, favoritos editables con el mando, temas, fondo local y un temporizador dentro de la isla. Puedes abrir Isla desde **Tus apps** o mediante la redirección opcional del botón Inicio.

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

Para esta TCL, `.\gradlew.bat :app:assemblePersonal` genera la versión optimizada en `app\build\outputs\apk\personal\app-personal.apk`. Usa la misma clave local de desarrollo para que `adb install -r` conserve las preferencias al alternar entre las dos versiones.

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
- Pulsa **OK** en la isla para ver los controles multimedia y el temporizador. **Ocultar isla** la repliega. Si el tiempo se acaba fuera de Isla, el aviso aparece cuando vuelves.
- En **Apariencia → Temas de color**, elige uno de los 12 temas predefinidos o **Automático**. El tema automático toma una muestra del fondo y adapta los controles y el contorno de foco. La marca ✓ señala el tema guardado.
- En **Acento opcional**, pulsa **OK** y usa **← / →** para probar tonos en pasos de 5°. **OK** guarda el color y **Atrás** cancela la prueba. Elegir la misma paleta de nuevo restaura su acento original.
- En **Inicio e isla** puedes elegir el tamaño de las tarjetas y una imagen privada mediante el selector de archivos de la TV, si está disponible. Al quitar la imagen, vuelve el fondo con curvas de nivel.
- **Apariencia → Usar isla transparente** quita el relleno de la isla y de sus botones, conservando el borde de foco, el texto y la portada. **Usar isla opaca** recupera el estilo original. La elección se guarda al cerrar Isla.
- **Atrás** vuelve a la pantalla principal de Isla desde sus ajustes.
- **Botón Inicio → Activar redirección** abre Accesibilidad. En **Servicios**, habilita **Isla · Botón Inicio**. Si el servicio ya está habilitado, la redirección se reanuda desde Isla.
- **Botón Inicio → Volver a Google TV** pausa la redirección y abre el inicio de Google TV. Puedes quitar el acceso del servicio desde **Botón Inicio → Accesibilidad** y restaurar el rol de Inicio desde **Botón Inicio → App predeterminada**.

![Selector de paletas y acento en la TCL](docs/apariencia.png)

En **Apariencia → Biblioteca de fondos**, busca por tema, personaje o juego. Se admiten fondos horizontales de exactamente **3840 × 2160** (hasta 32 MiB para imágenes y 160 MiB para videos). Wallhaven aporta imágenes de anime, juegos, paisajes y otras categorías. También se consultan Wikimedia Commons, GifCities y Sonic Wiki Zone. **Solo animados** limita la búsqueda a GIF y videos. MotionBGS y DesktopHut proporcionan videos. Al previsualizar uno, Isla lo descarga y comprueba las dimensiones de la pista antes de reproducirlo. Al aplicarlo se guarda en la TV y se reproduce en bucle y sin sonido mientras Isla está abierta. Isla comprueba las dimensiones declaradas al buscar y las dimensiones del archivo al abrir la vista previa. **Aplicar fondo** guarda el original en la TV. **Quitar fondo** recupera las curvas. La importación local también exige 3840 × 2160. Los fondos guardados en versiones anteriores siguen disponibles.

El diseño toma como referencia el [selector de temas de Hyprdots](https://github.com/prasanthrangan/hyprdots/wiki). La capa visual de Isla usa un relieve propio que la TV tiñe al cambiar de color. En una prueba del editor con Spotify reproduciendo, Android registró 133 cuadros, 11 tardíos y una mediana de 17 ms por cuadro con la versión personal. La prueba incluyó mover el foco, aplicar paletas y previsualizar un acento.

## Spotify y audio local

En **Apariencia → Acceso multimedia**, habilita **Isla · Multimedia**. Android muestra este permiso como acceso a notificaciones. Isla lo usa para consultar las sesiones multimedia y configura el servicio para excluir las notificaciones. Puedes revocarlo desde la misma pantalla.

Con Spotify reproduciendo en la TV, abre Isla. En modo compacto muestra título, artista y portada cuando la sesión los publica. Al expandirla, aparecen los controles admitidos por la sesión. Si Android indica que hay audio multimedia activo y falta una sesión de reproducción accesible, la isla muestra **Audio en reproducción**, incluso sin el permiso multimedia. La detección funciona dentro de Isla y se limita al audio multimedia que Android reporta. Las entradas HDMI, el reconocimiento de canciones por sonido y la superposición sobre otras apps quedan fuera de esta prueba.

En la TCL se verificó la portada, el título, el artista, el cambio de canción y la pausa y reanudación de Spotify con teclas del mando enviadas por ADB. Una señal local de prueba sin sesión activó el aviso de audio. Al terminar la prueba se retiró la app de prueba y se reanudó Spotify.

## Redirección de Inicio en TCL

Se tomó como referencia el modo `stock_home_redirect` de [CleanYourTV](https://github.com/Gathin23/cleanyourtv/tree/4f3576552871be4485e3e093220687adbc576028) y su [perfil G10](https://github.com/Gathin23/cleanyourtv/blob/4f3576552871be4485e3e093220687adbc576028/examples/tcl-g10-google-tv/tv.json). Google TV sigue siendo el Inicio predeterminado. Cuando el servicio recibe el evento de apertura de la pantalla principal de Google TV, abre Isla. En la TCL probada, Google TV se ve brevemente durante la transición. El servicio se limita a eventos de ventana de Google TV, sin lectura del contenido ni captura de teclas.

En esta unidad, el registro del sistema confirmó que TCL bloqueó el enlace del servicio después de actualizar la APK. Se permitió y guardó `AUTO_START` para Isla únicamente y se verificó que el servicio quedó conectado. Para revocar ese ajuste específico desde la PC:

```powershell
adb -s ID_DEL_DISPOSITIVO shell cmd appops set --user 0 mx.isla.tv AUTO_START ignore
adb -s ID_DEL_DISPOSITIVO shell cmd appops write-settings
```

Se comprobó con la tecla Inicio enviada por ADB desde Ajustes que la redirección abre la pantalla principal de Isla. Después, **Volver a Google TV** pausó la redirección y la misma tecla volvió a dejar Google TV en pantalla. Quedan por comprobar un reinicio completo con esta versión y los botones físicos del mando.

El perfil G10 de referencia coincide con 16 paquetes instalados en esta unidad. El propietario autorizó desactivar únicamente las dos apps de exhibición.

## Demos de exhibición desactivadas

En el usuario principal de esta TCL quedaron desactivadas **T-Exhibition** (`com.tcl.exhibit`) y **Modo de Mostrar** (`com.tcl.esticker`). Ambas estaban en el estado de fábrica antes del cambio. Se comparó la lista de paquetes desactivados antes y después y solo se añadieron estas dos apps.

Para revertir el cambio, conecta ADB y ejecuta desde esta carpeta:

```powershell
adb devices -l
.\tools\Restaurar-DemosTcl.ps1 -Dispositivo ID_DEL_DISPOSITIVO
```

El script valida la versión de la TCL y devuelve ambas apps a su estado de fábrica. Con `-Verificar` solo consulta su estado. La restauración se probó en esta TV antes de volver a desactivar ambas demos.

Después del cambio se comprobó que Isla abre, que se puede volver a Google TV y que responden Inicio, Entradas, Ajustes y los accesos de Netflix y Prime Video con teclas enviadas por ADB. El propietario probó el botón físico de YouTube y el registro de la TV confirmó que la app se abrió.

## Compatibilidad y alcance de la prueba

- TCL identificada por Android como **Smart TV Pro**. Código comercial pendiente.
- Android TV 14, compilación `G10-user 14 UTT2.250416.001 AU02 release-keys`. Software TCL `V8-0008T01-LF1V648.002249` según el plan y las fotos.
- ADB 37.0.3 vinculado por Wi-Fi. Aproximadamente 17 GB libres en la partición de datos antes de instalar.
- En la prueba del 5 de diciembre de 2026, la APK se instaló y abrió en la TCL. Con las teclas del mando enviadas por ADB, se abrió Configuración desde el catálogo, se recuperó el foco de su tarjeta al volver y se conservó el orden de los favoritos después de cerrar y abrir Isla.
- El temporizador siguió contando al visitar Configuración y mostró «Tiempo cumplido» al reabrir Isla después del vencimiento.
- El selector de imágenes se abrió desde Apariencia. Queda pendiente probar la selección y persistencia de una imagen concreta.
- La TCL muestra Isla en el selector de apps de Inicio y registra la selección. En la prueba con la tecla Inicio enviada por ADB, Google TV abrió desde Configuración aun con Isla seleccionada.
- La consulta de Inicio devolvió a Google TV con prioridad 2 e Isla con prioridad 0. Android limita a 0 la prioridad de las apps sin privilegios. [Documentación de filtros de Android](https://developer.android.com/guide/topics/manifest/intent-filter-element#priority).
- Tras reiniciar y volver a conectar la depuración inalámbrica, Isla seguía seleccionada en Android y la tecla Inicio seguía abriendo Google TV.
- Se restauró **Google TV** desde el selector de apps de Inicio. La consulta de Inicio confirmó el cambio y la tecla Inicio volvió a abrir Google TV desde Configuración.
- Quedan para etapas posteriores la isla flotante, la exportación e importación y la APK personal de distribución.

Referencias oficiales: [ADB y depuración inalámbrica](https://developer.android.com/tools/adb), [compatibilidad del plugin de Android](https://developer.android.com/build/releases/agp-8-13-0-release-notes) y [Compose en TV](https://developer.android.com/training/tv/playback/compose).
