package dev.ndh.survival.modules.creeperask.session;

import dev.ndh.survival.modules.creeperask.gui.AskInventoryHolder;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

public final class SessionManager {
    private final Map<UUID, CreeperSession> sessionsByPlayer = new HashMap<>();
    private final Set<UUID> pendingCreepers = new HashSet<>();
    private final NamespacedKey acceptedCreeperKey;

    public SessionManager(JavaPlugin plugin) {
        this.acceptedCreeperKey = new NamespacedKey(plugin, "accepted_creeper");
    }

    public boolean canAsk(Player player, Creeper creeper) {
        return !this.sessionsByPlayer.containsKey(player.getUniqueId())
                && !this.pendingCreepers.contains(creeper.getUniqueId())
                && !creeper.getPersistentDataContainer().has(this.acceptedCreeperKey, PersistentDataType.BYTE);
    }

    public void start(Player player, Creeper creeper) {
        CreeperSession session = new CreeperSession(player.getUniqueId(), creeper.getUniqueId(),
                creeper.hasAI(), System.currentTimeMillis());
        this.sessionsByPlayer.put(player.getUniqueId(), session);
        this.pendingCreepers.add(creeper.getUniqueId());
        creeper.setIgnited(false);
        creeper.setTarget(null);
        creeper.setAI(false);
        creeper.setVelocity(creeper.getVelocity().zero());
    }

    /**
     * Libera las sesiones que han caducado, cuyo jugador ya no está cerca o
     * cuyo creeper ha desaparecido. Restaura la IA del creeper para que no se
     * quede congelado indefinidamente.
     *
     * @param timeoutMillis tiempo máximo de una sesión en milisegundos
     * @param maxDistance   distancia máxima jugador-creeper; {@code <= 0} la desactiva
     */
    public void expireSessions(long timeoutMillis, double maxDistance) {
        long now = System.currentTimeMillis();
        double maxDistanceSquared = maxDistance > 0 ? maxDistance * maxDistance : -1;

        Iterator<Map.Entry<UUID, CreeperSession>> iterator = this.sessionsByPlayer.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, CreeperSession> entry = iterator.next();
            CreeperSession session = entry.getValue();
            Player player = Bukkit.getPlayer(session.playerId());
            Entity entity = Bukkit.getEntity(session.creeperId());
            Creeper creeper = entity instanceof Creeper value && value.isValid() ? value : null;

            boolean expired = timeoutMillis > 0 && now - session.startedAtMillis() >= timeoutMillis;
            boolean playerGone = player == null || !player.isOnline();
            boolean creeperGone = creeper == null;
            boolean tooFar = !playerGone && !creeperGone && maxDistanceSquared >= 0
                    && (!player.getWorld().equals(creeper.getWorld())
                    || player.getLocation().distanceSquared(creeper.getLocation()) > maxDistanceSquared);

            if (!expired && !playerGone && !creeperGone && !tooFar) {
                continue;
            }

            iterator.remove();
            this.pendingCreepers.remove(session.creeperId());
            if (creeper != null) {
                restoreCreeper(creeper, session);
            }
            if (!playerGone && player.getOpenInventory().getTopInventory().getHolder() instanceof AskInventoryHolder) {
                player.closeInventory();
            }
        }
    }

    public boolean isPending(Creeper creeper) {
        return this.pendingCreepers.contains(creeper.getUniqueId());
    }

    public boolean hasSession(UUID playerId) {
        return this.sessionsByPlayer.containsKey(playerId);
    }

    public void accept(Player player) {
        CreeperSession session = this.removeSession(player.getUniqueId());
        if (session != null) {
            this.findCreeper(session.creeperId()).ifPresent((creeper) -> {
                creeper.getPersistentDataContainer().set(this.acceptedCreeperKey, PersistentDataType.BYTE, (byte) 1);
                this.restoreCreeper(creeper, session);
            });
        }
    }

    public boolean deny(Player player) {
        CreeperSession session = this.removeSession(player.getUniqueId());
        if (session == null) {
            return false;
        } else {
            this.findCreeper(session.creeperId()).ifPresent((creeper) -> {
                creeper.getWorld().spawnParticle(Particle.FIREWORK, creeper.getLocation().add(0.0, 1.0, 0.0), 35, 0.45,
                        0.55, 0.45, 0.03);
                creeper.remove();
            });
            return true;
        }
    }

    public void releaseAll() {
        Collection<CreeperSession> sessions = Set.copyOf(this.sessionsByPlayer.values());
        this.sessionsByPlayer.clear();
        this.pendingCreepers.clear();

        for (CreeperSession session : sessions) {
            Player player = Bukkit.getPlayer(session.playerId());
            if (player != null) {
                player.closeInventory();
            }

            this.findCreeper(session.creeperId()).ifPresent(creeper -> this.restoreCreeper(creeper, session));
        }
    }

    private @Nullable CreeperSession removeSession(UUID playerId) {
        CreeperSession session = this.sessionsByPlayer.remove(playerId);
        if (session != null) {
            this.pendingCreepers.remove(session.creeperId());
        }

        return session;
    }

    private Optional<Creeper> findCreeper(UUID id) {
        Entity entity = Bukkit.getEntity(id);
        if (entity instanceof Creeper creeper && creeper.isValid()) {
            return Optional.of(creeper);
        }

        return Optional.empty();
    }

    private void restoreCreeper(Creeper creeper, CreeperSession session) {
        creeper.setIgnited(false);
        creeper.setAI(session.creeperAiEnabled());
    }
}
