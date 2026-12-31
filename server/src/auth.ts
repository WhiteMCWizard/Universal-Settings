import { randomBytes, randomUUID } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import type { Db } from './db.js';
import { hasJoined } from './mojang.js';

const CHALLENGE_TTL_MS = 60_000;
const TOKEN_TTL_MS = 24 * 60 * 60 * 1000;

interface ChallengeRow {
  uuid: string;
  username: string;
  server_id: string;
  expires_at: number;
}

export interface AuthOptions {
  authDisabled: boolean;
}

export function registerAuthRoutes(app: FastifyInstance, db: Db, opts: AuthOptions) {
  // Challenges live in the database, not in memory: during a rollout the challenge
  // and the verify can land on different containers, and both share the db.
  const purgeExpired = db.prepare('DELETE FROM auth_challenges WHERE expires_at < ?');
  const insertChallenge = db.prepare(
    'INSERT INTO auth_challenges (id, uuid, username, server_id, expires_at) VALUES (?, ?, ?, ?, ?)',
  );
  // DELETE ... RETURNING consumes it atomically, so a challenge works exactly once
  // even if two containers race for it.
  const takeChallenge = db.prepare(
    'DELETE FROM auth_challenges WHERE id = ? RETURNING uuid, username, server_id, expires_at',
  );
  const playerExists = db.prepare('SELECT 1 FROM players WHERE uuid = ?');
  const upsertPlayer = db.prepare(
    `INSERT INTO players (uuid, name, created_at, last_seen_at) VALUES (?, ?, ?, ?)
     ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, last_seen_at = excluded.last_seen_at`,
  );

  const authRateLimit = {
    rateLimit: { max: 10, timeWindow: '1 minute' },
  };

  app.post(
    '/auth/challenge',
    {
      config: authRateLimit,
      schema: {
        body: {
          type: 'object',
          required: ['uuid', 'username'],
          properties: {
            uuid: { type: 'string', pattern: '^[0-9a-f]{32}$' },
            username: { type: 'string', minLength: 1, maxLength: 16 },
          },
        },
      },
    },
    async (request) => {
      const now = Date.now();
      purgeExpired.run(now);
      const { uuid, username } = request.body as { uuid: string; username: string };
      request.player = uuid;
      const challengeId = randomUUID();
      const serverId = randomBytes(20).toString('hex');
      insertChallenge.run(challengeId, uuid, username, serverId, now + CHALLENGE_TTL_MS);
      // Tells the client whether to do the Mojang join at all: without a real
      // account it would fail right there and never get to /auth/verify.
      return { challengeId, serverId, sessionCheck: !opts.authDisabled };
    },
  );

  app.post(
    '/auth/verify',
    {
      config: authRateLimit,
      schema: {
        body: {
          type: 'object',
          required: ['challengeId'],
          properties: { challengeId: { type: 'string', maxLength: 64 } },
        },
      },
    },
    async (request, reply) => {
      const { challengeId } = request.body as { challengeId: string };
      const row = takeChallenge.get(challengeId) as ChallengeRow | undefined;
      const challenge =
        row && row.expires_at >= Date.now()
          ? { uuid: row.uuid, username: row.username, serverId: row.server_id }
          : undefined;
      if (!challenge) {
        request.log.warn({ event: 'auth.failed', reason: 'unknown_challenge' }, 'auth failed: unknown or expired challenge');
        return reply.code(401).send({ error: 'unknown or expired challenge' });
      }

      request.player = challenge.uuid;

      if (!opts.authDisabled) {
        const joined = await hasJoined(challenge.username, challenge.serverId);
        if (joined.id !== challenge.uuid) {
          // 204 is a normal "you didn't join" (offline/cracked/slow client); anything
          // else means mojang itself is down or rate limiting us.
          const reason = joined.status === 204 ? 'not_joined' : joined.status === 200 ? 'uuid_mismatch' : 'mojang_unavailable';
          request.log.warn(
            { event: 'auth.failed', reason, mojang_status: joined.status, player: challenge.uuid },
            `auth failed: ${reason}`,
          );
          // A Mojang outage says nothing about the session: answer 503 so clients
          // retry instead of treating it as a rejected session.
          if (reason === 'mojang_unavailable') {
            return reply.code(503).send({ error: 'session server unavailable' });
          }
          return reply.code(401).send({ error: 'session verification failed' });
        }
      }

      const now = Date.now();
      const isNew = !playerExists.get(challenge.uuid);
      upsertPlayer.run(challenge.uuid, challenge.username, now, now);
      if (isNew) {
        request.log.info({ event: 'player.created', player: challenge.uuid }, 'new player');
      }

      const token = app.jwt.sign({ sub: challenge.uuid }, { expiresIn: '24h' });
      return { token, expiresAt: now + TOKEN_TTL_MS };
    },
  );
}
