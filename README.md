<p align="center">
  <img src="docs/icono/icono-512.png" width="128" alt="Ícono de Anki Racha">
</p>

<h1 align="center">Anki Racha</h1>

<p align="center">
  Widget de racha diaria para <b>AnkiDroid</b>, con flama animada y congeladores.<br>
  <a href="../../releases/latest"><b>⬇ Descargar la última versión (APK)</b></a>
</p>

---

Anki Racha te muestra en la pantalla de inicio cuántos días seguidos llevas estudiando en
AnkiDroid, al estilo de las rachas de las apps de idiomas. Lee tus mazos directo en el
teléfono con la API de AnkiDroid: **no usa internet, AnkiWeb ni cuentas**, y nunca modifica
tus tarjetas.

<!-- Captura del widget: guarda una imagen en docs/captura-widget.png y quita este comentario.
<p align="center">
  <img src="docs/captura-widget.png" width="300" alt="El widget en la pantalla de inicio">
</p>
-->

- Widget de 2×1, 2×2 y 4×2 con flama animada: apagada, encendida, completa, congelada, sin racha y error.
- Congeladores: +1 cada N días de racha y +1 por terminar todo; se gastan solos en los días sin estudio.
- Pantalla de toque: refresca la racha, celebra lo que pasó y abre AnkiDroid.
- Importador del historial desde un respaldo `.colpkg` o `.apkg`, para arrancar con tu racha real.
- Ajustes, historial de eventos, señal manual "Marcar hoy" y aviso opcional si la flama sigue apagada.

## Requisitos

| Qué | Versión |
|---|---|
| Android del teléfono | 8.0 (API 26) o más nuevo |
| AnkiDroid | Con **Ajustes → Avanzado → Habilitar API de AnkiDroid** activado |
| Para compilar (opcional) | Android Studio estable (AGP 9.5.1), JDK 17 o más nuevo, SDK con la API 37 |

## Instalar

1. Descarga `AnkiRacha-x.y.z.apk` de la [última versión](../../releases/latest).
2. Ábrelo en el teléfono. Si Android lo pide, permite **Instalar apps desconocidas** para el
   navegador o el gestor de archivos que usaste.
