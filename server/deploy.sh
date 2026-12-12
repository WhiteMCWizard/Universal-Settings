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
ROLLOUT_BIN="${DOCKER_CONFIG:-$HOME/.docker}/cli-plugins/docker-rollout"

cd "$(dirname "$0")"
export TAG="${1:-latest}"

if [[ ! -x "$ROLLOUT_BIN" ]]; then
  echo "==> installing docker-rollout $ROLLOUT_VERSION"
  mkdir -p "$(dirname "$ROLLOUT_BIN")"
  curl -fsSL "https://raw.githubusercontent.com/wowu/docker-rollout/$ROLLOUT_VERSION/docker-rollout" -o "$ROLLOUT_BIN"
  chmod +x "$ROLLOUT_BIN"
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
