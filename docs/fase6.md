# Fase 6 – Ajustes y pulido

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- **Pantalla de Ajustes** según el diseño (pantalla 8): conexión con **Probar**, hora de corte, mazos incluidos, tope, días por hito, congelador por terminar todo, duración del toque, "Marcar hoy a mano", aviso de flama apagada, importar historial, historial de eventos, restablecer datos y, solo en debug, Depuración. Se abre con el engrane de la pantalla de inicio.
- **Cambiar las reglas recalcula el historial desde cero** (sin eventos viejos ni "correcciones"). Si la racha actual bajaría, la app lo dice antes de aplicar.
- **Aviso opcional** a las 21:00 (hora configurable) si hoy no has estudiado y hay racha que perder. Una vez por día, dentro de una ventana de 2 h. Se quita solo al estudiar.
- **"Marcar hoy como estudiado"** (señal manual): actividad de configuración del widget, que Android 12+ ofrece al mantener presionado el widget.
- **Mazos**: selector en árbol; elegir un mazo incluye sus submazos; los mazos nuevos de AnkiDroid entran solos; el widget muestra el nombre ("Kanji", "3 mazos").
- **README** en español con instalación, reglas, ajustes, límites y la lista de criterios.
- **239 pruebas puras en verde aquí** (182 anteriores que corren fuera de Gradle + 57 nuevas). En tu máquina son **247 puras** (más las 8 de `BackupArchiveTest`, que necesitan zstd-jni) **+ 2 de Room nuevas**. **La parte Android no se compiló aquí**: falta `./gradlew test assembleDebug`.

## Archivos

```
app/src/main/java/dev/ankiracha/
  data/SettingsActions.kt          acciones de Ajustes: reglas, corte, mazos, marcar hoy, aviso, restablecer (puro)
  data/Settings.kt                 (actualizado) aviso, mazos conocidos y nombre, sugerencia de corte, resetState()
  data/SettingsStore.kt            (actualizado) guarda los campos nuevos
  data/DayLedger.kt                (actualizado) snapshot, rebuild, preview, maxEventId, reset
  data/StreakRepository.kt         (actualizado) rebuild/preview, recentEvents()
  data/db/StreakDao.kt             (actualizado) clearResolutions(), replaceResult()
  data/AnkiSync.kt                 (actualizado) mazos nuevos, markToday(), triggers MANUAL/AVISO/AJUSTES, clearLatest()
  data/anki/Decks.kt               (actualizado) roots, label, adoptNew, pickerRows, toggle
  importer/BackupImporter.kt       (actualizado) guarda la hora de corte del respaldo
  widget/WidgetInputs.kt           (actualizado) nombre de la selección de mazos
  work/ReminderPolicy.kt           cuándo avisar y texto (puro)
  work/Reminders.kt                canal, notificación, quitarla
  work/Workers.kt                  (actualizado) ReminderWorker; el muestreo periódico revisa el aviso
  work/WorkScheduler.kt            (actualizado) scheduleReminder(), ensureScheduled(settings)
  work/BootReceiver.kt             (actualizado) reprograma también el aviso
  ui/settings/SettingsScreen.kt    pantalla de Ajustes y sus diálogos
  ui/settings/SettingsComponents.kt grupos, renglones, stepper, switch, encabezado
  ui/settings/DecksScreen.kt       selector de mazos
  ui/settings/EventsScreen.kt      historial de eventos
  ui/settings/SettingsTexts.kt     textos, límites y renglones del historial (puro)
  ui/components/Icons.kt           íconos de línea propios (sin material-icons)
  ui/MarkTodayActivity.kt          "Marcar hoy como estudiado"
  ui/home/HomeScreen.kt            (actualizado) engrane a Ajustes; sin "Resincronizar" ni "Depuración"
  MainActivity.kt                  (actualizado) pila de pantallas; abre Ajustes con un extra
  AppContainer.kt / AnkiRachaApp.kt (actualizados) SettingsActions; quitar el aviso al estudiar
app/src/main/AndroidManifest.xml   POST_NOTIFICATIONS, MarkTodayActivity (APPWIDGET_CONFIGURE)
app/src/main/res/xml/streak_widget_info.xml  configure + reconfigurable|configuration_optional
app/src/main/res/drawable/ic_stat_flame.xml  ícono de la notificación
app/src/test/java/dev/ankiracha/
  data/SettingsActionsTest.kt      22
  data/anki/DeckPickerTest.kt      11
  work/ReminderPolicyTest.kt       12
  ui/settings/SettingsTextsTest.kt 11
  widget/WidgetInputsTest.kt       +1
  importer/BackupImporterTest.kt   +1 aserción (sugerencia de corte)
  data/StreakRepositoryTest.kt     +2 (Room: rebuild y recentEvents)
  data/Fakes.kt                    MemoryLedger con rebuild/preview/reset
README.md
```

