# Running your own sync server

The sync server is a small Node.js app with a SQLite database, packaged as a Docker Compose stack behind [Caddy](https://caddyserver.com/), which gets HTTPS certificates for you. A €4 VPS handles thousands of players without noticing.

## What you need

- A Linux server with Docker and the Compose plugin
- A domain name with a DNS record pointing at the server
- Ports 80 and 443 open (Caddy needs both to get its certificate)

## Quick start

```sh
git clone https://github.com/WhiteMCWizard/Universal-Settings.git
cd Universal-Settings/server
cp .env.example .env
```

Edit `.env` and set at least:

```sh
DOMAIN=settings.example.com
JWT_SECRET=...        # generate one: openssl rand -hex 32
```

Then start it:

```sh
docker compose up -d
```

This pulls the prebuilt image from `ghcr.io/whitemcwizard/universal-settings-server`. Add `--build` to build it from source instead. Check it's up with `curl https://settings.example.com/health`, then point the mod at it with `serverUrl` in each instance's `config/universalsettings.json`.

## Configuration

Everything lives in `.env`:

| Variable | Required | What it does |
|---|:-:|---|
| `DOMAIN` | ✓ | Domain Caddy serves and gets a certificate for |
| `JWT_SECRET` | ✓ | Signs session tokens. Changing it logs everyone out (the mod re-authenticates on its own) |
| `LOG_LEVEL` | | `trace`, `debug`, `info` (default), `warn` or `error` |
| `AUTH_DISABLED` | | `true` skips the Mojang check so cracked and offline players can sync, default `false`. Read [the warning](#cracked-and-offline-players) first |
| `COMPOSE_FILE` | | Which optional extras to run, see below |
| `TAG` | | Image tag to run, default `latest`. `deploy.sh` sets it for you |

The database lives in `data/universalsettings.db`.

## Cracked and offline players

By default the server checks every player with Mojang, so cracked and offline installs can't log in. To let them in, set this in `.env` and run `docker compose up -d`:

```sh
AUTH_DISABLED=true
```

> [!WARNING]
> This turns off verification for everyone, not only for cracked players. Anyone who can reach your server can read, change and delete the settings and server list of any player whose name or UUID they know. Only use it on a private network or VPN, or with people you trust.

- Players need a mod version newer than 0.3.0. Older ones still try the Mojang check and stop syncing when it fails.
- Without a real account, the UUID comes from the launcher, and most derive it from the username. Use the same username on every install, or they count as different players.
- When you turn the check back on, change `JWT_SECRET` too. Tokens handed out without it otherwise stay valid for up to 24 hours.

## Optional extras

Turn these on by listing their files in `COMPOSE_FILE`, separated by colons:

```sh
COMPOSE_FILE=compose.yaml:compose.observability.yaml:compose.backup.yaml
```

### Stats and logs (`compose.observability.yaml`)

A Grafana dashboard with player counts and growth, active players, mod/loader/Minecraft versions, traffic, response times, login failures and searchable logs. It runs VictoriaLogs (30 days of logs), VictoriaMetrics (1 year of stats), Vector and Grafana, about 250 MB of RAM in total.

| Variable | What it does |
|---|---|
| `STATS_DOMAIN` | Domain for the dashboard, e.g. `stats.example.com`. Point its DNS at the server too |
| `GRAFANA_ADMIN_PASSWORD` | Password for the `admin` user |

The dashboard is generated from `ops/grafana/gen_dashboard.py`. To change it, edit the script and run `python3 ops/grafana/gen_dashboard.py ops/grafana/dashboards/universalsettings.json`. Grafana picks up the new file within about 10 seconds.

### Continuous backups (`compose.backup.yaml`)

[Litestream](https://litestream.io/) streams every database change to S3-compatible storage within seconds, and keeps a month of daily snapshots.

| Variable | What it does |
|---|---|
| `LITESTREAM_BUCKET` | Bucket name |
| `LITESTREAM_ENDPOINT` | S3 endpoint, e.g. `https://fsn1.your-objectstorage.com` |
| `LITESTREAM_REGION` | Region, default `fsn1` |
| `LITESTREAM_ACCESS_KEY_ID`, `LITESTREAM_SECRET_ACCESS_KEY` | Credentials |

To restore, stop the app and run:

```sh
docker compose run --rm litestream restore -config /etc/litestream/litestream.yml \
  -o /data/restored.db /data/universalsettings.db
```

Then replace `data/universalsettings.db` with `data/restored.db`, delete the old `-wal` and `-shm` files, and start the app again. Do a test restore once after setting it up: a backup you've never restored is just a hope.

## Updating

```sh
git pull
./deploy.sh                 # latest image
./deploy.sh sha-1a2b3c4     # a specific build, also how you roll back
```

`deploy.sh` updates without downtime:

1. Saves a snapshot of the database to `data/backups/` (keeps the last 5).
2. Pulls the new image and updates the other services.
3. Starts the new version next to the old one and waits until its healthcheck passes.
4. Stops the old one. Caddy retries any request that hits it while it shuts down, so players never see an error.

If the new version never becomes healthy, it's removed and the old one keeps running. The first time, the script installs [docker-rollout](https://github.com/wowu/docker-rollout) (a pinned, checksum-verified version).

### Deploying from CI

`.github/workflows/server.yml` tests the server and publishes an image tagged `sha-<commit>` and `latest` on every push to `main`. In a fork it can also deploy for you over SSH. Set these in the repository settings:

| Name | Type | Value |
|---|---|---|
| `DEPLOY_HOST` | variable | Server hostname or IP; deploying is off while this is empty |
| `DEPLOY_SSH_KEY` | secret | Private key that can log in to the server |
| `DEPLOY_KNOWN_HOSTS` | secret | Output of `ssh-keyscan <host>` |
| `DEPLOY_USER` | variable | Optional, default `root` |
| `DEPLOY_PATH` | variable | Optional, where the repo is cloned, default `/root/Universal-Settings` |

## Behind Cloudflare

Works out of the box. Caddy only trusts the `CF-Connecting-IP` header when a request really comes from Cloudflare's IP ranges, so logs and rate limits see real player IPs, and nobody can fake one by sending the header themselves. Without Cloudflare that setting does nothing, so leave it in.

## API

| Method and path | Auth |
|---|---|
| `POST /auth/challenge`, `POST /auth/verify` | none, rate limited |
| `GET /players/:uuid/profiles[/default\|/by-name/:name]` | JWT |
| `GET /players/:uuid/profiles/:name` (clients before protocol 3; can't reach a profile named `default`) | JWT |
| `PUT /players/:uuid/profiles/:name` | JWT |
| `POST /players/:uuid/default` | JWT |
| `POST /players/:uuid/profiles/:name/rename` | JWT |
| `DELETE /players/:uuid/profiles/:name` | JWT |
| `GET\|PUT /players/:uuid/exclusions` | JWT |
| `PUT /players/:uuid/profiles/:name/exclusions` | JWT |
| `GET\|PUT /players/:uuid/servers` | JWT |
| `GET /health`, `GET /version` | none |
| `GET /metrics` | none, Prometheus format, only reachable inside the Docker network |

Logging in: the mod asks for a challenge, calls Mojang's `joinServer` with the challenge's server ID, then calls `/auth/verify`. The server checks the join with Mojang's `hasJoined` and returns a JWT valid for 24 hours. With `AUTH_DISABLED=true` the challenge response has `sessionCheck: false`, and both skip the Mojang step. Every `/players/:uuid/...` call needs a JWT for that same UUID.
