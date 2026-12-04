#!/bin/sh
set -eu

processo=""

iniciar_aplicacao() {
  echo "Iniciando backend em modo de desenvolvimento..."
  mvn -q spring-boot:run &
  processo="$!"
}

parar_aplicacao() {
  if [ -n "$processo" ] && kill -0 "$processo" 2>/dev/null; then
    kill "$processo"
    wait "$processo" || true
  fi
}

encerrar() {
  parar_aplicacao
  exit 0
}

trap encerrar INT TERM

iniciar_aplicacao

while inotifywait -r -q \
  -e modify,create,delete,move \
  --exclude '(^|/)(target|\.git)(/|$)' \
  /workspace/src /workspace/pom.xml; do
  sleep 1
  echo "Alteração detectada. Reiniciando backend..."
  parar_aplicacao
  iniciar_aplicacao
done
