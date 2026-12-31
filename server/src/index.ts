import { mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import { buildApp } from './app.js';

const isProduction = process.env.NODE_ENV === 'production';

if (isProduction && !process.env.JWT_SECRET) {
  console.error('Refusing to start: JWT_SECRET must be set in production.');
  process.exit(1);
}

const dbPath = process.env.DB_PATH ?? './data/universalsettings.db';
mkdirSync(dirname(dbPath), { recursive: true });

const app = await buildApp({ dbPath, logger: true });
const port = Number(process.env.PORT ?? 8080);
await app.listen({ port, host: '0.0.0.0' });

// Allowed in production, since it's the only way cracked/offline players can use
// a self-hosted server. Never quietly, though.
if (process.env.AUTH_DISABLED === 'true') {
  app.log.warn(
    { event: 'auth.disabled' },
    'AUTH_DISABLED is on: players are not verified with Mojang, so anyone who can reach this server can read, change and delete the settings and server list of any player whose name or UUID they know',
  );
}

// Zero-downtime rollouts lean on this: close() stops accepting connections right
// away (Caddy then retries the request on the new container), lets in-flight
// requests finish, and only then closes the database.
for (const signal of ['SIGTERM', 'SIGINT'] as const) {
  process.once(signal, async () => {
    app.log.info({ signal }, 'shutting down, finishing in-flight requests');
    await app.close();
    process.exit(0);
  });
}
