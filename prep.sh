#!/bin/bash
# Arma las carpetas del proyecto a partir de los archivos planos (a__b__c -> a/b/c)
set -e
for f in *__*; do
  d="${f//__//}"
  mkdir -p "$(dirname "$d")"
  mv "$f" "$d"
done
find app -type f
