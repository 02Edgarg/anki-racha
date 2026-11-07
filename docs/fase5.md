# Fase 5 – Importador

Proyecto: **Anki Racha** · Fecha: 6 nov 2026 · Autor: Edgar

## Resumen

- El importador lee un respaldo **`.colpkg` o `.apkg`** elegido con el selector del sistema, agrupa el `revlog` por día de Anki y lo fusiona con el historial. Corre en segundo plano con barra de progreso y sin cargar la colección en memoria.
- **Con tu respaldo real** (`collection-20261106224723.colpkg`): 766 días, 132 484 repasos desde el 10 dic 2022, **racha actual 5** (igual que el teléfono) y **racha más larga 104**. 331 de esos 766 días solo aparecen en repasos de tarjetas ya borradas: la API no los ve y el importador sí.
- El **paso 4 del onboarding ya funciona** ("Elegir respaldo"). En la pantalla de inicio queda **"Resincronizar historial"** hasta que llegue Ajustes (Fase 6).
- La lógica es Kotlin/Java puro (`BackupImporter`, `BackupArchive`, `ReviewDayCounter`, `RevlogSql`) con pruebas. Android solo entra en `AndroidRevlogReader` (SQLite), `ImportController` (selector y scope de la app) e `ImportScreen`.
- **190 pruebas puras en verde** (157 anteriores + 33 nuevas), corridas fuera de Android Studio. Las mismas revisiones de punta a punta con los respaldos de muestra se corrieron aquí con el SQLite de Python; en tu máquina corren con el SQLite de Android (Robolectric, 4 pruebas). **La parte Android no se compiló aquí**: falta `./gradlew test assembleDebug`.

## Archivos

```
app/src/main/java/dev/ankiracha/
  importer/ImportModels.kt         pasos, errores con texto, resumen, estado (puro)
  importer/ReviewDays.kt           ReviewDayCounter: revlog → días de Anki (puro)
  importer/BackupArchive.kt        copia, ZIP, elige la base, quita WAL (puro)
  importer/ZstdUnpacker.kt         descompresión en flujo con zstd-jni
  importer/RevlogReader.kt         interfaz + RevlogSql (consultas y hora de corte)
  importer/AndroidRevlogReader.kt  RevlogReader con android.database.sqlite
  importer/BackupImporter.kt       orquesta los pasos, fusiona y resume (puro)
  importer/ImportController.kt     selector → scope de la app → StateFlow
  ui/importer/ImportScreen.kt      pantalla del diseño (pasos, avance, resumen)
  ui/onboarding/OnboardingScreen.kt  (actualizado) paso 4 abre el importador
  ui/home/HomeScreen.kt            (actualizado) botón "Resincronizar historial"
  MainActivity.kt / AppContainer.kt  (actualizados) navegación e ImportController
  data/AnkiSync.kt                 (actualizado) Trigger.IMPORTACION, minRecheckDays
  data/Settings.kt, SettingsStore.kt (actualizados) lastImportAtMs
  data/StreakRepository.kt         (actualizado) maxEventId()
app/src/main/keepRules/rules.keep  reglas de R8 para zstd-jni
app/src/test/resources/importer/   4 respaldos de muestra
app/src/test/java/dev/ankiracha/importer/
  BackupImporterTest.kt            13 pruebas (orquestación con fuentes falsas)
  BackupArchiveTest.kt              8 (ZIP, zstd, WAL, errores)
  ReviewDayCounterTest.kt           6 (hora de corte, tarjetas distintas, cambio de horario)
  RevlogSqlTest.kt                  4
  SampleBackupChecks.kt             revisiones de punta a punta (abstracta)
  SampleBackupRobolectricTest.kt    4, con el SQLite de Android
  ImporterFixtures.kt
app/src/test/java/dev/ankiracha/data/AnkiSyncTest.kt  +2
tools/gen_sample_backup.py         genera los respaldos de muestra
```

## Cómo funciona

