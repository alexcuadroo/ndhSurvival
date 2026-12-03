package dev.ndh.survival.modules.tpa.service;

import dev.ndh.survival.modules.tpa.model.TpaRequest;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Almacén en memoria de solicitudes TPA agrupadas por jugador destino.
 * Todo el acceso se realiza desde el hilo principal.
 */
public final class TpaRequestManager {

    private final Map<UUID, List<TpaRequest>> incoming = new HashMap<>();

    /**
     * Añade una solicitud.
     *
     * @param request solicitud a registrar
     */
    public void add(TpaRequest request) {
        incoming.computeIfAbsent(request.targetId(), ignored -> new ArrayList<>()).add(request);
    }

    /**
     * Busca la solicitud entrante más reciente para un jugador.
     *
     * @param targetId    jugador que debe responder
     * @param requesterId solicitante concreto, o {@code null} para aceptar la más reciente
     * @return la solicitud encontrada
     */
    public Optional<TpaRequest> findIncoming(UUID targetId, @Nullable UUID requesterId) {
        List<TpaRequest> requests = incoming.get(targetId);
        if (requests == null || requests.isEmpty()) {
            return Optional.empty();
        }
        for (int index = requests.size() - 1; index >= 0; index--) {
            TpaRequest request = requests.get(index);
            if (requesterId == null || request.requesterId().equals(requesterId)) {
                return Optional.of(request);
            }
        }
        return Optional.empty();
    }

    /**
     * Busca la solicitud saliente más reciente de un jugador.
     *
     * @param requesterId solicitante
     * @param targetName  nombre del destino, o {@code null} para la más reciente
     * @return la solicitud encontrada
     */
    public Optional<TpaRequest> findOutgoing(UUID requesterId, @Nullable String targetName) {
        TpaRequest found = null;
        for (List<TpaRequest> requests : incoming.values()) {
            for (TpaRequest request : requests) {
                if (!request.requesterId().equals(requesterId)) {
                    continue;
                }
                if (targetName != null && !request.targetName().equalsIgnoreCase(targetName)) {
                    continue;
                }
                if (found == null || request.createdAtMillis() >= found.createdAtMillis()) {
                    found = request;
                }
            }
        }
        return Optional.ofNullable(found);
    }

    /**
     * @param requesterId solicitante
     * @param targetId    destino
     * @return {@code true} si ya existe cualquier solicitud entre ambos
     */
    public boolean hasPending(UUID requesterId, UUID targetId) {
        List<TpaRequest> requests = incoming.get(targetId);
        if (requests == null) {
            return false;
        }
        for (TpaRequest request : requests) {
            if (request.requesterId().equals(requesterId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param targetId jugador destino
     * @return número de solicitudes pendientes
     */
    public int incomingCount(UUID targetId) {
        List<TpaRequest> requests = incoming.get(targetId);
        return requests == null ? 0 : requests.size();
    }

    /**
     * @param targetId jugador destino
     * @return copia de las solicitudes entrantes
     */
    public List<TpaRequest> incoming(UUID targetId) {
        List<TpaRequest> requests = incoming.get(targetId);
        return requests == null ? List.of() : List.copyOf(requests);
    }

    /**
     * @param requesterId solicitante
     * @return copia de todas las solicitudes salientes
     */
    public List<TpaRequest> outgoing(UUID requesterId) {
        List<TpaRequest> result = new ArrayList<>();
        for (List<TpaRequest> requests : incoming.values()) {
            for (TpaRequest request : requests) {
                if (request.requesterId().equals(requesterId)) {
                    result.add(request);
                }
            }
        }
        return List.copyOf(result);
    }

    /**
     * Elimina una solicitud concreta.
     *
     * @param request solicitud a eliminar
     * @return {@code true} si existía
     */
    public boolean remove(TpaRequest request) {
        List<TpaRequest> requests = incoming.get(request.targetId());
        if (requests == null) {
            return false;
        }
        boolean removed = requests.remove(request);
        if (requests.isEmpty()) {
            incoming.remove(request.targetId());
        }
        return removed;
    }

    /**
     * Elimina todas las solicitudes entrantes de un jugador.
     *
     * @param targetId jugador destino
     * @return solicitudes eliminadas
     */
    public List<TpaRequest> removeIncoming(UUID targetId) {
        List<TpaRequest> requests = incoming.remove(targetId);
        return requests == null ? List.of() : List.copyOf(requests);
    }

    /**
     * Elimina todas las solicitudes salientes de un jugador.
     *
     * @param requesterId solicitante
     * @return solicitudes eliminadas
     */
    public List<TpaRequest> removeOutgoing(UUID requesterId) {
        List<TpaRequest> removed = new ArrayList<>();
        Iterator<Map.Entry<UUID, List<TpaRequest>>> iterator = incoming.entrySet().iterator();
        while (iterator.hasNext()) {
            List<TpaRequest> requests = iterator.next().getValue();
            Iterator<TpaRequest> requestIterator = requests.iterator();
            while (requestIterator.hasNext()) {
                TpaRequest request = requestIterator.next();
                if (request.requesterId().equals(requesterId)) {
                    removed.add(request);
                    requestIterator.remove();
                }
            }
            if (requests.isEmpty()) {
                iterator.remove();
            }
        }
        return List.copyOf(removed);
    }

    /**
     * Elimina las solicitudes caducadas.
     *
     * @param timeoutMillis duración máxima; {@code <= 0} desactiva la caducidad
     * @param now           instante actual en milisegundos
     * @return solicitudes caducadas
     */
    public List<TpaRequest> removeExpired(long timeoutMillis, long now) {
        if (timeoutMillis <= 0) {
            return List.of();
        }
        List<TpaRequest> removed = new ArrayList<>();
        Iterator<Map.Entry<UUID, List<TpaRequest>>> iterator = incoming.entrySet().iterator();
        while (iterator.hasNext()) {
            List<TpaRequest> requests = iterator.next().getValue();
            Iterator<TpaRequest> requestIterator = requests.iterator();
            while (requestIterator.hasNext()) {
                TpaRequest request = requestIterator.next();
                if (request.isExpired(timeoutMillis, now)) {
                    removed.add(request);
                    requestIterator.remove();
                }
            }
            if (requests.isEmpty()) {
                iterator.remove();
            }
        }
        return List.copyOf(removed);
    }

    /** Elimina todas las solicitudes. */
    public void clear() {
        incoming.clear();
    }
}
