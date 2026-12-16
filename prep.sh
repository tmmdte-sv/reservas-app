#!/bin/bash
# Arma las carpetas del proyecto a partir de los archivos planos (a__b__c -> a/b/c)
set -e
for f in *__*; do
  d="${f//__//}"
  mkdir -p "$(dirname "$d")"
  mv "$f" "$d"
done
find app -type f

# Llave de firma fija: se crea una sola vez y el cache de GitHub la conserva,
# asi cada APK nueva se instala encima de la anterior.
mkdir -p ~/.android
if [ ! -f ~/.android/debug.keystore ]; then
  keytool -genkeypair -keystore ~/.android/debug.keystore \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi
