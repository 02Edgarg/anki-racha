# Anki Racha

Widget de racha diaria para **AnkiDroid**, estilo Duolingo, con congeladores. Lee tus mazos
directo en el teléfono con la API de AnkiDroid: **no usa internet, AnkiWeb ni cuentas**, y
nunca modifica tus tarjetas. App personal, se instala por APK.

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
| Para compilar | Android Studio estable (AGP 9.5.1), JDK 17 o más nuevo, SDK con la API 37 |

La preparación completa de Fedora (Android Studio, SDK, `adb`, KVM) está en la
*Guía de preparación en Fedora*. Resumen:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME="$HOME/Apps/android-studio/jbr"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

## Compilar e instalar

Hay dos versiones, con paquete distinto, y pueden estar instaladas a la vez:

| | Normal (release) | Debug |
|---|---|---|
| Nombre en el lanzador | **Anki Racha** | Racha debug (ícono con fondo gris) |
| Paquete | `dev.ankiracha` | `dev.ankiracha.debug` |
| Firma | Tu llave `anki-racha.jks` | Llave debug de Android Studio |
| Depuración en Ajustes, "Omitir" en el onboarding | No | Sí |

### Versión normal (la de uso diario)

```bash
cd ~/Documentos/workspace/Anki-Racha
bash tools/crear_llave.sh        # solo la primera vez: crea anki-racha.jks y keystore.properties
./gradlew assembleRelease        # APK en app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

**Respalda `anki-racha.jks` y `keystore.properties`** fuera del proyecto (no van al repo). Cada
actualización debe firmarse con la misma llave; sin ella hay que desinstalar, y al desinstalar
se borran la racha y los congeladores (se recuperan reimportando el respaldo, salvo los
congeladores ganados).

Para actualizar: sube `versionCode` (y `versionName`) en `app/build.gradle.kts`, compila y
`adb install -r` otra vez. Los datos se conservan.

### Versión debug (para desarrollar)

```bash
./gradlew test             # pruebas de la JVM (lógica pura, Room y Robolectric)
./gradlew installDebug     # o Run en Android Studio
```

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

## Criterios de aceptación (sección 13)

Estado al 7 nov 2026: **las fases 0–6 están terminadas; la 7 (finalización: ícono y APK normal) está lista para probar**. ✅ = comprobado en el teléfono; ☐ = falta comprobarlo.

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

## Licencia y arte

Uso personal. El ícono, los dibujos de la flama, los cubitos de hielo y las animaciones son
vectores propios (ver `tools/`); no usan arte de Duolingo, de Anki ni de terceros.

El ícono es adaptativo (cada lanzador le pone su forma) y trae versión de un color para los
íconos temáticos de Android 13+ y One UI. Vista previa en `docs/icono/`.