## Cómo funciona

### Cambio de reglas

`SettingsActions.changeRules` compara la racha con las reglas actuales (`snapshot`) y con las nuevas recalculadas desde cero (`preview`). Si baja, devuelve `NeedsConfirm` y Ajustes muestra "Tu racha bajaría" con los números. Al aplicar:

1. Guarda los ajustes.
2. `rebuild`: en una transacción de Room borra las resoluciones y los eventos y guarda el resultado nuevo (`StreakDao.replaceResult`).
3. Marca los eventos como vistos para la pantalla de toque (si ya se tocó el widget).
4. Redibuja el widget.

Los recálculos usan la hora de la **última sincronización correcta**, como el widget: así no se cierran días que todavía no se leyeron de AnkiDroid.

### Hora de corte y mazos

- **Hora de corte**: se guarda, se reprograman el cierre del día y el aviso, y se sincroniza revisando los últimos días. Los días guardados conservan su fecha; el motor nunca reabre un día cerrado. Si el último respaldo traía otra hora, Ajustes la muestra con un botón "Usar X:00", y el diálogo marca "la de tu Anki".
- **Mazos**: "Todos" no guarda lista. Con una selección se guardan las raíces (un submazo de un mazo elegido sobra), todos los mazos que existen ahora (`knownDecks`) y el nombre. En cada sincronización, `Decks.adoptNew` agrega los mazos que no estaban y quita los borrados.

### Aviso

| Paso | Qué hace |
|---|---|
| Programar | `ReminderWorker` con retraso hasta la próxima hora del aviso (REPLACE). Se reprograma al cambiar la hora, la hora de corte, al reiniciar el teléfono y tras cada aviso |
| Revisar | Lee AnkiDroid y decide con `ReminderPolicy.decide`: aviso activado, lectura correcta, racha > 0, hoy sin estudio, no avisado hoy y dentro de [hora, hora + 2 h) sin pasar del cierre del día |
| Respaldo | El muestreo de cada 15 min también revisa (solo él; abrir la app o tocar el widget nunca dispara el aviso) |
| Quitar | Cualquier sincronización que vea "hoy estudiado" quita la notificación |

Texto: "¡Te falta tu racha de hoy!" · "Repasa antes de las 4:00 o se gastará 1 de tus 3 congeladores (racha de 5 días)." Tocarla abre la pantalla de toque.

### Marcar hoy

`MarkTodayActivity` es la actividad de configuración del widget. En Android 12+, con `configuration_optional`, no se abre al poner el widget y aparece al mantenerlo presionado. Si la señal manual está apagada, explica cómo activarla y abre Ajustes. Al marcar: registra hoy con la fuente `MANUAL` y sincroniza. Si AnkiDroid no responde, la marca queda guardada y cuenta en la siguiente lectura correcta.

### Restablecer datos

Borra días y eventos, cancela las tareas y la notificación, y borra el estado aprendido: onboarding, método, `historyImported`, `lastImportAtMs`, `freezerAwardsStart`, sincronización, aviso de hoy, sugerencia de corte y todos los `tapSeen*`. Conserva las preferencias (reglas, mazos, duración, señal manual, aviso). La app vuelve sola al onboarding.

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| Reglas nuevas y el pasado | Se aplican a todo el historial (recálculo desde cero) | Es lo que ya decía `Rules`; con "insertar o ignorar" quedarían eventos viejos y cada día distinto saldría como "corrección" |
| Racha que baja al cambiar reglas | Pregunta antes, con la racha y los congeladores de antes y después | Bajar el tope puede romper una racha por un día congelado de hace meses |
| Eventos tras recalcular | Se marcan como vistos | Tienen ids nuevos; sin esto la pantalla de toque repetiría el historial (igual que tras importar) |
| Correcciones viejas | Se pierden al recalcular desde cero | El historial queda como si las reglas nuevas hubieran estado siempre |
| Mazos nuevos | Lista de mazos conocidos; los que no estaban entran solos | Lo pide la sección 12. Guardar "excluidos" no sirve: el conteo del padre ya incluye a sus hijos |
| Mazos y días pasados | No se tocan | La fusión nunca quita estudio; los pendientes y "terminar todo" de hoy sí usan la selección nueva |
| Aviso: WorkManager o AlarmManager | WorkManager + revisión en el muestreo de 15 min | Una alarma inexacta programada con un día de anticipación puede llegar horas tarde; una exacta pide un permiso especial. La ventana de 2 h evita avisos de madrugada |
| Aviso: cuándo no | Sin racha, error de AnkiDroid, ya estudiado, ya avisado | Solo avisa cuando hay algo que perder y el dato es confiable |
| Marcar hoy | Actividad de configuración del widget | Un widget no recibe la pulsación larga; el menú del sistema sí muestra la configuración del widget en Android 12+ |
| Marcar hoy: deshacer | No se puede | La fusión es OR; distinguir la marca de un repaso real necesitaría otra columna. Se avisa antes |
| Restablecer | Conserva preferencias y vuelve al onboarding | Así se puede rehacer el onboarding completo con el paso 4 sin reconfigurar todo |
| Íconos | Vectores propios en `AppIcons` | Material 3 reciente ya no trae material-icons; no vale una dependencia por 7 íconos |

