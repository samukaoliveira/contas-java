#!/usr/bin/env bash
# Atualiza a API na VPS. Nunca importa os dados do H2.
set +x
set -euo pipefail
umask 077

dir=/opt/snfin-novo
base="$dir/.env"
image=samukaoliveira/snfin-api:latest
name=snfin-api
network=snfin-network

fail() { echo "$*" >&2; exit 1; }
[[ -r "$base" ]] || fail "Arquivo ausente: $base"
command -v curl >/dev/null || fail "Instale curl na VPS."
docker network inspect "$network" >/dev/null
old=$(docker inspect --type container -f '{{.Id}}' "$name")
previous="$name-anterior-${old:0:12}"

if grep -Eq '^[[:space:]]*(SPRING_DATASOURCE_[A-Z_]+|SPRING_APPLICATION_JSON|SPRING_CONFIG_LOCATION)=' "$base"; then
  fail "Revise as variáveis SPRING_DATASOURCE ou de configuração em $base antes da troca."
fi
if grep -E '^[[:space:]]*CONTAS_SPACES=' "$base" | grep -Ev '=([[:space:]]*|\[\])[[:space:]]*$' >/dev/null; then
  fail "Há outros espaços em CONTAS_SPACES. Revise os bancos desses espaços antes da troca."
fi

if [[ $(grep -c '^DATABASE_URL=' "$base") != 1 ]] ||
   ! grep -Eq '^DATABASE_URL=jdbc:postgresql://[a-zA-Z0-9.-]+\.neon\.tech(:[0-9]+)?/[^[:space:]?]+\?[^[:space:]]+$' "$base"; then
  fail "Configure uma única DATABASE_URL JDBC do Neon em $base, sem aspas."
fi
for param in user password; do
  grep -Eq "^DATABASE_URL=.*[?&]${param}=[^&[:space:]]+" "$base" ||
    fail "Falta o parâmetro $param na DATABASE_URL."
done
grep -Eq '^DATABASE_URL=.*[?&]sslmode=(require|verify-ca|verify-full)(&|$)' "$base" ||
  fail "Confira o sslmode da DATABASE_URL para usar TLS com o Neon."

docker pull "$image"
# Preserve o contêiner anterior e seu sistema de arquivos até confirmar a troca.
new=
restore() {
  local status=$?
  trap - EXIT
  if [[ -n "$new" ]]; then docker rm -f "$new" >/dev/null || true; fi
  echo "Falha na atualização. Restaurando o contêiner anterior." >&2
  if [[ "$(docker inspect -f '{{.Name}}' "$old")" != "/$name" ]]; then
    docker rename "$old" "$name"
  fi
  docker start "$old" >/dev/null
  exit "$status"
}
trap restore EXIT
trap 'exit 1' INT TERM
docker stop --time 30 "$old" >/dev/null
docker rename "$old" "$previous"
new=$(docker create --name "$name" --network "$network" \
  --env-file "$base" \
  --env SPRING_PROFILES_ACTIVE=postgres \
  -p 127.0.0.1:12000:8080 "$image")
docker start "$new" >/dev/null

for attempt in {1..90}; do
  if [[ "$(docker inspect -f '{{.State.Running}}' "$new")" != true ]]; then break; fi
  if curl -fsS --max-time 2 http://127.0.0.1:12000/health 2>/dev/null | grep -F '"status":"UP"' >/dev/null; then
    docker logs "$new" 2>&1 | grep -F 'Database: jdbc:postgresql://' | grep -F '.neon.tech' >/dev/null ||
      fail "Não foi possível confirmar o Neon nos logs do Flyway."
    docker update --restart unless-stopped "$new" >/dev/null
    trap - EXIT INT TERM
    echo "API ativa no Neon. Contêiner anterior preservado e parado: $previous"
    exit 0
  fi
  sleep 1
done
docker logs --tail 100 "$new" 2>&1 | grep -Eo 'SQL State *: [A-Z0-9]+|[a-zA-Z]+Exception:' | sort -u >&2 || true
fail "A API não ficou pronta. Confira o acesso ao Neon."
