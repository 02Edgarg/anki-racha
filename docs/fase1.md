# Fase 1 – Motor de racha, Room y pruebas

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- `StreakEngine` en Kotlin puro: recalcula la racha **desde el historial completo** en cada llamada, como pidió la Fase 0. Es determinista e idempotente, y las correcciones de días cerrados salen solas.
- Room con dos tablas (`day_records`, `streak_events`), un DAO y `StreakRepository`, que une la base con el motor.
- **51 pruebas del motor en verde** (JUnit 4). Se compilaron y corrieron fuera de Android Studio con Kotlin 2.0.21 y JUnit 4.13.2.
- **8 pruebas de Room con Robolectric** escritas, **pendientes de correr** en tu máquina: el entorno donde se hizo la fase no tenía acceso a Maven ni Google Maven para bajar Room, Robolectric y AGP.

## Archivos

```
app/src/main/java/dev/ankiracha/
  domain/   AnkiDay.kt  Rules.kt  StreakState.kt  StreakEngine.kt     (Kotlin puro)
  data/     StreakRepository.kt
  data/db/  Entities.kt  Converters.kt  StreakDao.kt  AppDatabase.kt
  AppContainer.kt
app/src/test/java/dev/ankiracha/
  domain/   TestFixtures.kt  StreakEngineRulesTest.kt  StreakEngineCorrectionTest.kt
            AnkiDayTimeTest.kt  DayFactTest.kt
  data/     StreakRepositoryTest.kt                                    (Robolectric)
```

## Cómo funciona el motor

Firma: `StreakEngine.compute(días, reglas, ahora, zona, últimoDíaCerrado) → StreakResult`.

1. **Hoy efectivo:** día de Anki de `ahora` con la hora de corte. Si cae en o antes del último día cerrado (hora movida hacia atrás), se usa el día siguiente al último cerrado.
2. **Recorrido:** desde el primer día estudiado hasta ayer, un día a la vez (`LocalDate`, así que el horario de verano no duplica ni salta días).
   - Estudiado → racha +1; hito si la racha es múltiplo de los días por hito; +1 más si fue completo.
   - Sin estudio, racha > 0 y congeladores → congelado (−1 congelador).
   - Sin estudio en otro caso → racha a 0 (evento `RACHA_ROTA` si había racha).
3. **Hoy:** si ya se estudió, cuenta y otorga lo que toque (la pantalla de toque puede celebrarlo de inmediato). Si no, no se gasta ni se rompe nada hasta que el día cierre.
4. **Salida:** estado (racha, congeladores, racha más larga, flama), una resolución por día cerrado y la lista completa de eventos con clave estable.

### Correcciones (Fase 0, decisión 3)

Cada día guarda cómo se resolvió (`outcome`). En el siguiente recálculo:

- Si un día congelado o sin estudio ahora aparece estudiado, el recorrido lo trata como estudiado: el congelador **no se gasta** (se "devuelve"), la racha se reconstruye y se registra un evento `CORRECCION` con motivo `CORRECCION_SYNC`.
- Si devolver el congelador llena el tope, el siguiente congelador ganado se pierde (evento `CONGELADOR_PERDIDO`). Nunca se rebasa el tope.
- **Ventana:** los días congelados de hace más de 2 días quedan fijos ("los congelados se respetan"). Los días sin estudio sí se reparan siempre con una importación, porque la regla de fusión dice que un día es estudiado si cualquier fuente lo dice.

### Idempotencia

- Mismos datos → mismo estado, mismas resoluciones y mismas claves de eventos.
- `streak_events.eventKey` es único y los eventos se insertan con "insertar o ignorar". El DAO devuelve solo los eventos nuevos: esos son los que la pantalla de toque anima en la Fase 4.

## Decisiones tomadas en esta fase

Son detalles que la especificación no fijaba. Todas tienen prueba; dime si quieres cambiar alguna.

| Tema | Decisión | Motivo |
|---|---|---|
| Día sin estudio con racha en 0 | **No** gasta congelador | No hay racha que salvar; gastarlo sería perderlo |
| Congeladores al importar (decisión abierta) | `Rules.freezerAwardsStart` = fecha de la primera importación; antes de esa fecha no se otorgan | Cumple "arranca con 0" sin romper el recálculo completo. Con `null` se vuelve retroactivo |
| Cambiar tope o días por hito | Se aplica a todo el historial en el siguiente recálculo | Consecuencia de recalcular desde cero; es determinista |
| Historial de eventos | Solo se agregan, nunca se borran. Si un día se corrige, queda el evento original y el de corrección | El historial muestra lo que pasó y cuándo se arregló |
| Último día cerrado | Se deriva de Room (`MAX(date)` con resolución); no hace falta guardarlo aparte | Una sola fuente de verdad |
| Reloj | `StreakRepository` recibe `() -> Clock` y lo pide en cada uso | Respeta cambios de zona horaria sin reiniciar la app |
| Estado "Error" de la flama | No está en el motor; lo decide la capa de datos (Fase 2) | El motor no sabe nada de permisos ni de la API |

