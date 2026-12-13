#!/usr/bin/env bash
# Zero-downtime deploy, run on the server from anywhere:
#
#   server/deploy.sh             deploy the latest image from main
#   server/deploy.sh sha-1a2b3c4 deploy (or roll back to) a specific build
#
# How it works: pull the new image, start it next to the running one, wait until
# its healthcheck passes, then stop the old one. While the old one shuts down
# Caddy retries requests on the new one, so players never see an error. If the
# new container never gets healthy, docker-rollout removes it and the old one
# keeps serving like nothing happened.
#
# Update the repo first (git pull) if you changed config files; this script
# doesn't pull itself, since bash would be running a file that changes under it.
set -euo pipefail

ROLLOUT_VERSION=v0.14
# reviewed by hand; bump both together after reading the new version
ROLLOUT_SHA256=cdeaba6ae9eee3b0b606286e585bbda6787283d801a6ad6d9b9d2bc347fda05b
ROLLOUT_BIN="${DOCKER_CONFIG:-$HOME/.docker}/cli-plugins/docker-rollout"

cd "$(dirname "$0")"
export TAG="${1:-latest}"

if [[ ! -x "$ROLLOUT_BIN" ]]; then
  echo "==> installing docker-rollout $ROLLOUT_VERSION"
  mkdir -p "$(dirname "$ROLLOUT_BIN")"
  curl -fsSL "https://raw.githubusercontent.com/wowu/docker-rollout/$ROLLOUT_VERSION/docker-rollout" -o "$ROLLOUT_BIN.tmp"
  if ! echo "$ROLLOUT_SHA256  $ROLLOUT_BIN.tmp" | sha256sum -c --quiet -; then
    rm -f "$ROLLOUT_BIN.tmp"
    echo "docker-rollout checksum mismatch, refusing to install it" >&2
    exit 1
  fi
  chmod +x "$ROLLOUT_BIN.tmp"
  mv "$ROLLOUT_BIN.tmp" "$ROLLOUT_BIN"
fi

# Snapshot the database first, so a deploy that mangles data is one file copy away
# from undone. VACUUM INTO gives a consistent copy even mid-write. Keeps the last 5.
# Runs inside the live app when there is one (by container id: after a rollout the
# survivor is -2, -3, ..., and compose exec would go looking for -1), otherwise in
# a throwaway container.
snapshot_js="new (require('node:sqlite').DatabaseSync)(process.env.DB_PATH).exec(\"VACUUM INTO '/data/backups/\" + process.argv[1] + \"'\")"
if [[ -f data/universalsettings.db ]]; then
  backup="pre-deploy-$(date +%Y%m%d-%H%M%S)-$TAG.db"
  echo "==> backing up database to data/backups/$backup"
  mkdir -p data/backups
  running=$(docker compose ps -q universalsettings | head -n1)
  if [[ -n "$running" ]]; then
    docker exec "$running" node --no-warnings -e "$snapshot_js" "$backup"
  else
    docker compose run --rm --no-deps -T universalsettings node --no-warnings -e "$snapshot_js" "$backup"
  fi
  ls -1t data/backups/pre-deploy-*.db | tail -n +6 | xargs -r rm --
fi

echo "==> pulling universalsettings:$TAG"
docker compose pull universalsettings

# Everything that isn't the app (caddy, logs, stats, backups): start what's missing
# and recreate whatever's compose config changed. None of these are in the request
# path except caddy, and caddy only gets recreated when its own config changes.
others=$(docker compose config --services | grep -vx universalsettings || true)
if [[ -n "$others" ]]; then
  echo "==> updating sidecars"
  # shellcheck disable=SC2086
  docker compose up -d --no-deps --remove-orphans $others
fi

# Caddy picks up Caddyfile edits without a restart.
docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile --force

echo "==> rolling out universalsettings:$TAG"
docker rollout universalsettings --timeout 90

echo "==> done, running:"
docker compose ps universalsettings --format '{{.Name}}  {{.Image}}  {{.Status}}'
