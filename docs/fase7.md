# Fase 7 – Finalización: ícono y APK normal

Proyecto: **Anki Racha** · Fecha: 7 nov 2026 · Autor: Edgar

## Resumen

- **Ícono nuevo** según el diseño (página 1): tarjeta de Anki, cubito de hielo y flama sobre el fondo #1E1F24. Es **adaptativo** (One UI le pone su squircle) y trae la versión de un color para los **íconos temáticos** (contorno de la tarjeta + flama con la brasa hueca), como el diseño. Sale de `tools/gen_icon.py`; se quitaron los PNG del ícono de plantilla de Android Studio.
- El onboarding ya mostraba `ic_launcher_foreground` en su cuadro de 64 dp: ahora ahí sale el ícono nuevo, sin tocar código.
- **APK normal (release)**: firmado con una llave propia, sin la pantalla de Depuración ni el "Omitir" del onboarding, y con R8 sobre androidx/kotlin.
- **La debug queda aparte**: paquete `dev.ankiracha.debug`, se llama "Racha debug" y su ícono tiene fondo gris. Las dos se pueden tener instaladas a la vez.
- **Arranque oscuro** en Android 12+: la pantalla de inicio del sistema usa el fondo de la app y el ícono nuevo, sin destello claro.
- Versión **1.0.0** (versionCode 1).
- **No se compiló aquí** (no hay SDK de Android). Falta `./gradlew assembleRelease` en tu máquina.

## Archivos

```
tools/gen_icon.py                                   genera el ícono (fondo, frente, monocromo) y sus SVG
tools/crear_llave.sh                                crea anki-racha.jks y keystore.properties (una vez)
app/src/main/res/drawable/ic_launcher_background.xml   (nuevo dibujo) fondo #1E1F24
app/src/main/res/drawable/ic_launcher_foreground.xml   (nuevo dibujo) tarjeta + cubito + flama
app/src/main/res/drawable/ic_launcher_monochrome.xml   ícono temático
app/src/main/res/mipmap-anydpi/ic_launcher*.xml        (actualizados) usan el monocromo propio
app/src/main/res/mipmap-*dpi/                          (borrados) PNG del ícono de plantilla
app/src/main/res/values-v31/themes.xml              arranque oscuro de Android 12+
app/src/debug/res/values/strings.xml                "Racha debug", "Racha de Anki (debug)"
app/src/debug/res/drawable/ic_launcher_background.xml  fondo gris solo en debug
app/build.gradle.kts                                (actualizado) firma, sufijo .debug, 1.0.0
app/src/androidTest/.../ExampleInstrumentedTest.kt  (actualizado) paquete dev.ankiracha.debug
.gitignore                                          (actualizado) keystore.properties, *.jks
docs/icono/                                         el ícono en SVG y PNG de 512 px
README.md                                           (actualizado) instalar la versión normal
```

## Cómo funciona

### Ícono

| Capa | Qué dibuja |
|---|---|
| Fondo | Liso, #1E1F24 (Fondo de la paleta) |
| Frente | Tarjeta crema girada −8° con dos renglones, cubito Hielo girado 11° con brillo, flama Flama/Brasa con contorno oscuro de 22 px que la separa de la tarjeta |
| Monocromo | Contorno de la tarjeta, cortado donde está la flama, y la flama con la brasa hueca. Android y One UI lo tiñen con los colores del tema |

La flama es la misma de `gen_drawables.py` (`flame_outer`/`flame_inner`, cuadro 1), así el ícono y el widget coinciden. El script comprueba que todo quede dentro de la zona segura del ícono adaptativo (lo más lejano queda a 27,7 dp del centro; el límite es 33), así ningún lanzador lo recorta.

Para cambiarlo: edita `tools/gen_icon.py` y corre

```bash
python3 tools/gen_icon.py app/src/main/res docs/icono
```

(el fondo gris de debug es una copia aparte en `app/src/debug/res/drawable`).

### Firma

`app/build.gradle.kts` lee `keystore.properties` de la raíz. Si existe, el release se firma con esa llave; si no, `assembleRelease` se detiene con "Falta keystore.properties… bash tools/crear_llave.sh". Así nunca sale un APK release sin firmar (Android no lo instala).

