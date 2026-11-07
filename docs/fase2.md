# Fase 2 – Conexión con AnkiDroid

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- `AnkiDroidSource` lee AnkiDroid en local: `prop:rated` para el estudio y `decks` para los pendientes (solo mazos de primer nivel, sin contar doble).
- `AnkiSync` une la lectura con el motor: registra hoy, detecta el cierre del día y vuelve a consultar los últimos 2 días cerrados (o todos los que faltaron si el teléfono no sincronizó) antes de recalcular. Así se activan las correcciones de la Fase 0.
- Respaldo automático: si AnkiDroid rechaza `prop:rated` (en el onboarding o después), cambia al método de conteos.
- Con error (sin AnkiDroid, API apagada, sin permiso) **no registra ni recalcula**: así no se gastan congeladores por días sin datos. El estado se guarda para el "Error" del widget.
- WorkManager cada 15 min, cierre del día tras la hora de corte, y receptores de arranque, hora, zona y actualización.
- Onboarding de **4 pasos** y pantalla de depuración (solo debug) con la checklist del teléfono.
- **92 pruebas puras en verde** (51 de la Fase 1 + 41 nuevas), corridas fuera de Android Studio con Kotlin 2.0.21 y JUnit 4.13.2. **La parte Android no se compiló aquí** (Google Maven bloqueado): falta correr `./gradlew test assembleDebug` en tu máquina.

## Archivos

```
app/src/main/java/dev/ankiracha/
  AnkiRachaApp.kt                      Application + extensiones container / isDebugBuild
  AppContainer.kt                      (actualizado) ajustes, fuente y sincronización
  MainActivity.kt                      onboarding → inicio → depuración
  data/
    anki/AnkiContract.kt               constantes copiadas del contrato (commit dfde92ab)
    anki/AnkiSource.kt                 interfaz, AnkiStatus, DetectionMethod, excepciones
    anki/Decks.kt                      parseo de conteos, suma sin doble conteo, búsquedas (puro)
    anki/AnkiDroidSource.kt            ContentProvider real
    AnkiSync.kt                        sincronización (puro)
    DayLedger.kt                       interfaz sobre StreakRepository + Recompute
    Settings.kt / SettingsStore.kt     ajustes y estado en DataStore
    StreakRepository.kt                (actualizado) implementa DayLedger, agrega day()
  work/  RolloverTiming.kt  WorkScheduler.kt  Workers.kt  BootReceiver.kt
  ui/
    StatusText.kt  AnkiIntents.kt  components/Components.kt
    onboarding/OnboardingScreen.kt  home/HomeScreen.kt
    debug/DebugProbe.kt  debug/DebugScreen.kt
    theme/                             paleta del diseño, tema oscuro fijo
app/src/test/java/dev/ankiracha/
  data/Fakes.kt  data/AnkiSyncTest.kt  data/anki/DecksTest.kt
  work/RolloverTimingTest.kt  ui/debug/DebugProbeTest.kt
```

`CountsSampler` de la sección 11 queda como `AnkiSync`: con la Fase 0 la señal principal ya no son los conteos.

## Cómo sincroniza

1. `status()` sin consultar el proveedor: instalado (`getPackageInfo`), API activa (`resolveContentProvider`: con la API apagada el componente está deshabilitado y da `null`) y permiso.
2. `decks` → pendientes de los mazos incluidos.
3. `prop:rated=0` → estudiado hoy y tarjetas hechas. Completo = estudiado y 0 pendientes.
4. Si el día de Anki cambió desde la última sincronización correcta, consulta `-1 … -k`, con k = días desde la última sincronización (mínimo 2, máximo 30). Solo registra los días con estudio: la fusión nunca quita estudio.
5. `record` + `recompute` (motor de la Fase 1) y guarda método, día y estado.

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| Paso 4 (importar) sin importador | En **debug** aparece "Omitir por ahora"; en release el paso es obligatorio | Probar permiso, API y racha sin esperar la Fase 5 |
| Historial sin importación | El onboarding recorre `prop:rated=-1, -2…` hasta el primer día sin estudio | Da la racha actual (la de AnkiHeat). La más larga llega con el importador |
| Congeladores al terminar el onboarding | `freezerAwardsStart` = hoy | "Arranca con 0", igual que la importación |
| Sincronización con error | No registra ni recalcula | Cerrar días sin datos gastaría congeladores; al volver se revisan todos los días faltantes |
| Varios días sin sincronizar | Se revisan todos (hasta 30) | Los congelados de más de 2 días quedan fijos; hay que leerlos antes de cerrarlos |
| `onboarded` | Se marca al final y solo si la sincronización salió bien | Si falla, se puede reintentar |
| Mazo incluido borrado | Deja de contar (`did:0`) | No hay forma de saber qué lo reemplaza |
| Abrir ajustes de AnkiDroid | Intenta `APPLICATION_PREFERENCES`; si no existe, abre AnkiDroid | No confirmé que AnkiDroid exporte su pantalla de ajustes |
| Receptor del sistema | `exported="true"` y `onReceive` ignora otras acciones | Recibe broadcasts del sistema; otra app solo podría forzar una sincronización |
| BuildConfig | `FLAG_DEBUGGABLE` en vez de `BuildConfig.DEBUG` | AGP 9 no genera BuildConfig por defecto |

