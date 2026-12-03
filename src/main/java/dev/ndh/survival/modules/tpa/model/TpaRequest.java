package dev.ndh.survival.modules.tpa.model;

import java.util.UUID;

/**
 * Solicitud de teletransporte entre dos jugadores.
 *
 * @param requesterId      UUID del jugador que inició la solicitud
 * @param requesterName    nombre del jugador que inició la solicitud
 * @param targetId         UUID del jugador que debe responder
 * @param targetName       nombre del jugador que debe responder
 * @param type             dirección del teletransporte
 * @param createdAtMillis  instante de creación en milisegundos
 */
public record TpaRequest(UUID requesterId, String requesterName, UUID targetId, String targetName,
                         TpaType type, long createdAtMillis) {

    /**
     * @param timeoutMillis duración máxima; {@code <= 0} desactiva la caducidad
     * @param now           instante actual en milisegundos
     * @return {@code true} si la solicitud ha caducado
     */
    public boolean isExpired(long timeoutMillis, long now) {
        return timeoutMillis > 0 && now - createdAtMillis >= timeoutMillis;
    }
}
