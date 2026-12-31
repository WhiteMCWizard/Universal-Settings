import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { FastifyInstance } from 'fastify';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const UUID = 'c'.repeat(32);

let dir: string;
let oldApp: FastifyInstance;
let newApp: FastifyInstance;

// Two instances on one database file: what a rollout looks like for those few seconds.
// Each gets its own fresh copy of the modules, like two separate processes would,
// so nothing kept in module memory can paper over the gap.
beforeEach(async () => {
  dir = mkdtempSync(join(tmpdir(), 'us-auth-'));
  const opts = { dbPath: join(dir, 'test.db'), jwtSecret: 'test-secret', authDisabled: true, rateLimit: false };
  vi.resetModules();
  oldApp = await (await import('../src/app.js')).buildApp(opts);
  vi.resetModules();
  newApp = await (await import('../src/app.js')).buildApp(opts);
  await Promise.all([oldApp.ready(), newApp.ready()]);
});

afterEach(async () => {
  await Promise.all([oldApp.close(), newApp.close()]);
  rmSync(dir, { recursive: true, force: true });
});

async function challenge(app: FastifyInstance): Promise<string> {
  const res = await app.inject({ method: 'POST', url: '/auth/challenge', payload: { uuid: UUID, username: 'Roller' } });
  expect(res.statusCode).toBe(200);
  return res.json().challengeId;
}

function verify(app: FastifyInstance, challengeId: string) {
  return app.inject({ method: 'POST', url: '/auth/verify', payload: { challengeId } });
}

describe('auth during a rollout', () => {
  it('verifies on the new container a challenge the old one handed out', async () => {
    const res = await verify(newApp, await challenge(oldApp));
    expect(res.statusCode).toBe(200);
    expect(res.json().token).toBeTypeOf('string');
  });

  it('still lets every challenge be used only once', async () => {
    const id = await challenge(oldApp);
    expect((await verify(newApp, id)).statusCode).toBe(200);
    expect((await verify(oldApp, id)).statusCode).toBe(401);
    expect((await verify(newApp, id)).statusCode).toBe(401);
  });

  it('rejects unknown challenges', async () => {
    expect((await verify(newApp, 'not-a-challenge')).statusCode).toBe(401);
  });
});

describe('telling the client whether to join', () => {
  it.each([true, false])('authDisabled: %s', async (authDisabled) => {
    const app = await (await import('../src/app.js')).buildApp({
      dbPath: join(dir, 'flag.db'), jwtSecret: 'test-secret', authDisabled, rateLimit: false,
    });
    const res = await app.inject({ method: 'POST', url: '/auth/challenge', payload: { uuid: UUID, username: 'Cracked' } });
    expect(res.json().sessionCheck).toBe(!authDisabled);
    await app.close();
  });
});

describe('mojang session check', () => {
  let app: FastifyInstance;

  beforeEach(async () => {
    vi.resetModules();
    app = await (await import('../src/app.js')).buildApp({
      dbPath: join(dir, 'mojang.db'), jwtSecret: 'test-secret', authDisabled: false, rateLimit: false,
    });
    await app.ready();
  });

  afterEach(async () => {
    vi.unstubAllGlobals();
    await app.close();
  });

  function mojangAnswers(response: () => Promise<Response>) {
    vi.stubGlobal('fetch', vi.fn(response));
  }

  it('rejects a session mojang has no join for', async () => {
    mojangAnswers(async () => new Response(null, { status: 204 }));
    expect((await verify(app, await challenge(app))).statusCode).toBe(401);
  });

  it('answers 503 when mojang is down, so clients retry', async () => {
    mojangAnswers(async () => new Response('', { status: 503 }));
    expect((await verify(app, await challenge(app))).statusCode).toBe(503);
    mojangAnswers(async () => {
      throw new TypeError('fetch failed');
    });
    expect((await verify(app, await challenge(app))).statusCode).toBe(503);
  });

  it('issues a token when mojang confirms the join', async () => {
    mojangAnswers(async () => Response.json({ id: UUID }));
    expect((await verify(app, await challenge(app))).statusCode).toBe(200);
  });
});