1. **Copiar**: el archivo del selector (SAF) se copia a `cache/importacion/`. Se aceptan todos los tipos (`.colpkg` no tiene MIME registrado) y se valida por contenido.
2. **Descomprimir**: se abre como ZIP y se busca `collection.anki21b` (zstd) → `collection.anki21` → `collection.anki2`. Se descomprime en flujo a `coleccion.db`, se verifica que sea SQLite y se cambia el encabezado de WAL a diario clásico (ver decisiones). El ZIP se borra antes de seguir para liberar espacio.
3. **Leer repasos**: `SELECT id, cid FROM revlog WHERE ease > 0 ORDER BY id`. `ReviewDayCounter` agrupa por día de Anki con la zona del teléfono y la hora de corte, guardando solo las tarjetas del día en curso.
4. **Calcular racha**: cada día se registra como estudiado (fuente `IMPORTACION`, tarjetas distintas). Se marcan `historyImported` y `freezerAwardsStart` (si no existía). Luego se leen de AnkiDroid los días entre el último repaso del respaldo y hoy y se recalcula todo con el motor de la Fase 1.
5. Se borran los temporales (también si falla o se cancela) y se muestra el resumen.

### Pantalla

| Estado | Qué muestra | Botón |
|---|---|---|
| Inicio | Cómo exportar desde AnkiDroid | Elegir respaldo |
| Importando | Archivo, 4 pasos con ✓ / avance / pendiente, "Al terminar verás" con guiones | Cancelar (desactivado al guardar) |
| Terminado | Días importados, racha actual, racha más larga; repasos, días nuevos, correcciones, avisos | Listo |
| Error | Causa y qué hacer | Elegir otro archivo |

Errores con texto propio: no es respaldo, sin repasos ("Incluir programación"), dañado, sin espacio, no se pudo abrir.

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| Qué cuenta como estudio | `ease > 0`, igual que `prop:rated` | "Establecer fecha" y reprogramar no son estudio; importador y API dicen lo mismo |
| Tarjetas borradas | Con "Todos los mazos" sí cuentan | Es estudio real: en tu respaldo son 331 días. La API nunca los verá, y la fusión es OR, así que no hay conflicto |
| Mazos elegidos | `JOIN cards` con `did` u `odid` en la lista (con submazos) | Igual que `did:` en Anki, incluidas tarjetas en mazos filtrados. Las borradas no se pueden atribuir |
| Tarjetas del día | Tarjetas distintas, no repasos | Es la medida de `prop:rated` y de `cardsDone`; la fusión toma el máximo |
| Modo WAL | Se cambian los bytes 18–19 del encabezado de la copia a 1 | El respaldo real viene en WAL (2, 2); abrir en solo lectura una base WAL sin `-wal`/`-shm` puede fallar. Es una copia temporal |
| `collection.anki2` | Solo si no hay otra base | En el respaldo real es una base vacía de 11 tarjetas ("actualiza Anki") |
| Hora de corte | Se lee del respaldo (`config.rollover` o `col.conf`). **Durante el onboarding se adopta**; después solo se avisa si no coincide | En el onboarding no hay días guardados; después, cambiarla movería días cerrados (eso será un ajuste de la Fase 6) |
| Días después del respaldo | Se consultan con `prop:rated` antes de recalcular (`minRecheckDays`, hasta 30) | Un respaldo de hace días no debe romper la racha por días que sí se estudiaron |
| Orden de guardado | Primero los días del respaldo y de la API, luego un solo recálculo | Sin eventos falsos de "racha rota" seguidos de "corrección" |
| Pantalla de toque | Al terminar, los eventos que generó la importación se marcan como vistos (solo si ya se había tocado el widget) | La importación inserta decenas de "racha rota" históricas y alguna reciente; el resumen del importador es su lugar. Cambia lo previsto en la Fase 4: ya no se muestra "Racha recuperada" tras importar; el resumen cuenta las correcciones |
| Repasos con fecha futura | Se ignoran y se cuentan en el resumen | Reloj del teléfono atrasado o adelantado |
| Congeladores | Siguen arrancando en 0: se otorgan desde el día de la primera importación | Decisión abierta de la sección 15. Con tu respaldo, hoy (6 nov) la racha llega a 5 y da 1 congelador por hito |
| Dónde corre | Corrutina en el scope de la app, no WorkManager | El permiso del archivo del selector es temporal. Salir de la pantalla no la detiene; si Android mata el proceso, se vuelve a importar (es idempotente) |
| Cancelar | Se puede hasta "Calculando racha" | Antes de guardar no queda nada a medias; borra los temporales |
| Dependencia | `zstd-jni 1.5.7-6`: `.aar` para la app y `.jar` para pruebas | Lo indica el README de zstd-jni. Hay etiquetas más nuevas en GitHub (1.5.7-24, 18 oct 2026), pero no pude confirmar en Maven Central cuáles están publicadas |

