import Fastify from 'fastify';
import fastifyJwt from '@fastify/jwt';
import fastifyRateLimit from '@fastify/rate-limit';
import { openDb } from './db.js';
import { registerAuthRoutes } from './auth.js';
import { registerProfileRoutes } from './routes/profiles.js';
import { registerRequestLogging } from './logging.js';
import { registerMetricsRoute } from './metrics.js';
import { SERVER_VERSION, PROTOCOL_VERSION } from './version.js';

export interface AppOptions {
  dbPath?: string;
  jwtSecret?: string;
  authDisabled?: boolean;
  logger?: boolean;
  rateLimit?: boolean;
}

export async function buildApp(opts: AppOptions = {}) {
  const app = Fastify({
    logger: opts.logger ? { level: process.env.LOG_LEVEL ?? 'info' } : false,
    // registerRequestLogging() writes one useful line per request instead.
    disableRequestLogging: true,
    // Options (~256 KB) + base64 servers.dat (~683 KB) with headroom.
    bodyLimit: 1_500_000,
    // Exactly one hop: Caddy, which overwrites X-Forwarded-For with the real client
    // ip (CF-Connecting-IP, only trusted from Cloudflare). Trusting the whole chain
    // would let anyone pick their own ip by sending the header themselves.
    trustProxy: 1,
  });

  const db = openDb(opts.dbPath ?? process.env.DB_PATH ?? './data/universalsettings.db');

  await app.register(fastifyJwt, {
    secret: opts.jwtSecret ?? process.env.JWT_SECRET ?? 'dev-secret-do-not-use-in-production',
  });
  if (opts.rateLimit ?? true) {
    await app.register(fastifyRateLimit, {
      max: 120,
      timeWindow: '1 minute',
    });
  }

  registerRequestLogging(app);
  registerAuthRoutes(app, db, {
    authDisabled: opts.authDisabled ?? process.env.AUTH_DISABLED === 'true',
  });
  registerProfileRoutes(app, db);
  registerMetricsRoute(app, db);

  app.get('/health', async () => ({ ok: true }));

  // Unauthenticated: lets a client detect a server too old for its protocol.
  app.get('/version', async () => ({ version: SERVER_VERSION, protocol: PROTOCOL_VERSION }));

  app.addHook('onClose', async () => {
    db.close();
  });

  return app;
}
