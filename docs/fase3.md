# Fase 3 – Widget

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- Widget de pantalla principal con `RemoteViews` en XML, en tres tamaños: **2×2** (por defecto), **2×1** (compacto) y **4×2** (amplio).
- **Seis estados** del diseño: apagada, encendida, completa, congelada, sin racha y error. Los cuatro primeros se animan por cuadros con `ViewFlipper` (4 cuadros a 250 ms). El cuadro 1 se ve bien solo, por si el lanzador no anima.
- **21 dibujos vectoriales propios**, con la paleta del diseño y sin arte de terceros. Salen de `tools/gen_drawables.py`.
- La lógica del widget es **Kotlin puro** y tiene pruebas:
  - `WidgetModels` decide estado, textos, cubitos y tamaño.
  - `WidgetInputs` arma la entrada con lo que guarda la Fase 2.
  - `WidgetViews` solo traduce a RemoteViews.
- Se actualiza al terminar **cada** sincronización: cada 15 min, en el cierre del día, al arrancar el teléfono, al cambiar la hora o la zona, al tocar el widget y desde la app.
- **120 pruebas puras en verde** (92 de las fases 1 y 2 + 28 nuevas), corridas fuera de Android Studio con Kotlin 2.0.21 y JUnit 4.13.2. **La parte Android no se compiló aquí**: falta `./gradlew test assembleDebug` en tu máquina.

## Archivos

```
app/src/main/java/dev/ankiracha/
  widget/WidgetModel.kt         estados, tamaños, cubitos, textos (puro)
  widget/WidgetInputs.kt        Settings + snapshot → WidgetInput (puro)
  widget/WidgetViews.kt         WidgetModel → RemoteViews (mapa responsivo en Android 12+)
  widget/WidgetUpdater.kt       lee DataStore y Room y actualiza todos los widgets
  widget/StreakWidgetProvider.kt
  ui/TapActivity.kt             toque: sincroniza ≤ 300 ms y abre AnkiDroid o la solución
  data/StreakRepository.kt      (actualizado) snapshot(atMs) en solo lectura
  work/Workers.kt               (actualizado) actualizan el widget tras sincronizar
  AnkiRachaApp.kt               (actualizado) redibuja con cada sync.latest
app/src/main/res/
  layout/widget_normal.xml  widget_compact.xml  widget_wide.xml
  layout/widget_flame.xml   widget_slots.xml     (piezas incluidas)
  xml/streak_widget_info.xml
  drawable/flame_{lit,out,complete,frozen}_1..4.xml  flame_none.xml  ic_widget_alert.xml
  drawable/cube_{full,new,empty}.xml  bg_widget{,_frozen,_complete}.xml
  values/colors.xml strings.xml dimens.xml themes.xml   values-v31/dimens.xml
app/src/test/java/dev/ankiracha/widget/
  WidgetModelTest.kt  WidgetInputsTest.kt
tools/gen_drawables.py          genera los vectores (y SVG para revisarlos)
```

## Cómo se dibuja

1. Una sincronización (de la Fase 2) guarda en DataStore `lastStatus`, `lastPending` y `lastSyncAtMs`.
2. `WidgetUpdater` lee esos ajustes y pide `StreakRepository.snapshot(lastSyncAtMs)`: es el motor en **solo lectura**, calculado a la hora de la última sincronización.
3. `WidgetInputs.from(...)` arma la entrada. Las causas de error salen de `StatusText` (los mismos textos que en la app).
4. `WidgetModels.build(...)` decide qué se ve y `WidgetViews` lo pasa a RemoteViews.
   - En Android 12+ manda los tres layouts en un mapa (`RemoteViews(Map<SizeF, RemoteViews>)`), así el lanzador cambia de tamaño sin despertar la app.
   - En Android 8–11 elige el layout en `onAppWidgetOptionsChanged`.