## Cambios de Gradle

Versiones revisadas el 6 nov 2026 en las notas de AndroidX, GitHub y endoflife.date. No pude consultar Maven Central directamente; si Gradle no encuentra alguna, usa la que te sugiera Android Studio.

`gradle/libs.versions.toml` (agrega a lo que ya tienes):

```toml
[versions]
ksp = "2.3.11"
room = "2.8.5"
coroutines = "1.10.2"
junit = "4.13.2"
robolectric = "4.16.1"
androidxTestCore = "1.7.0"
turbine = "1.2.1"

[libraries]
room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
junit = { module = "junit:junit", version.ref = "junit" }
robolectric = { module = "org.robolectric:robolectric", version.ref = "robolectric" }
androidx-test-core = { module = "androidx.test:core-ktx", version.ref = "androidxTestCore" }
turbine = { module = "app.cash.turbine:turbine", version.ref = "turbine" }

[plugins]
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
room = { id = "androidx.room", version.ref = "room" }
```

`build.gradle.kts` de la raíz, en `plugins { }`:

```kotlin
alias(libs.plugins.ksp) apply false
alias(libs.plugins.room) apply false
```

`app/build.gradle.kts`:

```kotlin
plugins {
    // …los que ya tienes (android.application y kotlin.compose)…
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    // …
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // …
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.turbine)
}
```

Notas:
- Con AGP 9 no se agrega `org.jetbrains.kotlin.android` (Kotlin viene integrado). KSP 2.3.10+ ya detecta el Kotlin integrado de AGP 9.
- La plantilla de Android Studio trae `ExampleUnitTest.kt`; puedes borrarlo.
- Robolectric baja la imagen de Android 35 la primera vez que corre (unos 200 MB).
- Room genera el esquema en `app/schemas/`. Súbelo a Git: sirve para migraciones futuras.

## Cómo verificar en tu máquina

```bash
cd ~/Proyectos/anki-racha
./gradlew test                       # 51 del motor + 8 de Room
./gradlew assembleDebug
```

El reporte queda en `app/build/reports/tests/testDebugUnitTest/index.html`.

## Pruebas

**Motor (51, en verde):**

- Los 6 ejemplos de la tabla de la sección 5.
- Día congelado conserva la racha; sin congeladores la reinicia; varios días seguidos gastan uno por día y luego rompen; con racha 0 no se gasta.
- Racha rota y vuelta a hitos; día congelado no cuenta para hitos.
- Tope lleno (evento de pérdida), tope por defecto 5, sin tope; días por hito y bono por terminar todo configurables; completo sin estudio no cuenta.
- Importación arranca con 0 congeladores.
- Los cinco estados de la flama, hoy sin estudio no gasta ni rompe, racha más larga.
- Corrección: día congelado corregido, racha rota reconstruida, corrección con tope lleno, día fuera de la ventana respetado, día dentro de la ventana corregido, día sin estudio antiguo reparado al importar.
- Idempotencia: dos corridas iguales, tres recálculos encadenados sin correcciones, claves de eventos únicas, fusión de fuentes.
- Tiempo: hora de corte (0:00–3:59 cuenta para ayer), corte a las 0:00, Mexico City sin horario de verano, día de 23 h y de 25 h en Nueva York con la 1:30 repetida, racha continua en ambos cambios, cambio de zona, reloj hacia atrás, datos con fecha futura, teléfono apagado varios días.

**Room (8, por correr):** fusión sin perder estudio ni conteos, días cerrados sin registro, recálculo sin eventos duplicados, corrección de punta a punta, reloj hacia atrás, importación sin congeladores, restablecer y observación con Turbine.

## Para la Fase 2

- Crear la clase `Application` que construya `AppContainer` y registrarla en el manifiesto.
- `AnkiDroidSource` con `prop:rated`: cada lectura llama a `repository.record(DayUpdate(..., DaySource.API))` con la fecha de `repository.currentDay()` y luego a `recompute()`.
- Al cerrar el día, consultar `prop:rated=-1` y `-2` y registrarlos antes de recalcular: así se activan las correcciones.
- Estado "Error" de la flama para permiso faltante, API apagada o AnkiDroid ausente.
