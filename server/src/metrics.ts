import type { FastifyInstance } from 'fastify';
import type { Db } from './db.js';
import { PROTOCOL_VERSION, SERVER_VERSION } from './version.js';

const DAY_MS = 24 * 60 * 60 * 1000;
const ACTIVE_WINDOWS = [
  ['24h', DAY_MS],
  ['7d', 7 * DAY_MS],
  ['30d', 30 * DAY_MS],
] as const;
/** Caps the game_version label so a weird client can't blow up the series count. */
const MAX_GAME_VERSIONS = 30;

type Sample = [labels: Record<string, string>, value: number];

interface Metric {
  name: string;
  help: string;
  samples: Sample[];
}

function escapeLabel(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"').replace(/\n/g, '\\n');
}

function render(metrics: Metric[]): string {
  const lines: string[] = [];
  for (const { name, help, samples } of metrics) {
    lines.push(`# HELP ${name} ${help}`, `# TYPE ${name} gauge`);
    for (const [labels, value] of samples) {
      const pairs = Object.entries(labels).map(([k, v]) => `${k}="${escapeLabel(v)}"`);
      lines.push(`${name}${pairs.length ? `{${pairs.join(',')}}` : ''} ${value}`);
    }
  }
  return lines.join('\n') + '\n';
}

/**
 * Prometheus-format gauges for the numbers that live in the database rather than
 * in the logs (how many players, how many still around). Request rates, errors
 * and latency come from the logs instead, so there's no need to count them twice.
 *
 * Internal only: VictoriaMetrics scrapes it over the docker network. Anything that
 * came through Caddy carries X-Forwarded-For, and gets a 404.
 */
export function registerMetricsRoute(app: FastifyInstance, db: Db): void {
  const countPlayers = db.prepare('SELECT COUNT(*) AS n FROM players');
  const countActive = db.prepare('SELECT COUNT(*) AS n FROM players WHERE last_seen_at >= ?');
  const countNew = db.prepare('SELECT COUNT(*) AS n FROM players WHERE created_at >= ?');
  const countProfiles = db.prepare('SELECT COUNT(*) AS n FROM profiles');
  const byScope = db.prepare(
    `SELECT COALESCE(servers_scope, 'unset') AS k, COUNT(*) AS n FROM players GROUP BY k`,
  );
  const byGameVersion = db.prepare(
    `SELECT COALESCE(game_version, 'unknown') AS k, COUNT(*) AS n FROM profiles
     GROUP BY k ORDER BY n DESC LIMIT ${MAX_GAME_VERSIONS}`,
  );
  const pageCount = db.prepare('PRAGMA page_count');
  const pageSize = db.prepare('PRAGMA page_size');

  const n = (row: unknown) => Number((row as { n: number }).n);
  const grouped = (rows: unknown[], label: string): Sample[] =>
    (rows as Array<{ k: string; n: number }>).map((r) => [{ [label]: String(r.k) }, Number(r.n)]);

  app.get('/metrics', async (request, reply) => {
    if (request.headers['x-forwarded-for'] !== undefined) {
      return reply.code(404).send({ error: 'not found' });
    }
    const now = Date.now();
    const dbBytes =
      Number((pageCount.get() as { page_count: number }).page_count) *
      Number((pageSize.get() as { page_size: number }).page_size);

    const body = render([
      {
        name: 'universalsettings_build_info',
        help: 'Server version and protocol, always 1.',
        samples: [[{ version: SERVER_VERSION, protocol: String(PROTOCOL_VERSION) }, 1]],
      },
      { name: 'universalsettings_players', help: 'Players that ever logged in.', samples: [[{}, n(countPlayers.get())]] },
      {
        name: 'universalsettings_players_active',
        help: 'Players that logged in within the window.',
        samples: ACTIVE_WINDOWS.map(([window, ms]) => [{ window }, n(countActive.get(now - ms))]),
      },
      {
        name: 'universalsettings_players_new',
        help: 'Players whose first login was within the window.',
        samples: ACTIVE_WINDOWS.map(([window, ms]) => [{ window }, n(countNew.get(now - ms))]),
      },
      {
        name: 'universalsettings_players_by_servers_scope',
        help: 'Players per server list sync mode.',
        samples: grouped(byScope.all(), 'scope'),
      },
      { name: 'universalsettings_profiles', help: 'Stored profiles.', samples: [[{}, n(countProfiles.get())]] },
      {
        name: 'universalsettings_profiles_by_game_version',
        help: 'Profiles by the Minecraft version that last uploaded them.',
        samples: grouped(byGameVersion.all(), 'game_version'),
      },
      { name: 'universalsettings_db_size_bytes', help: 'SQLite main file size, WAL excluded.', samples: [[{}, dbBytes]] },
      {
        name: 'universalsettings_process_resident_memory_bytes',
        help: 'Resident memory of the node process.',
        samples: [[{}, process.memoryUsage.rss()]],
      },
      {
        name: 'universalsettings_process_uptime_seconds',
        help: 'Seconds since this instance started.',
        samples: [[{}, Math.round(process.uptime())]],
      },
    ]);
    return reply.type('text/plain; version=0.0.4').send(body);
  });
}