## Resultado con tu respaldo

`collection-20261106224723.colpkg` (3,6 MB), importado aquí con "hoy" = 6 nov 2026, 22:48:

| Dato | Valor |
|---|---|
| Formato | `collection.anki21b` (zstd), esquema 18, encabezado WAL |
| Hora de corte de Anki | 4:00 (coincide) |
| Repasos | 132 484 (todos con `ease > 0`) |
| Días con estudio | 766, del 10 dic 2022 al 6 nov 2026 |
| Días que solo ve el importador | 331 (tarjetas borradas: 95 658 repasos) |
| Racha actual | 5 (2–6 nov) |
| Racha más larga | 104 (103 contando solo tarjetas que aún existen) |
| Rachas rotas en el historial | 186 eventos |
| Tiempo | 0,6 s en la JVM |

Se encontró también la configuración de un add-on de racha de escritorio (`my_anki_streak_addon_data`). No se usa.

## Cambios de Gradle

`gradle/libs.versions.toml`:

```toml
[versions]
zstdJni = "1.5.7-6"

[libraries]
zstd-jni = { module = "com.github.luben:zstd-jni", version.ref = "zstdJni" }
```

`app/build.gradle.kts`:

```kotlin
implementation(libs.zstd.jni) { artifact { type = "aar" } }
testImplementation(libs.zstd.jni)
```

Si Gradle no resuelve el `.aar` con esa sintaxis, usa la forma del README: `implementation("com.github.luben:zstd-jni:1.5.7-6@aar")`.

## Cómo verificar en tu máquina

```bash
cd ~/Documentos/workspace/Anki-Racha
./gradlew test            # 190 puras + 4 de muestra con Robolectric + 9 de Room + 1 de la plantilla = 204
./gradlew assembleDebug installDebug
```

Si algo no compila, lo más probable es `ImportScreen.kt` (Compose) o la línea del `.aar` en Gradle: pégame el error.

Para regenerar los respaldos de muestra:

```bash
pip install zstandard
python3 tools/gen_sample_backup.py app/src/test/resources/importer
```

## Checklist del teléfono

- [ ] Exportar en AnkiDroid: ⋮ → Exportar → Colección (.colpkg), con programación y sin multimedia
- [ ] Inicio → "Resincronizar historial" → Elegir respaldo → avanzan los 4 pasos
- [ ] Resumen: 766 días (o más), racha actual igual a la del widget, racha más larga 104
- [ ] Importar el mismo archivo otra vez → mismos números, "sin días nuevos"
- [ ] Salir de la pantalla a la mitad y volver → sigue el avance
- [ ] Cancelar a la mitad → regresa al inicio sin cambiar la racha
- [ ] Elegir un archivo que no sea respaldo (una foto) → "El archivo no es un respaldo de Anki"
- [ ] Tocar el widget después de importar → no aparece "Racha rota" de días viejos
- [ ] (Opcional) Restablecer la app y hacer el onboarding completo con el paso 4

## Estado

**Fase 5 lista para probar en el teléfono (6 nov 2026).** Pruebas puras en verde; falta compilar e instalar.

## Para la Fase 6

- Ajustes → Datos: "Importar historial" / "Resincronizar historial" abre `ImportScreen`; mostrar `lastImportAtMs`.
- "Restablecer datos" debe limpiar también `historyImported`, `lastImportAtMs`, `freezerAwardsStart` y los `tapSeen*`.
- Cambiar la hora de corte en Ajustes: sugerir la de Anki si un respaldo la trajo distinta.
- Quitar "Resincronizar historial" de la pantalla de inicio cuando exista Ajustes.
