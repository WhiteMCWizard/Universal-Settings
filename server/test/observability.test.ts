import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { FastifyInstance } from 'fastify';
import { buildApp } from '../src/app.js';
import { parseClient } from '../src/logging.js';

let app: FastifyInstance;

beforeEach(async () => {
  app = await buildApp({ dbPath: ':memory:', jwtSecret: 'test-secret', authDisabled: true, rateLimit: false });
  await app.ready();
});

afterEach(async () => {
  await app.close();
});

async function login(uuid: string): Promise<string> {
  const challenge = await app.inject({ method: 'POST', url: '/auth/challenge', payload: { uuid, username: 'Tester' } });
  const verify = await app.inject({
    method: 'POST',
    url: '/auth/verify',
    payload: { challengeId: challenge.json().challengeId },
  });
  return verify.json().token;
}

function sample(body: string, series: string): number {
  const line = body.split('\n').find((l) => l.startsWith(series + ' '));
  if (!line) throw new Error(`no ${series} in:\n${body}`);
  return Number(line.slice(series.length + 1));
}

describe('parseClient', () => {
  const ua = (userAgent?: string) => parseClient({ 'user-agent': userAgent });

  it('reads mod version, loader and mc version from the user agent', () => {
    expect(ua('UniversalSettings/0.2.0 (fabric; 26.4)')).toEqual({
      modVersion: '0.2.0',
      loader: 'fabric',
      mcVersion: '26.4',
    });
    expect(ua('UniversalSettings/0.3.0-beta.1 (forge; 1.20.1)')?.mcVersion).toBe('1.20.1');
  });

  it('falls back to the mod-version header older releases send', () => {
    expect(
      parseClient({ 'user-agent': 'Java-http-client/25', 'x-universal-settings-mod-version': '0.2.0' }),
    ).toEqual({ modVersion: '0.2.0' });
  });

  it('returns null for anything else', () => {
    expect(ua(undefined)).toBeNull();
    expect(ua('Java-http-client/25')).toBeNull();
    expect(ua('curl/8.0')).toBeNull();
  });
});

describe('metrics', () => {
  it('counts players, active players and profiles', async () => {
    const token = await login('a'.repeat(32));
    await login('b'.repeat(32));
    await app.inject({
      method: 'PUT',
      url: `/players/${'a'.repeat(32)}/profiles/main`,
      headers: { authorization: `Bearer ${token}` },
      payload: { options: { fov: '90' }, gameVersion: '26.4' },
    });

    const res = await app.inject({ method: 'GET', url: '/metrics' });
    expect(res.statusCode).toBe(200);
    expect(res.headers['content-type']).toContain('text/plain');
    expect(sample(res.body, 'universalsettings_players')).toBe(2);
    expect(sample(res.body, 'universalsettings_players_active{window="24h"}')).toBe(2);
    expect(sample(res.body, 'universalsettings_players_new{window="30d"}')).toBe(2);
    expect(sample(res.body, 'universalsettings_profiles')).toBe(1);
    expect(sample(res.body, 'universalsettings_profiles_by_game_version{game_version="26.4"}')).toBe(1);
    expect(res.body).toMatch(/^universalsettings_build_info\{version="[^"]+",protocol="3"\} 1$/m);
  });

  it('hides from anything that came through the reverse proxy', async () => {
    const res = await app.inject({ method: 'GET', url: '/metrics', headers: { 'x-forwarded-for': '1.2.3.4' } });
    expect(res.statusCode).toBe(404);
  });
});
