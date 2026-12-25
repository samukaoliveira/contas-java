#!/usr/bin/env bash
# Atualiza a API na VPS. Nunca importa os dados do H2.
set +x
set -euo pipefail
umask 077

dir=/opt/snfin-novo
base="$dir/.env"
neon="$dir/.env.neon"
image=samukaoliveira/snfin-api:latest
name=snfin-api
network=snfin-network
tmp=

fail() { echo "$*" >&2; exit 1; }
trap 'if [[ -n "$tmp" ]]; then rm -f -- "$tmp"; fi' EXIT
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

if [[ ! -f "$neon" ]]; then
  echo "No Neon, abra Connect, desative Connection pooling e selecione o banco vazio."
  read -r -p 'Host direto (ep-...neon.tech, sem porta): ' host
  read -r -p 'Banco: ' db
  read -r -p 'Usuário (role): ' role
  IFS= read -rs -p 'Senha do banco: ' password
  echo
  [[ "$host" =~ ^ep-[a-z0-9-]+\.[a-z0-9.-]+\.neon\.tech$ && "$host" != *-pooler.* ]] || fail "Informe o host direto do Neon."
  [[ "$db" =~ ^[A-Za-z0-9_.-]+$ && -n "$role" && -n "$password" ]] || fail "Confira banco, usuário e senha."
  tmp=$(mktemp "$dir/.env.neon.XXXXXXXX")
  {
    printf 'CONTAS_DB_URL=jdbc:postgresql://%s:5432/%s?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory\n' "$host" "$db"
    printf 'CONTAS_DB_USER=%s\nCONTAS_DB_PASSWORD=%s\n' "$role" "$password"
  } > "$tmp"
  unset password
fi
db_env=${tmp:-$neon}
chmod 600 "$db_env"
grep -Eq '^CONTAS_DB_URL=jdbc:postgresql://ep-[a-z0-9-]+\.[a-z0-9.-]+\.neon\.tech:5432/' "$db_env" || fail "Confira CONTAS_DB_URL em $db_env."

docker pull "$image"
# Preserve o contêiner anterior e seu sistema de arquivos até confirmar a troca.
new=
restore() {
  local status=$?
  trap - EXIT
  if [[ -n "$new" ]]; then docker rm -f "$new" >/dev/null || true; fi
  if [[ -n "$tmp" ]]; then rm -f -- "$tmp"; fi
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
  --env-file "$base" --env-file "$db_env" \
  --env SPRING_PROFILES_ACTIVE=postgres \
  --env SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.postgresql.Driver \
  -p 127.0.0.1:12000:8080 "$image")
docker start "$new" >/dev/null

for attempt in {1..90}; do
  if [[ "$(docker inspect -f '{{.State.Running}}' "$new")" != true ]]; then break; fi
  if curl -fsS --max-time 2 http://127.0.0.1:12000/health 2>/dev/null | grep -F '"status":"UP"' >/dev/null; then
    docker logs "$new" 2>&1 | grep -F 'Database: jdbc:postgresql://' | grep -F '.neon.tech:' >/dev/null ||
      fail "Não foi possível confirmar o Neon nos logs do Flyway."
    docker update --restart unless-stopped "$new" >/dev/null
    if [[ -n "$tmp" ]]; then mv "$tmp" "$neon"; fi
    trap - EXIT INT TERM
    echo "API ativa no Neon. Contêiner anterior preservado e parado: $previous"
    exit 0
  fi
  sleep 1
done
docker logs --tail 100 "$new" 2>&1 | grep -Eo 'SQL State *: [A-Z0-9]+|[a-zA-Z]+Exception:' | sort -u >&2 || true
fail "A API não ficou pronta. Confira o acesso ao Neon."
