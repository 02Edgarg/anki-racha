#!/usr/bin/env bash
# Crea la llave para firmar el APK normal (release) de Anki Racha. Se corre UNA vez.
#
#   bash tools/crear_llave.sh
#
# Deja en la raíz del proyecto:
#   anki-racha.jks         la llave (NO la pierdas: sin ella no se puede actualizar la app
#                          instalada; habría que desinstalar y volver a importar el historial)
#   keystore.properties    contraseñas para Gradle
# Los dos están en .gitignore. Respáldalos fuera del proyecto (USB, gestor de contraseñas).
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -e anki-racha.jks || -e keystore.properties ]]; then
    echo "Ya existe anki-racha.jks o keystore.properties; no se sobrescribe nada." >&2
    exit 1
fi

KEYTOOL="keytool"
if ! command -v keytool >/dev/null; then
    KEYTOOL="${JAVA_HOME:-$HOME/Apps/android-studio/jbr}/bin/keytool"
fi
[[ -x "$KEYTOOL" ]] || command -v "$KEYTOOL" >/dev/null || {
    echo "No encuentro keytool. Exporta JAVA_HOME (p. ej. el jbr de Android Studio)." >&2; exit 1; }

read -r -s -p "Contraseña nueva para la llave (6+ caracteres): " PASS; echo
read -r -s -p "Repítela: " PASS2; echo
[[ "$PASS" == "$PASS2" ]] || { echo "No coinciden." >&2; exit 1; }
[[ ${#PASS} -ge 6 ]] || { echo "Muy corta." >&2; exit 1; }

"$KEYTOOL" -genkeypair -v \
    -keystore anki-racha.jks -storetype PKCS12 \
    -alias anki-racha -keyalg RSA -keysize 4096 -validity 36500 \
    -storepass "$PASS" -keypass "$PASS" \
    -dname "CN=Anki Racha, O=Personal, C=MX"

cat > keystore.properties <<PROPS
storeFile=anki-racha.jks
storePassword=$PASS
keyAlias=anki-racha
keyPassword=$PASS
PROPS
chmod 600 keystore.properties anki-racha.jks

echo
echo "Listo. Ahora: ./gradlew assembleRelease"
echo "Respaldar: anki-racha.jks y keystore.properties (fuera del proyecto)."
