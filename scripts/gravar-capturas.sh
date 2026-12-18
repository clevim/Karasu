#!/usr/bin/env bash
# Grava as partes reais das telas (karasu.capture) e as aberturas de tinta (InkOpeningFramesTest)
# e sobe os PNGs na branch captures/telas-reais, com o Clevs como autor.
set -u
cd "$(git rev-parse --show-toplevel)"
git fetch -q origin captures/telas-reais feat/New-Design
git checkout -q -B captures/telas-reais origin/captures/telas-reais
./gradlew :app:testStandardDebugUnitTest \
  --tests "karasu.capture.*" \
  --tests "eu.kanade.tachiyomi.util.view.frames.*" \
  --continue > /tmp/gravar-capturas.log 2>&1
status=$?
mkdir -p capturas
rm -rf capturas/*
cp -r app/build/captures capturas/ 2>/dev/null
cp -r app/build/ink-frames capturas/ 2>/dev/null
cp -r app/build/reports/tests capturas/relatorio-testes 2>/dev/null
tail -60 /tmp/gravar-capturas.log > capturas/gradle-fim.log
git add -f capturas
email=$(git log -1 --format=%ae origin/feat/New-Design)
git -c user.name=clevim -c user.email="$email" commit -q -m "Capturas das telas reais (gradle saiu com $status)"
git push -q origin captures/telas-reais
echo "PRONTO: gradle saiu com $status; capturas em captures/telas-reais ($(find capturas -name '*.png' | wc -l) PNGs)"