`crear_llave.sh` usa `keytool` (el del `jbr` de Android Studio si no está en el PATH), pide una contraseña y crea una llave RSA de 4096 bits válida 100 años. No sobrescribe una llave existente.

## Decisiones tomadas en esta fase

| Tema | Decisión | Motivo |
|---|---|---|
| Ícono: PNG por densidad | No hacen falta | minSdk 26: todos los teléfonos usan el ícono adaptativo |
| Ícono temático | Monocromo propio, como el diseño | La plantilla reutilizaba el frente de colores, que teñido queda como una mancha |
| Ícono: generado por script | Igual que los dibujos del widget | Las coordenadas del diseño quedan en un solo lugar y se puede regenerar |
| Debug y release | Paquetes distintos (`.debug`) | Se pueden tener las dos; la normal no se confunde con la de pruebas en el lanzador ni en la lista de widgets |
| Llave | Propia, fuera del repo | Con la llave debug, reinstalar Fedora o cambiar de computadora impediría actualizar sin perder datos igual; así al menos es un archivo que se respalda a propósito |
| R8 | Se deja como estaba: solo androidx/kotlin | El código propio, Room, WorkManager (crea los workers por nombre), Lottie y zstd-jni (JNI) conservan sus nombres sin reglas de keep |
| Arranque de Android 12+ | Fondo oscuro de la app | Sin esto, el sistema muestra un fondo claro un instante antes de la app oscura |
| Versión | 1.0.0, versionCode 1 | Primera versión de uso diario; para actualizar se sube el versionCode |

## Cambiar de la debug a la normal en tu teléfono

La app que tienes hoy es la debug vieja con el paquete `dev.ankiracha` y la llave debug. La normal usa ese mismo paquete con otra llave, así que **Android no la instala encima**: hay que desinstalar la vieja. Eso borra la racha guardada y los ajustes; el historial se recupera reimportando.

1. Repasa hoy en AnkiDroid (la marca manual del 7 nov se pierde al desinstalar).
2. En AnkiDroid: ⋮ → Exportar → Colección (.colpkg), con programación, sin multimedia.
3. Anota tus ajustes: tope, días por hito, terminar todo, duración del toque, marcar hoy, aviso y su hora.
4. En la computadora:
   ```bash
   cd ~/Documentos/workspace/Anki-Racha
   bash tools/crear_llave.sh
   ./gradlew assembleRelease
   adb uninstall dev.ankiracha
   adb install app/build/outputs/apk/release/app-release.apk
   ```
5. Abre **Anki Racha**: onboarding, permiso, importa el respaldo del paso 2.
6. Vuelve a poner tus ajustes y el widget (el viejo desapareció con la app).

Los congeladores se pierden, pero al 7 nov tenías 0, así que no cambia nada.

## Cómo verificar en tu máquina

```bash
./gradlew test                  # deben seguir pasando las 263
./gradlew assembleDebug         # ahora instala "Racha debug" (dev.ankiracha.debug)
./gradlew assembleRelease       # pide keystore.properties
```

Lo más probable que falle: la tarea `lintVitalAnalyzeRelease`, que solo corre en release y puede marcar algo que debug no marcaba, o R8 con alguna advertencia de una biblioteca. Pégame el error.

## Checklist del teléfono

- [ ] `assembleRelease` compila y el APK se instala
- [ ] En el lanzador aparece **Anki Racha** con el ícono nuevo (squircle de One UI, nada recortado)
- [ ] Con íconos temáticos activados (Fondo de pantalla y estilo → Paleta de colores → aplicar a íconos), se ve el ícono de un color
- [ ] El cuadro del onboarding muestra el ícono nuevo
- [ ] Al abrirla, el arranque es oscuro con el ícono, sin destello claro
- [ ] En Ajustes **no** aparece Depuración; en el onboarding no aparece "Omitir por ahora"
- [ ] Onboarding + importar dan la racha correcta; el widget nuevo funciona (toque, animación, apertura de AnkiDroid)
- [ ] El aviso y "Marcar hoy" funcionan en la versión normal (después de volver a activarlos)
- [ ] (Opcional) `installDebug` instala "Racha debug" con fondo gris al lado de la normal

## Estado

**Fase 7 lista para probar.** Falta compilar el release en tu máquina y la checklist del teléfono.
