package nl.whitemcwizard.universalsettings.auth;

import java.io.IOException;

/**
 * The session handshake couldn't finish for a reason that may pass (a sync
 * server or Mojang outage), as opposed to the session being rejected. Callers
 * treat it like being offline: use local copies and retry.
 */
public class TransientAuthException extends IOException {

    public TransientAuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