Nunca consulta AnkiDroid: solo lee Room y DataStore.

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| Recalcular para el widget | Con la hora de la **última sincronización**, no con la actual | Con la hora actual, el widget cerraría días sin leerlos y mostraría un congelador gastado que tal vez no toca. Mismo principio de la Fase 2: sin datos no se cierran días |
| Estado de un día anterior | Se muestra "apagada" con la racha guardada (o "sin racha" si es 0) | Pasa si WorkManager se retrasa tras el corte. La siguiente sincronización lo corrige |
| Cubito con borde dorado | Los congeladores ganados hoy (eventos `CONGELADOR_GANADO` con fecha de hoy) | Diseño, estado "Completa" |
| Tope distinto de 5 | Se dibujan tantos huecos como el tope (máximo 5); si hay más congeladores que cubitos, se agrega "×N" | La fila del diseño tiene 5 |
| Sin racha | La invitación "Repasa hoy para empezar" sustituye a los cubitos **solo si no hay congeladores** | Los congeladores guardados siguen siendo información útil |
| Alcance con mazos elegidos | "1 mazo" / "N mazos" | No se guarda el nombre del mazo; llega con la pantalla de ajustes (Fase 6) |
| Toque | Un solo `PendingIntent` a `TapActivity`, que decide en el momento: OK → AnkiDroid; sin AnkiDroid → Play Store; API apagada → ajustes de AnkiDroid; sin permiso → la app (que tiene el botón de permiso) | El estado puede cambiar entre la última actualización y el toque |
| Pantalla de toque | Invisible por ahora; espera la sincronización como máximo 300 ms y abre AnkiDroid. La sincronización sigue en segundo plano y redibuja al terminar | La Fase 4 agrega las animaciones Lottie sobre este mismo flujo |
| Tipografía | `sans-serif-black` / `sans-serif-medium` del sistema | Rubik necesita incluir el archivo de fuente; se puede agregar en la Fase 6 |
| Radio de esquinas | 24 dp; en Android 12+, el radio del sistema | Combina con los demás widgets de One UI |
| `updatePeriodMillis` | 0 | Las actualizaciones las hace WorkManager; el mínimo del sistema (30 min) no aporta |

## Pruebas nuevas (28)

- **Modelo (19):**
  - Los seis estados del diseño, con textos exactos ("106 pend.", "Todo listo", "Termina antes de las 4:00", "3 de 5 congeladores").
  - Sin racha con y sin congeladores, error con causa y sin estado guardado, y estado de ayer.
  - Cubitos con tope 3, tope 10 y sin tope; ganados hoy sin rebasar.
  - Hora de corte (medianoche, "la 1:00"), pendientes desconocidos, singulares, tamaños por celdas, y de punta a punta con el motor (racha 3 → 4 al repasar).
- **Adaptador (9):**
  - Estado normal y sin onboarding.
  - Las cuatro causas de error con el texto de `StatusText`.
  - Sin sincronización correcta, congelador ganado hoy con borde dorado, snapshot de ayer.
  - Alcance según mazos, tope y hora de corte desde los ajustes.

## Cómo verificar en tu máquina

```bash
cd ~/Documentos/workspace/Anki-Racha
./gradlew test            # 120 puras + 8 de Room + 1 de la plantilla = 129
./gradlew assembleDebug installDebug
```

Si algo no compila, será en `WidgetViews`, `WidgetUpdater`, `StreakWidgetProvider` o `TapActivity`: pégame el error.

Para retocar los dibujos: edita `tools/gen_drawables.py` y corre

```bash
python3 tools/gen_drawables.py app/src/main/res/drawable /tmp/svg   # los SVG sirven para revisarlos
```

## Checklist del teléfono

- [ ] Mantener presionada la pantalla → Widgets → **Anki Racha** aparece con la vista previa (flama apagada, 3, 106 pend.)
- [ ] Al ponerlo en 2×2 muestra racha y pendientes reales (hoy: 4 y los pendientes actuales)
- [ ] Redimensionar a 2×1 y a 4×2 cambia el layout
- [ ] La flama se anima en One UI
- [ ] Tocar el widget abre AnkiDroid en menos de 2 s
- [ ] Repasar una tarjeta, volver y tocar: la flama pasa de apagada a encendida (o mañana, antes de estudiar)
- [ ] Apagar la API en AnkiDroid y tocar el widget: pasa a "Activa la API de AnkiDroid" y el toque abre AnkiDroid
- [ ] Reiniciar el teléfono: el widget se redibuja sin abrir la app

## Para la Fase 4

- `TapActivity` ya hace el flujo de fondo: sincronizar con presupuesto de 300 ms, actualizar el widget y abrir AnkiDroid o la solución. Falta la pantalla:
  - Lottie por estado y animaciones especiales para los eventos nuevos (`SyncResult.recompute.newEvents`).
  - Duración configurable (`Settings.tapDurationMs`) y "toca para saltar".
  - `WidgetModels.build(...)` ya da los textos de estado y congeladores para reutilizarlos.
- El tema `Theme.AnkiRacha.Tap` es translúcido; para la pantalla completa conviene cambiarlo a uno opaco con el fondo `fondo_pantalla`.
