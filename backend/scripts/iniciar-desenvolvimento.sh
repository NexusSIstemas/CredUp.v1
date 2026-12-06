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

marca_arquivos() {
  find /workspace/src /workspace/pom.xml -type f \
    -not -path '*/target/*' \
    -printf '%T@ %p\n' \
    | sort \
    | sha256sum \
    | cut -d ' ' -f 1
}

iniciar_aplicacao
ultima_marca="$(marca_arquivos)"

# Em volumes montados pelo Docker Desktop no Windows, eventos inotify podem não
# chegar ao container. A verificação periódica torna o reload confiável.
while true; do
  sleep 1
  marca_atual="$(marca_arquivos)"
  if [ "$marca_atual" = "$ultima_marca" ]; then
    continue
  fi
  ultima_marca="$marca_atual"
  echo "Alteração detectada. Reiniciando backend..."
  parar_aplicacao
  iniciar_aplicacao
done