3. Sigue los [Primeros pasos](#primeros-pasos).

Para actualizar, instala el APK nuevo encima: la racha y los ajustes se conservan.

> Anki Racha no está en Google Play. Descarga el APK solo de la página de versiones de este
> repositorio: todas las versiones están firmadas con la misma llave, y Android rechaza una
> actualización firmada con otra.

## Primeros pasos

1. Abre **Anki Racha**. El onboarding revisa que AnkiDroid esté instalado, con la API activa,
   y pide el permiso para leer tus mazos.
2. **Importa tu historial**: en AnkiDroid, ⋮ → **Exportar** → **Colección (.colpkg)**, con
   «Incluir programación» y sin multimedia. En Anki Racha, **Elegir respaldo**. Se leen solo
   las fechas de tus repasos; el archivo temporal se borra al terminar.
3. Pon el widget: mantén presionada la pantalla de inicio → **Widgets** → **Anki Racha**.
   Tamaño 2×2 por defecto; se puede cambiar a 2×1 o 4×2.
4. Si a veces estudias en la computadora, activa la sincronización automática de AnkiDroid.

## Reglas de la racha

- **Día de Anki**: empieza a la hora de corte (4:00 por defecto). Estudiar entre 0:00 y 4:00
  cuenta para el día anterior.
- Día estudiado: la racha sube 1.
- Día sin estudio con congelador: se gasta 1 y la racha se mantiene (flama congelada al día siguiente).
- Día sin estudio sin congeladores: la racha vuelve a 0.
- Se gana 1 congelador cuando la racha llega a un múltiplo de los **días por hito** (5) y otro
  por cada día **completo** (estudiaste y no quedan nuevas, aprendizaje ni repasos en tus mazos).
- Si el tope está lleno, el congelador se pierde y se avisa.
- El historial importado arranca con 0 congeladores: se otorgan desde el día de la primera importación.

## Ajustes

Desde el engrane de la pantalla de inicio.

| Ajuste | Por defecto | Rango | Nota |
|---|---|---|---|
| Hora de corte | 4:00 | 0:00–23:00 | Debe coincidir con Anki. Si el respaldo trae otra, Ajustes la sugiere |
| Mazos incluidos | Todos | Lista con casillas | Elegir un mazo incluye sus submazos; los mazos nuevos entran solos |
| Tope de congeladores | 5 | 1–20 o sin tope | |
| Días por hito | 5 | 1–30 | |
| Congelador por terminar todo | Sí | Sí / no | |
| Duración de la pantalla de toque | 1,2 s | 0–3 s | Con 0 s abre AnkiDroid directo |
| Marcar hoy a mano | No | Sí / no | Mantén presionado el widget (ver abajo) |
| Aviso si la flama sigue apagada | No | Sí / no, hora | Pide permiso de notificaciones en Android 13+ |

También: estado de la conexión con **Probar**, **Importar historial** (con la fecha de la
última importación), **Historial de eventos** y **Restablecer datos**.

Para el tope y los días por hito, toca el número y escribe el valor o usa la barra.

**Cambiar el tope, los días por hito o "terminar todo" recalcula todo el historial** como si
esas reglas hubieran estado siempre. Si con las reglas nuevas tu racha bajaría (por ejemplo,
un día congelado que ya no tendría congelador), la app te lo dice antes de aplicar.

**Restablecer datos** borra la racha, los días y los eventos, y regresa al onboarding. Tus
ajustes se conservan.

### Marcar hoy a mano

Para contar un día que AnkiDroid no ve (estudiaste en papel, en otra app…). Actívalo en
Ajustes → Señales y avisos. Después, mantén presionado el widget y elige la opción de
configuración del widget (en One UI, el engrane o **Configuración**): se abre **Marcar hoy**.
No se puede deshacer, salvo con *Restablecer datos*.

En Android 8 a 11 esa pantalla se abre también una vez al poner el widget; basta con cerrarla.

### Aviso de "flama apagada"

A la hora elegida (21:00 por defecto) la app lee AnkiDroid y, si hoy no has estudiado y tienes
racha que perder, manda una notificación. Solo avisa una vez por día y solo dentro de las 2
horas siguientes a la hora elegida (si el teléfono estuvo dormido, no avisa de madrugada). Al
estudiar, la notificación se quita sola.

## Límites conocidos

- **Estudiar solo en la computadora**: si el teléfono no sincroniza con AnkiWeb ese día,
  AnkiDroid no tiene esos repasos y la app no los ve. Abre AnkiDroid y sincroniza antes de la
  hora de corte, o vuelve a importar un respaldo para reparar. Los últimos 2 días cerrados se
  revisan otra vez en cada cierre de día, así que un día que llega tarde se corrige solo.
- **Suspender o enterrar tarjetas** baja los pendientes. Con el método de respaldo por conteos
  (solo si AnkiDroid rechaza la búsqueda `prop:rated`) eso puede contar como estudio. Con el
  método principal (`prop:rated`) no pasa.
- **Ahorro de batería**: Android puede retrasar las tareas de cada 15 minutos y el aviso. Por
  eso la racha también se lee al tocar el widget, al abrir la app y justo después de la hora de
  corte. En One UI conviene quitar a AnkiDroid y a Anki Racha de *Apps en suspensión profunda*.
- **Teléfono apagado todo un día**: ese día se resuelve en la primera lectura siguiente
  (congelador o reinicio de la racha).
- **Tarjetas borradas**: sus repasos solo los ve el importador (la API de AnkiDroid ya no los
  tiene). Si borras tarjetas a menudo, reimportar de vez en cuando mantiene la racha más larga exacta.
- **Mazos elegidos y días pasados**: cambiar los mazos no cambia los días ya registrados; un
  día solo pasa de "sin estudio" a "estudiado", nunca al revés.
- **Hora de corte**: debe ser la misma que en Anki (*Preferencias → Revisión → El día
  siguiente comienza a las*). Si no coinciden, entre las dos horas la app y Anki ven días distintos.
- **Cambio de hora o de zona**: los días se calculan con la zona actual del teléfono; un día
  puede durar 23 o 25 horas, pero nunca se duplica ni se salta. Mover la hora del teléfono
  hacia atrás no reabre días cerrados.

## Compilar desde el código

```bash
git clone https://github.com/02Edgarg/anki-racha.git
cd anki-racha
export ANDROID_HOME="$HOME/Android/Sdk"            # ajusta las rutas a tu instalación
export JAVA_HOME="$HOME/Apps/android-studio/jbr"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

Hay dos versiones, con paquete distinto, y pueden estar instaladas a la vez:

| | Normal (release) | Debug |
|---|---|---|
| Nombre en el lanzador | **Anki Racha** | Racha debug (ícono con fondo gris) |
| Paquete | `dev.ankiracha` | `dev.ankiracha.debug` |
| Firma | Tu llave `anki-racha.jks` | Llave debug de Android Studio |
| Depuración en Ajustes, "Omitir" en el onboarding | No | Sí |

### Versión normal (release)

```bash
bash tools/crear_llave.sh        # solo la primera vez: crea anki-racha.jks y keystore.properties
./gradlew assembleRelease        # APK en app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

Un APK que compiles tú queda firmado con **tu** llave, distinta a la de las versiones
publicadas: para cambiar de una a otra hay que desinstalar, y al desinstalar se borran la
racha y los congeladores (la racha se recupera reimportando el respaldo).

**Respalda `anki-racha.jks` y `keystore.properties`** fuera del proyecto; nunca van al repo.

### Publicar una versión nueva

1. Sube `appVersion` en `app/build.gradle.kts` (el `versionCode` sale solo: `1.2.3` → `10203`).
2. Compila con `./gradlew assembleRelease` y prueba el APK en el teléfono.
3. Fusiona a `main`, crea la etiqueta y súbela:

```bash
git tag v1.0.1 && git push origin v1.0.1
```

El workflow **Publicar versión** (`.github/workflows/release.yml`) revisa que la etiqueta
coincida con `appVersion`, corre las pruebas, compila el APK firmado y deja un **borrador** en
Releases con `AnkiRacha-1.0.1.apk`. Revisa las notas y publícalo.

Una sola vez, guarda la llave como secrets del repositorio (**Settings → Secrets and variables
→ Actions**): `KEYSTORE_BASE64` (salida de `base64 -w0 anki-racha.jks`), `KEYSTORE_PASSWORD`,
`KEY_ALIAS` y `KEY_PASSWORD`, con los valores de `keystore.properties`.

### Versión debug (para desarrollar)

```bash
./gradlew test             # pruebas de la JVM (lógica pura, Room y Robolectric)
./gradlew installDebug     # o Run en Android Studio
```

## Estructura

```
app/src/main/java/dev/ankiracha/
  domain/     StreakEngine, AnkiDay, StreakState, Rules            (Kotlin puro)
  data/       AnkiSync, SettingsActions, StreakRepository, Settings, anki/ (API de AnkiDroid), db/ (Room)
  importer/   BackupImporter, BackupArchive, ReviewDays, RevlogReader, ZstdUnpacker
  widget/     WidgetModel, WidgetInputs (puros), WidgetViews, WidgetUpdater, StreakWidgetProvider
  work/       Workers, WorkScheduler, BootReceiver, RolloverTiming, ReminderPolicy, Reminders
  ui/         onboarding/, home/, tap/, importer/, settings/, debug/, MarkTodayActivity, TapActivity
docs/         fase0.md … fase7.md: decisiones y pruebas de cada fase; icono/: el ícono en SVG y PNG
tools/        generadores del ícono, dibujos, animaciones Lottie y respaldos de muestra;
              crear_llave.sh (firma del release)
```

La lógica (motor, sincronización, importador, ajustes, textos del widget y de la pantalla de
toque, aviso) es Kotlin sin Android y tiene pruebas de la JVM. Android solo entra en las
pantallas, el widget, las tareas de fondo y la lectura de AnkiDroid y de SQLite.

## Depuración

En la versión debug, **Ajustes → Depuración** corre la checklist de la Fase 0 (latencia de
la API, `prop:rated`, pendientes) y la puede copiar. Logs útiles:

```bash
adb logcat -s AnkiDroidSource Importador WidgetUpdater
```

## Criterios de aceptación

Lista de comprobación del diseño original (sección 13). La versión 1.0.0 cierra las 8 fases de
desarrollo; las notas y pruebas de cada una están en `docs/`. ✅ = comprobado en el teléfono;
☐ = falta comprobarlo.

- ✅ Compila con `./gradlew assembleDebug` y se instala (Fases 1–6).
- ☐ `./gradlew test` pasa completo (las pruebas puras pasan fuera de Android Studio; Room y Robolectric solo corren en tu máquina).
- ☐ Tras el onboarding, el widget muestra racha y pendientes reales de AnkiDroid sin internet (la pantalla de toque ya mostró la racha real en la Fase 4).
- ☐ Al repasar en AnkiDroid y volver, un toque al widget cambia la flama de apagada a encendida (con "Marcar hoy" ya se vio el paso de apagada a encendida).
- ☐ Al terminar todos los mazos se gana un congelador y se ve la animación.
- ☐ Un día sin estudio con congelador muestra la flama congelada y conserva la racha.
- ☐ Un día sin estudio sin congeladores reinicia la racha a 0.
- ☐ Tocar el widget abre AnkiDroid en menos de 2 s en total.
- ✅ El importador reproduce la racha del widget nativo de AnkiDroid (racha 5 el 6 nov; antes de importar la app veía 4 porque el 2 nov solo tenía tarjetas borradas).

Los casos de congelador ganado, día congelado y racha reiniciada están cubiertos por las
pruebas del motor (`StreakEngineRulesTest`, `AnkiSyncTest`); en el teléfono se ven con el
paso del tiempo.

## Licencia

Código bajo la [licencia MIT](LICENSE). El ícono, los dibujos de la flama, los cubitos de
hielo y las animaciones son vectores propios, generados con los scripts de `tools/`; no usan
arte de Duolingo, de Anki ni de terceros. El ícono es adaptativo y trae versión de un color
para los íconos temáticos de Android 13+ y One UI (vista previa en `docs/icono/`).

Anki Racha es un proyecto independiente, **sin relación con Anki, AnkiDroid ni Duolingo**.
Anki es una marca de su autor; AnkiDroid es un proyecto de la comunidad.

### Software de terceros

| Componente | Licencia |
|---|---|
| AndroidX (Compose, Room, WorkManager, DataStore…) | Apache 2.0 |
| Kotlin y kotlinx.coroutines | Apache 2.0 |
| [Lottie para Android](https://github.com/airbnb/lottie-android) | Apache 2.0 |
| [zstd-jni](https://github.com/luben/zstd-jni) | BSD 2-Clause |
| Constantes de la API de [AnkiDroid](https://github.com/ankidroid/Anki-Android) (`AnkiContract.kt`) | LGPL |
