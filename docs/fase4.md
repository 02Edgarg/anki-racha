# Fase 4 – Pantalla de toque

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- Al tocar el widget se abre una pantalla completa y breve: sincroniza (máximo 300 ms), celebra o avisa, y abre AnkiDroid. Un toque en cualquier parte la salta.
- **Escenas especiales** para lo que pasó desde el último toque: flama encendida, hito de racha, terminar todo, congelador perdido por tope, racha salvada, racha rota y racha recuperada por sincronización. Después, AnkiDroid.
- **12 animaciones Lottie propias**, generadas con `tools/gen_lottie.py` con la paleta del diseño. Sin arte de terceros.
- La lógica es **Kotlin puro** (`TapModels`) con pruebas. `TapScreen` solo dibuja y `TapActivity` solo reproduce, guarda lo visto y abre la app correcta.
- En error (API apagada, sin permiso, sin AnkiDroid) **no abre AnkiDroid**: muestra la causa y un botón a la solución.
- **157 pruebas puras en verde** (120 de las fases 1–3 + 37 nuevas, contando el ajuste de abajo). Se corrieron fuera de Android Studio con Kotlin 2.2.10. **La parte Android no se compiló aquí**: falta `./gradlew test assembleDebug` en tu máquina (incluye 1 prueba nueva de Room).

## Archivos

```
app/src/main/java/dev/ankiracha/
  ui/tap/TapModel.kt          escenas, prioridades, textos, tiempos (puro)
  ui/tap/TapScreen.kt         Compose: chip, Lottie, número, frase, cubitos, barra de progreso
  ui/TapActivity.kt           (reescrita) sincroniza, arma el modelo, guarda lo visto, sale
  data/StreakRepository.kt    (actualizado) unseenEvents(afterId, today)
  data/db/StreakDao.kt        (actualizado) eventsAfter(id), maxEventId()
  data/Settings.kt            (actualizado) tapSeenDay / Studied / Complete / EventId
  data/SettingsStore.kt       (actualizado) guarda esos cuatro valores
app/src/main/res/raw/tap_*.json   12 animaciones
app/src/main/res/values/themes.xml  Theme.AnkiRacha.Tap ahora es opaco
app/src/test/java/dev/ankiracha/
  ui/tap/TapModelTest.kt      33 pruebas
  data/StreakRepositoryTest.kt  +1 (eventos sin ver)
tools/gen_lottie.py           genera las animaciones
docs/fase4-animaciones.png    6 cuadros de cada animación, renderizados con lottie-web
```

## Cómo funciona

1. `TapActivity` lanza la sincronización en el scope de la app y la espera 300 ms. Si no llega, usa el último estado guardado (`snapshot`) y la sincronización termina en segundo plano.
2. Lee los eventos con `id` mayor al último que ya mostró (`tapSeenEventId`).
3. `TapModels.build(...)` compara el estado con lo último visto (`tapSeenDay`, `tapSeenStudied`, `tapSeenComplete`) y arma las escenas.
4. Al terminar o saltar: guarda lo visto, actualiza el widget y abre AnkiDroid.

### Escenas

| Escena | Cuándo | Animación |
|---|---|---|
| Estado | Nada nuevo que celebrar | Una por flama: apagada, encendida, completa, congelada, sin racha |
| Encendiste la flama | Hoy hay estudio y no se había celebrado | `tap_ignite` (gris → naranja con chispas) |
| Hito de racha | `CONGELADOR_GANADO` o `PERDIDO` por hito | `tap_freezer_earned` / `tap_freezer_lost` |
| Terminaste todo | Congelador por terminar todo, o día completo sin bono | Cubo que cae, cubo que se parte o flama dorada |
| Racha salvada | `CONGELADOR_GASTADO` (los días seguidos se agrupan) | `tap_freezer_spent` (el hielo envuelve la flama) |
| Racha rota | `RACHA_ROTA` | `tap_streak_broken` (se apaga y echa humo) |
| Racha recuperada | `CORRECCION` | `tap_streak_restored` (el hielo se rompe) |
| Error | Estado distinto de OK, sin onboarding o sin datos | `tap_error`, con botón a la solución |

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| "Desde la última vez" | Se guarda el último `streak_events.id` mostrado, no se usa `newEvents` de la sincronización | La sincronización de cada 15 min inserta los eventos antes del toque; con `newEvents` nunca se verían |
| Primer toque | Solo celebra lo de hoy | Evita repetir todo el historial tras el onboarding |
| Eventos viejos | Después, solo los de los últimos 7 días | Una importación inserta eventos con fechas antiguas; esos los resume la pantalla del importador |
| Corrección y gasto del mismo día | Se muestra solo la corrección | Lo que la corrección deshizo ya no se lamenta |
| Máximo de escenas | 3, por prioridad: encendida > hito > terminar todo > salvada > corrección > rota. Se muestran en orden de la historia | Que el toque no se vuelva largo |
| Duración | Escena de estado = `tapDurationMs` (1,2 s). Escenas especiales = el mayor entre `tapDurationMs` y 0,9 s | Sin novedades sigue por debajo de 2 s; las especiales se alcanzan a ver |
| Duración 0 | Sin pantalla: abre AnkiDroid de inmediato y marca todo como visto | Es lo que pide quien elige 0 |
| Error | La pantalla espera al usuario; no marca nada como visto | Los eventos se celebran cuando vuelva a funcionar |
| Cubitos y textos | Los mismos de `WidgetModels` (`slots`, `freezersText`, `deadline`) | Widget y pantalla dicen lo mismo |
| Borde de los ganados hoy | Dorado, igual que el widget | El diseño de la pantalla lo mostraba blanco; dorado es la regla del diseño del widget |
| Tema | `Theme.AnkiRacha.Tap` hereda del tema de la app (opaco, fondo `fondo_pantalla`) | Lo pedía la Fase 3 para la pantalla completa |
| Restablecer datos | `tapSeen*` no se borran todavía | Lo hará la pantalla de ajustes (Fase 6) |