## Cambios de Gradle

Versiones revisadas el 6 nov 2026 en el canal estable de AndroidX: WorkManager 2.12.0, DataStore 1.3.0 y Lifecycle 2.11.0.

`gradle/libs.versions.toml`:

```toml
[versions]
lifecycleRuntimeKtx = "2.11.0"   # antes 2.6.1
work = "2.12.0"
datastore = "1.3.0"

[libraries]
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycleRuntimeKtx" }
androidx-work-runtime-ktx = { module = "androidx.work:work-runtime-ktx", version.ref = "work" }
androidx-datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
```

`app/build.gradle.kts`, en `dependencies`:

```kotlin
implementation(libs.androidx.work.runtime.ktx)
implementation(libs.androidx.datastore.preferences)
implementation(libs.androidx.lifecycle.runtime.compose)
```

Manifiesto: `READ_WRITE_DATABASE`, `RECEIVE_BOOT_COMPLETED`, `<queries>` con `com.ichi2.anki`, `android:name=".AnkiRachaApp"` y el `BootReceiver`.

## Cómo verificar en tu máquina

```bash
cd ~/Documentos/workspace/Anki-Racha
./gradlew test            # 92 puras + 8 de Room + 1 de la plantilla = 101
./gradlew assembleDebug
./gradlew installDebug
```

Si algo no compila, es en los archivos Android (pantallas, `AnkiDroidSource`, `SettingsStore`, workers): pégame el error.

## Checklist del teléfono (pantalla Depuración)

Inicio → **Depuración** → **Correr pruebas**. "Copiar resultado" lo deja listo para pegarlo aquí.

- [ ] Versión de AnkiDroid: ______
- [ ] `prop:rated=0` > 0 después de repasar una tarjeta
- [ ] `prop:rated=-1` coincide con lo estudiado ayer
- [ ] Racha hacia atrás = 3 (o la de AnkiHeat hoy), con AnkiDroid recién sincronizado
- [ ] Pendientes de primer nivel = 106 (o lo que diga AnkiHeat hoy)
- [ ] Apagar la API en AnkiDroid → "Sin crash" y el inicio muestra "Activa la API de AnkiDroid"
- [ ] Latencia de la primera consulta con AnkiDroid cerrado: ______ ms (y abierto: ______ ms)
- [ ] "Sincronizar y revisar −1 y −2" da la misma racha que el inicio

## Pruebas nuevas (41)

- **Sincronización (25):** hoy con tarjetas y pendientes, flama apagada sin romper, completo; primera sincronización revisa −1 y −2, mismo día no revisa, cambio de día tras el corte, 2:00 sigue en el día anterior, varios días sin sincronizar; **día congelado corregido al sincronizar tarde**, **racha rota reconstruida**, idempotencia; error sin registrar, días con API apagada recuperados sin gastar congeladores, falla a mitad de lectura; consulta de prueba (API o conteos), conteos detectan estudio y completo, cero desde el inicio no cuenta, cambio a conteos si AnkiDroid rechaza después; mazos incluidos con submazos y sin doble conteo, "Todos" solo primer nivel; historial hacia atrás hasta el primer hueco, onboarding con racha 7 y 0 congeladores, onboarding con error no se marca; cuántos días revisar.
- **Mazos (8):** conteos JSON, suma de primer nivel, padre e hijo sin doble conteo, solo submazos, nombre parecido no es submazo, submazos para `did:`, armado de la búsqueda.
- **Cierre del día (5):** de noche, antes del corte, justo en el corte, corte a medianoche, cambio de horario en Nueva York.
- **Depuración (3):** checklist con 106 y racha 3, API apagada sin crash, búsqueda rechazada.

## Estado

Fase 2 escrita; lógica pura verificada (92 en verde). Pendiente: compilar en Android Studio y correr la checklist en el teléfono.

## Para la Fase 3

- `WidgetRenderer` observa `container.sync.latest` y se llama donde dicen "Fase 3" en `Workers.kt`.
- Estado "Error": `StatusText.problem(status)` ya tiene título, detalle y acción; el toque del widget abre la solución.
- Pendientes, tarjetas de hoy y congeladores salen de `SyncResult` y `StreakState`.
