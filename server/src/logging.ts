import type { FastifyInstance, FastifyRequest } from 'fastify';

declare module 'fastify' {
  interface FastifyRequest {
    /** Player this request acts for, when the route itself doesn't carry :uuid (e.g. /auth/*). */
    player: string | null;
  }
}

/** Routes that would just drown the interesting lines (docker healthcheck every few secs, metrics scrapes). */
const QUIET_ROUTES = new Set(['/health', '/metrics']);

// The mod sends `UniversalSettings/<modVersion> (<loader>; <mcVersion>)`, e.g.
// `UniversalSettings/0.2.0 (fabric; 26.4)` (common/.../net/ClientInfo.java).
const USER_AGENT_PATTERN = /^UniversalSettings\/(\S+) \(([a-z]+); ([^)]+)\)/;

export interface ClientInfo {
  modVersion: string;
  loader?: string;
  mcVersion?: string;
}

/**
 * Before the User-Agent, 0.1.1 and 0.2.0 already stamped
 * X-Universal-Settings-Mod-Version on everything except the auth handshake, so
 * those installs still show up with their mod version (just no loader).
 */
export function parseClient(headers: Record<string, string | string[] | undefined>): ClientInfo | null {
  const userAgent = headers['user-agent'];
  const match = typeof userAgent === 'string' ? USER_AGENT_PATTERN.exec(userAgent) : null;
  if (match) {
    return { modVersion: match[1], loader: match[2], mcVersion: match[3] };
  }
  const legacy = headers['x-universal-settings-mod-version'];
  return typeof legacy === 'string' && legacy.length > 0 ? { modVersion: legacy.slice(0, 64) } : null;
}

function playerOf(request: FastifyRequest): string | null {
  const params = request.params as { uuid?: string } | undefined;
  return request.player ?? params?.uuid ?? null;
}

/**
 * One log line per request instead of fastify's two, with the stuff you actually
 * wanna filter or count by: the route pattern (so the uuid in the url doesn't make
 * every line unique), the player, and which mod/loader/mc version they're on.
 */
export function registerRequestLogging(app: FastifyInstance): void {
  app.decorateRequest('player', null);

  app.addHook('onResponse', async (request, reply) => {
    const route = request.routeOptions.url ?? 'unmatched';
    if (QUIET_ROUTES.has(route)) {
      return;
    }
    const status = reply.statusCode;
    const client = parseClient(request.headers);
    const query = request.query as { gameVersion?: string } | undefined;
    const fields = {
      method: request.method,
      route,
      status,
      ms: Math.round(reply.elapsedTime * 10) / 10,
      ip: request.ip,
      player: playerOf(request),
      client: client ? 'mod' : 'unknown',
      mod_version: client?.modVersion,
      loader: client?.loader,
      mc_version: client?.mcVersion ?? query?.gameVersion,
    };
    const msg = `${request.method} ${route} ${status}`;
    if (status >= 500) {
      request.log.error(fields, msg);
    } else {
      request.log.info(fields, msg);
    }
  });
}
