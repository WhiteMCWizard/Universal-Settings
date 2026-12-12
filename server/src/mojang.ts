const SESSION_SERVER = 'https://sessionserver.mojang.com/session/minecraft/hasJoined';

export interface HasJoinedResult {
  /** The player's dashless UUID, or null when Mojang didn't confirm the join. */
  id: string | null;
  /** Mojang's http status (204 = no matching join), or 0 when the request itself failed. */
  status: number;
}

/**
 * Asks Mojang whether `username` recently called joinServer with `serverId`.
 * Mojang responds 204 with no body when there was no matching join; anything
 * else non-200 means their side is having a moment, which is worth telling apart
 * in the logs.
 */
export async function hasJoined(username: string, serverId: string): Promise<HasJoinedResult> {
  const url = `${SESSION_SERVER}?username=${encodeURIComponent(username)}&serverId=${encodeURIComponent(serverId)}`;
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(10_000) });
    if (res.status !== 200) {
      return { id: null, status: res.status };
    }
    const body = (await res.json()) as { id?: string };
    return { id: body.id?.toLowerCase() ?? null, status: 200 };
  } catch {
    // network error, timeout, or a 200 with a body that isn't json: all "mojang is down"
    return { id: null, status: 0 };
  }
}