## Cómo verificar en tu máquina

```bash
cd ~/Documentos/workspace/Anki-Racha
./gradlew test            # 247 puras + 4 de muestra (Robolectric) + 11 de Room + 1 de la plantilla = 263
./gradlew assembleDebug installDebug
```

Lo más probable que falle al compilar: algún parámetro de Compose en `SettingsScreen.kt` o `SettingsComponents.kt` (Slider, Switch, AlertDialog) o `Icons.kt`. Pégame el error.

## Checklist del teléfono

- [x] Inicio → engrane → Ajustes se ve como el diseño; **Probar** dice "Conectado a AnkiDroid · leído hace un momento" (7 nov, 6:23)
- [x] Tope (5 → sin tope), días por hito (5 → 10) y "terminar todo" se aplican y recalculan (7 nov). Falta ver el diálogo "Tu racha bajaría"
- [ ] Días por hito 5 → 6 → 5: la racha y los congeladores vuelven a ser los mismos
- [ ] Hora de corte: el diálogo marca "la de tu Anki" en 4:00
- [x] Mazos: apagar "Todos" muestra los 2 mazos con sus pendientes (0 y 120) y "Se cuentan: 2 mazos"
- [x] Duración 0 s: muestra "Con 0 s se abre AnkiDroid directo, sin animación."
- [x] Marcar hoy a mano: activarlo, mantener presionado el widget → **Settings** (One UI) → "¿Marcar hoy como estudiado?" → el widget pasó de 5 (apagada) a 6 (encendida)
- [x] Aviso: llegó a las 6:31 del 7 nov, "¡Te falta tu racha de hoy!", con el texto de 0 congeladores
- [x] Historial de eventos: 187 eventos, congelador ganado el 6 nov y rachas rotas con su fecha
- [x] Restablecer datos → vuelve al paso 4 del onboarding; reimportar da 766 / 5 / 104 y 0 congeladores; Ajustes conservó tope, hito y duración
- [x] Importar historial desde Ajustes → "Última importación: 7 nov 2026, 6:22"; reimportar el mismo respaldo da 766 / 5 / 104 y "sin días nuevos"
- [x] En el APK debug, Depuración aparece al final de Ajustes

## Estado

**Fase 6 terminada (7 nov 2026).** Compila, instala y funciona en el teléfono. Se probaron:
- Ajustes y Probar.
- "Marcar hoy" desde el widget.
- El aviso de flama apagada.
- Cambiar las reglas (tope, días por hito, terminar todo) y el cuadro de número.
- La duración en 0 s.
- El selector de mazos.
- El historial de eventos.
- Importar desde Ajustes.
- Restablecer datos.
- Depuración.

Quedan para el uso diario, sin bloquear nada: ver el diálogo "Tu racha bajaría" (necesita un día congelado que deje de alcanzar congelador) y que el aviso se quite solo al repasar.

Ajustes después de la prueba (versión 6.1):
- "Racha de 1 días" → "Racha de 1 día". Se corrigió en el motor y también al mostrar los eventos ya guardados.
- Resumen del importador: la línea de congeladores era larga y quedaba cortada al pie de la zona con scroll; ahora es más corta.
- "Última importación" ya no muestra el año en curso ("7 nov, 6:22").
- Tope y días por hito: tocar el número abre un cuadro con el teclado numérico y una barra sincronizados (el tope trae además "Sin tope"). Los botones − y + siguen igual.
- Congeladores: la sección se ponía gris un instante en cada cambio (se desactivaba mientras se recalculaba). Ahora solo se atenúa si el recálculo tarda más de 0,4 s; mientras tanto, los toques extra se ignoran.

Probado el 7 nov, 6:41: el cuadro de número (teclado, barra, "Sin tope", error con 50 > 30), el selector de mazos (2 mazos) y la pantalla de toque tras restablecer e importar (racha 5, apagada, 0 de 3 congeladores).

Pendiente en el teléfono: el diálogo "Tu racha bajaría" y que el aviso se quite solo al estudiar.

Nota: el 7 nov quedó marcado a mano como prueba (fuente `MANUAL`). Si hoy repasas en AnkiDroid no cambia nada; si no, ese día igual cuenta.
