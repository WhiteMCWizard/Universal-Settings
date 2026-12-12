import { randomBytes, randomUUID } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import type { Db } from './db.js';
import { hasJoined } from './mojang.js';

const CHALLENGE_TTL_MS = 60_000;
const TOKEN_TTL_MS = 24 * 60 * 60 * 1000;

interface Challenge {
  uuid: string;
  username: string;
  serverId: string;
  expiresAt: number;
}

const challenges = new Map<string, Challenge>();

function purgeExpired() {
  const now = Date.now();
  for (const [id, challenge] of challenges) {
    if (challenge.expiresAt < now) {
      challenges.delete(id);
    }
  }
}

export interface AuthOptions {
  authDisabled: boolean;
}

export function registerAuthRoutes(app: FastifyInstance, db: Db, opts: AuthOptions) {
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
      purgeExpired();
      const { uuid, username } = request.body as { uuid: string; username: string };
      request.player = uuid;
      const challengeId = randomUUID();
      const serverId = randomBytes(20).toString('hex');
      challenges.set(challengeId, {
        uuid,
        username,
        serverId,
        expiresAt: Date.now() + CHALLENGE_TTL_MS,
      });
      return { challengeId, serverId };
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
      purgeExpired();
      const { challengeId } = request.body as { challengeId: string };
      const challenge = challenges.get(challengeId);
      challenges.delete(challengeId);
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
          return reply.code(401).send({ error: 'session verification failed' });
        }
      }

      const now = Date.now();
      if (!db.prepare('SELECT 1 FROM players WHERE uuid = ?').get(challenge.uuid)) {
        request.log.info({ event: 'player.created', player: challenge.uuid }, 'new player');
      }
      db.prepare(
        `INSERT INTO players (uuid, name, created_at, last_seen_at) VALUES (?, ?, ?, ?)
         ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, last_seen_at = excluded.last_seen_at`,
      ).run(challenge.uuid, challenge.username, now, now);

      const token = app.jwt.sign({ sub: challenge.uuid }, { expiresIn: '24h' });
      return { token, expiresAt: now + TOKEN_TTL_MS };
    },
  );
}