## Cambios de Gradle

Lottie 6.7.1 es la etiqueta más reciente en GitHub (`airbnb/lottie-android`). No pude consultar Maven Central; si Gradle no la encuentra, usa la que te sugiera Android Studio.

`gradle/libs.versions.toml`:

```toml
[versions]
lottie = "6.7.1"

[libraries]
lottie-compose = { module = "com.airbnb.android:lottie-compose", version.ref = "lottie" }
```

`app/build.gradle.kts`:

```kotlin
implementation(libs.lottie.compose)
```

## Cómo verificar en tu máquina

```bash
cd ~/Documentos/workspace/Anki-Racha
./gradlew test            # 157 puras + 9 de Room + 1 de la plantilla = 167
./gradlew assembleDebug installDebug
```

Si algo no compila, será en `TapScreen.kt` o `TapActivity.kt`: pégame el error.

Para retocar las animaciones:

```bash
python3 tools/gen_lottie.py app/src/main/res/raw
```

## Checklist del teléfono

- [ ] Sin repasar hoy: tocar el widget → flama apagada con humo, "¡Te falta tu racha de hoy!", barra de progreso, abre AnkiDroid en < 2 s
- [ ] Repasar una tarjeta y volver a tocar → "+1 día de racha", animación de encender, racha 4 → 5
- [ ] Tocar otra vez → ya no repite la celebración ("¡Racha encendida!")
- [ ] "Toca para saltar" abre AnkiDroid de inmediato
- [ ] API apagada → "Activa la API de AnkiDroid" con botón; no abre AnkiDroid
- [ ] La pantalla no queda en recientes
- [ ] El widget se actualiza al volver

## Ajuste tras la prueba en el teléfono (6 nov 2026, 22:33)

**Problema:** con AnkiDroid cerrado, el toque mostraba "AnkiDroid no respondió". Con AnkiDroid en segundo plano funcionaba bien ("¡Racha encendida!", 4 días).

**Causa:** con AnkiDroid cerrado, la primera consulta al proveedor regresa vacía o falla mientras su proceso arranca. La sincronización lo marcaba como `UNAVAILABLE` y la pantalla lo trataba como un error que bloquea.

**Cambios:**

| Dónde | Cambio |
|---|---|
| `AnkiDroidSource.read` | Si la consulta no responde pero AnkiDroid está instalado, con la API activa y con permiso, reintenta a los 0,5 s y a los 1,5 s más (la primera consulta ya lo despertó). Cada falla queda en logcat con la etiqueta `AnkiDroidSource` |
| `TapModels` | "No respondió" con datos guardados ya no es error: muestra la racha guardada y abre AnkiDroid. Sin datos sigue siendo error |
| `WidgetInputs` | Lo mismo en el widget: no cambia a "Error" solo porque AnkiDroid estaba cerrado |

Los errores que sí requieren al usuario (sin AnkiDroid, API apagada, sin permiso) no cambian. **157 pruebas puras en verde** (4 nuevas).

Si después de esto el widget no se actualiza con AnkiDroid cerrado, revisar si One UI tiene a AnkiDroid en *Ajustes → Batería → Límites de uso en segundo plano → Apps en suspensión profunda*, y ver la causa con:

```bash
adb logcat -s AnkiDroidSource
```

## Estado

Código y pruebas listos (6 nov 2026). Falta compilar e instalar en el teléfono.

## Para la Fase 5

- Los eventos que inserte la importación con fechas de más de 7 días no aparecen en la pantalla de toque; el resumen del importador es su lugar.
- Si la importación corrige días recientes, el siguiente toque muestra "Racha recuperada".
