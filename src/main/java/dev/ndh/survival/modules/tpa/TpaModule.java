package dev.ndh.survival.modules.tpa;

import dev.ndh.survival.NdhSurvivalPlugin;
import dev.ndh.survival.core.module.SurvivalModule;
import dev.ndh.survival.modules.tpa.command.TpaQuiSubCommand;
import dev.ndh.survival.modules.tpa.command.TpaSubCommand;
import dev.ndh.survival.modules.tpa.listener.TpaListener;
import dev.ndh.survival.modules.tpa.model.TpaRequest;
import dev.ndh.survival.modules.tpa.model.TpaType;
import dev.ndh.survival.modules.tpa.service.TpaRequestManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Módulo TPA: solicitudes de teletransporte entre jugadores con aceptación,
 * rechazo, cooldown, warmup y lista de ignorados.
 */
public final class TpaModule implements SurvivalModule {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final String PERM_USE = "ndh.tpa.use";
    private static final String PERM_USE_HERE = "ndh.tpaqui.use";
    private static final String PERM_BYPASS_COOLDOWN = "ndh.tpa.bypass.cooldown";
    private static final String PERM_BYPASS_WARMUP = "ndh.tpa.bypass.warmup";
    private static final String PERM_ADMIN = "ndh.admin";

    private final NdhSurvivalPlugin plugin;
    private final TpaRequestManager requests = new TpaRequestManager();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Set<UUID>> ignored = new HashMap<>();
    private final Map<UUID, WarmupSession> warmups = new HashMap<>();

    private @Nullable TpaConfig config;
    private @Nullable TpaListener listener;
    private @Nullable BukkitTask cleanupTask;
    private boolean enabled;

    public TpaModule(NdhSurvivalPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "tpa";
    }

    @Override
    public String getDisplayName() {
        return "Solicitudes TPA";
    }

    @Override
    public String getDescription() {
        return "Solicitudes de teletransporte con aceptación, cooldown y warmup.";
    }

    @Override
    public void onEnable() {
        plugin.getCommandRouter().registerSubCommand(new TpaSubCommand(this));
        plugin.getCommandRouter().registerSubCommand(new TpaQuiSubCommand(this));
        onReload();
    }

    @Override
    public void onReload() {
        TpaConfig newConfig = new TpaConfig(plugin.getConfig().getConfigurationSection("tpa"));
        this.config = newConfig;
        if (!newConfig.isEnabled()) {
            stopRuntime();
            this.enabled = false;
            return;
        }

        this.enabled = true;
        if (listener == null) {
            TpaListener newListener = new TpaListener(this);
            this.listener = newListener;
            plugin.getServer().getPluginManager().registerEvents(newListener, plugin);
        }
        if (cleanupTask == null) {
            this.cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::cleanupRequests, 100L, 100L);
        }
    }

    @Override
    public void onDisable() {
        stopRuntime();
        this.enabled = false;
    }

    @Override
    public boolean isEnabled() {
        TpaConfig current = this.config;
        return enabled && current != null && current.isEnabled();
    }

    public @Nullable TpaConfig getConfig() {
        return config;
    }

    private void stopRuntime() {
        BukkitTask task = this.cleanupTask;
        if (task != null) {
            task.cancel();
            this.cleanupTask = null;
        }
        TpaListener currentListener = this.listener;
        if (currentListener != null) {
            org.bukkit.event.HandlerList.unregisterAll(currentListener);
            this.listener = null;
        }
        cancelAllWarmups();
        requests.clear();
        cooldowns.clear();
    }

    public void sendPlayerOnly(CommandSender sender) {
        send(sender, "player-only", Map.of());
    }

    public void sendUsage(CommandSender sender) {
        send(sender, "usage", Map.of());
    }

    public void sendUsageHere(CommandSender sender) {
        send(sender, "usage-here", Map.of());
    }

    /**
     * Procesa una solicitud de teletransporte por nombre de jugador.
     *
     * @param requester  jugador que inicia la solicitud
     * @param targetName nombre del jugador destino
     * @param type       dirección de la solicitud
     */
    public void requestTeleport(Player requester, String targetName, TpaType type) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(requester, "module-disabled", Map.of());
            return;
        }

        String permission = type == TpaType.TO_TARGET ? PERM_USE : PERM_USE_HERE;
        if (!requester.hasPermission(permission) && !requester.hasPermission(PERM_ADMIN)) {
            send(requester, "no-permission", Map.of());
            return;
        }

        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            send(requester, "player-not-found", Map.of("player", targetName));
            return;
        }
        requestTeleport(requester, target, type);
    }

    /**
     * Procesa una solicitud de teletransporte entre dos jugadores online.
     *
     * @param requester jugador que inicia la solicitud
     * @param target    jugador destino
     * @param type      dirección de la solicitud
     */
    public void requestTeleport(Player requester, Player target, TpaType type) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(requester, "module-disabled", Map.of());
            return;
        }
        if (requester.getUniqueId().equals(target.getUniqueId())) {
            send(requester, "self", Map.of());
            return;
        }
        if (!target.isOnline()) {
            send(requester, "target-offline", Map.of());
            return;
        }
        if (isIgnored(target.getUniqueId(), requester.getUniqueId())) {
            send(requester, "ignored", Map.of());
            return;
        }
        if (warmups.containsKey(requester.getUniqueId())) {
            send(requester, "already-teleporting", Map.of());
            return;
        }
        if (requests.hasPending(requester.getUniqueId(), target.getUniqueId())) {
            send(requester, "already-sent", Map.of());
            return;
        }
        if (requests.incomingCount(target.getUniqueId()) >= config.getMaxPendingRequests()) {
            send(requester, "target-busy", Map.of());
            return;
        }

        long remaining = remainingCooldownSeconds(requester);
        if (remaining > 0 && !bypassesCooldown(requester)) {
            send(requester, "cooldown", Map.of("seconds", String.valueOf(remaining)));
            return;
        }

        TpaRequest request = new TpaRequest(requester.getUniqueId(), requester.getName(),
                target.getUniqueId(), target.getName(), type, System.currentTimeMillis());
        requests.add(request);
        if (!bypassesCooldown(requester)) {
            cooldowns.put(requester.getUniqueId(), System.currentTimeMillis());
        }

        String sentKey = type.isToTarget() ? "request-sent" : "request-sent-here";
        send(requester, sentKey, Map.of("target", target.getName()));

        String receivedKey = type.isToTarget() ? "request-received" : "request-received-here";
        send(target, receivedKey, Map.of("sender", requester.getName()));
        send(target, "accept-hint", Map.of("sender", requester.getName()));
        sendButtons(target, requester.getName());
    }

    /**
     * Acepta la solicitud entrante más reciente o la de un jugador concreto.
     *
     * @param target        jugador que responde
     * @param requesterName nombre del solicitante, o {@code null} para la más reciente
     */
    public void accept(Player target, @Nullable String requesterName) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(target, "module-disabled", Map.of());
            return;
        }

        UUID requesterId = null;
        if (requesterName != null && !requesterName.isBlank()) {
            Player requester = Bukkit.getPlayerExact(requesterName);
            if (requester == null) {
                send(target, "player-not-found", Map.of("player", requesterName));
                return;
            }
            requesterId = requester.getUniqueId();
        }

        Optional<TpaRequest> found = requests.findIncoming(target.getUniqueId(), requesterId);
        if (found.isEmpty()) {
            send(target, "no-requests", Map.of());
            return;
        }

        TpaRequest request = found.get();
        Player requester = Bukkit.getPlayer(request.requesterId());
        if (requester == null || !requester.isOnline()) {
            requests.remove(request);
            send(target, "target-offline", Map.of());
            return;
        }

        Player mover = request.type().isToTarget() ? requester : target;
        Player destination = request.type().isToTarget() ? target : requester;
        if (warmups.containsKey(mover.getUniqueId())) {
            send(mover, "already-teleporting", Map.of());
            return;
        }

        requests.remove(request);
        send(target, "accepted-target", Map.of("sender", request.requesterName()));
        send(requester, "request-accepted", Map.of("target", request.targetName()));
        startWarmup(mover, destination);
    }

    /**
     * Rechaza la solicitud entrante más reciente o la de un jugador concreto.
     *
     * @param target        jugador que responde
     * @param requesterName nombre del solicitante, o {@code null} para la más reciente
     */
    public void deny(Player target, @Nullable String requesterName) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(target, "module-disabled", Map.of());
            return;
        }

        UUID requesterId = null;
        if (requesterName != null && !requesterName.isBlank()) {
            Player requester = Bukkit.getPlayerExact(requesterName);
            if (requester == null) {
                send(target, "player-not-found", Map.of("player", requesterName));
                return;
            }
            requesterId = requester.getUniqueId();
        }

        Optional<TpaRequest> found = requests.findIncoming(target.getUniqueId(), requesterId);
        if (found.isEmpty()) {
            send(target, "no-requests", Map.of());
            return;
        }

        TpaRequest request = found.get();
        requests.remove(request);
        send(target, "denied-target", Map.of("sender", request.requesterName()));

        Player requester = Bukkit.getPlayer(request.requesterId());
        if (requester != null && requester.isOnline()) {
            send(requester, "request-denied", Map.of("target", request.targetName()));
        }
    }

    /**
     * Cancela la solicitud saliente más reciente o la dirigida a un jugador.
     *
     * @param requester  jugador que canceló
     * @param targetName nombre del destino, o {@code null} para la más reciente
     */
    public void cancel(Player requester, @Nullable String targetName) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(requester, "module-disabled", Map.of());
            return;
        }

        Optional<TpaRequest> found = requests.findOutgoing(requester.getUniqueId(), targetName);
        if (found.isEmpty()) {
            send(requester, "no-requests", Map.of());
            return;
        }

        TpaRequest request = found.get();
        requests.remove(request);
        send(requester, "cancelled-sender", Map.of("target", request.targetName()));

        Player target = Bukkit.getPlayer(request.targetId());
        if (target != null && target.isOnline()) {
            send(target, "request-cancelled", Map.of("sender", request.requesterName()));
        }
    }

    /**
     * Añade o quita un jugador de la lista de ignorados.
     *
     * @param player     jugador que gestiona su lista
     * @param targetName nombre del jugador ignorado
     * @param ignore     {@code true} para ignorar, {@code false} para desbloquear
     */
    public void setIgnored(Player player, String targetName, boolean ignore) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(player, "module-disabled", Map.of());
            return;
        }

        OfflinePlayer target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(targetName);
        }
        if (target == null) {
            send(player, "player-not-found", Map.of("player", targetName));
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            send(player, "self", Map.of());
            return;
        }

        Set<UUID> ignoredByPlayer = ignored.computeIfAbsent(player.getUniqueId(), ignoredIds -> new HashSet<>());
        if (ignore) {
            ignoredByPlayer.add(target.getUniqueId());
            send(player, "ignore-enabled", Map.of("player", targetName));
        } else {
            ignoredByPlayer.remove(target.getUniqueId());
            send(player, "ignore-disabled", Map.of("player", targetName));
        }
    }

    /**
     * Muestra las solicitudes entrantes y salientes de un jugador.
     *
     * @param player jugador consultado
     */
    public void showStatus(Player player) {
        TpaConfig config = this.config;
        if (config == null || !config.isEnabled()) {
            send(player, "module-disabled", Map.of());
            return;
        }

        List<TpaRequest> incoming = requests.incoming(player.getUniqueId());
        List<TpaRequest> outgoing = requests.outgoing(player.getUniqueId());
        if (incoming.isEmpty() && outgoing.isEmpty()) {
            send(player, "status-none", Map.of());
            return;
        }

        if (!incoming.isEmpty()) {
            String list = incoming.stream()
                    .map(request -> request.requesterName() + " ("
                            + (request.type().isToTarget() ? "quiere venir" : "quiere que vayas")
                            + ", " + requestTimeLabel(request) + ")")
                    .collect(Collectors.joining(", "));
            send(player, "status-incoming", Map.of("list", list));
        }
        if (!outgoing.isEmpty()) {
            String list = outgoing.stream()
                    .map(request -> request.targetName() + " (" + requestTimeLabel(request) + ")")
                    .collect(Collectors.joining(", "));
            send(player, "status-outgoing", Map.of("list", list));
        }
    }

    /**
     * @param player jugador consultado
     * @return nombres de solicitantes con solicitudes entrantes
     */
    public List<String> incomingNames(Player player) {
        return requests.incoming(player.getUniqueId()).stream()
                .map(TpaRequest::requesterName)
                .distinct()
                .toList();
    }

    /**
     * @param player jugador consultado
     * @return nombres de destinos con solicitudes salientes
     */
    public List<String> outgoingNames(Player player) {
        return requests.outgoing(player.getUniqueId()).stream()
                .map(TpaRequest::targetName)
                .distinct()
                .toList();
    }

    private void startWarmup(Player mover, Player destination) {
        TpaConfig config = this.config;
        if (config == null) {
            return;
        }
        if (config.getWarmupSeconds() <= 0 || bypassesWarmup(mover)) {
            executeTeleport(mover, destination.getUniqueId());
            return;
        }

        WarmupSession session = new WarmupSession(mover.getUniqueId(), destination.getUniqueId(),
                mover.getLocation().clone(), config.getWarmupSeconds());
        warmups.put(mover.getUniqueId(), session);
        send(mover, "warmup-start", Map.of("seconds", String.valueOf(config.getWarmupSeconds())));
        session.start();
    }

    private void executeTeleport(Player mover, UUID destinationId) {
        Player destination = Bukkit.getPlayer(destinationId);
        if (destination == null || !destination.isOnline()) {
            send(mover, "target-offline", Map.of());
            return;
        }

        mover.sendActionBar(Component.empty());
        mover.teleportAsync(destination.getLocation()).thenAccept(success -> {
            if (!mover.isOnline()) {
                return;
            }
            send(mover, success ? "teleport-success" : "teleport-failed", Map.of());
        });
    }

    public void handleMove(PlayerMoveEvent event) {
        TpaConfig config = this.config;
        if (config == null || !config.isCancelOnMove()) {
            return;
        }
        Player player = event.getPlayer();
        WarmupSession session = warmups.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        Location to = event.getTo();
        Location initial = session.initialLocation;
        if (to == null) {
            return;
        }
        if (!to.getWorld().equals(initial.getWorld())
                || to.getBlockX() != initial.getBlockX()
                || to.getBlockY() != initial.getBlockY()
                || to.getBlockZ() != initial.getBlockZ()) {
            cancelWarmup(player, "cancelled-move");
        }
    }

    public void handleDamage(EntityDamageEvent event) {
        TpaConfig config = this.config;
        if (config == null || !config.isCancelOnDamage()) {
            return;
        }
        if (event.getEntity() instanceof Player player && warmups.containsKey(player.getUniqueId())) {
            cancelWarmup(player, "cancelled-damage");
        }
    }

    public void handleTeleport(PlayerTeleportEvent event) {
        cancelWarmup(event.getPlayer(), null);
    }

    public void handleQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        cancelWarmup(event.getPlayer(), null);
        requests.removeIncoming(uuid);
        requests.removeOutgoing(uuid);
        pruneCooldowns();
    }

    public void handleDeath(PlayerDeathEvent event) {
        UUID uuid = event.getEntity().getUniqueId();
        cancelWarmup(event.getEntity(), null);
        requests.removeIncoming(uuid);
        requests.removeOutgoing(uuid);
    }

    private void cancelWarmup(Player player, @Nullable String messageKey) {
        WarmupSession session = warmups.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        session.cancelTask();
        player.sendActionBar(Component.empty());
        if (messageKey != null) {
            send(player, messageKey, Map.of());
        }
    }

    private void cancelAllWarmups() {
        for (WarmupSession session : new ArrayList<>(warmups.values())) {
            session.cancelTask();
        }
        warmups.clear();
    }

    private void cleanupRequests() {
        TpaConfig config = this.config;
        if (config == null) {
            return;
        }
        long timeoutMillis = config.getRequestTimeoutSeconds() * 1000L;
        List<TpaRequest> expired = requests.removeExpired(timeoutMillis, System.currentTimeMillis());
        for (TpaRequest request : expired) {
            Player requester = Bukkit.getPlayer(request.requesterId());
            Player target = Bukkit.getPlayer(request.targetId());
            if (requester != null && requester.isOnline()) {
                send(requester, "request-expired", Map.of("player", request.targetName()));
            }
            if (target != null && target.isOnline()) {
                send(target, "request-expired", Map.of("player", request.requesterName()));
            }
        }
        pruneCooldowns();
    }

    private long remainingRequestSeconds(TpaRequest request) {
        TpaConfig config = this.config;
        if (config == null || config.getRequestTimeoutSeconds() <= 0) {
            return 0;
        }
        long elapsed = System.currentTimeMillis() - request.createdAtMillis();
        long remaining = config.getRequestTimeoutSeconds() * 1000L - elapsed;
        return Math.max(0L, (remaining + 999L) / 1000L);
    }

    private String requestTimeLabel(TpaRequest request) {
        TpaConfig config = this.config;
        if (config == null || config.getRequestTimeoutSeconds() <= 0) {
            return "sin caducidad";
        }
        return remainingRequestSeconds(request) + "s";
    }

    private long remainingCooldownSeconds(Player player) {
        TpaConfig config = this.config;
        if (config == null || config.getCooldownSeconds() <= 0) {
            return 0;
        }
        Long lastUsed = cooldowns.get(player.getUniqueId());
        if (lastUsed == null) {
            return 0;
        }
        long elapsed = System.currentTimeMillis() - lastUsed;
        long total = config.getCooldownSeconds() * 1000L;
        if (elapsed >= total) {
            cooldowns.remove(player.getUniqueId());
            return 0;
        }
        return Math.max(1L, (total - elapsed + 999L) / 1000L);
    }

    private boolean bypassesCooldown(Player player) {
        return player.hasPermission(PERM_BYPASS_COOLDOWN) || player.hasPermission(PERM_ADMIN);
    }

    private boolean bypassesWarmup(Player player) {
        return player.hasPermission(PERM_BYPASS_WARMUP) || player.hasPermission(PERM_ADMIN);
    }

    private boolean isIgnored(UUID targetId, UUID requesterId) {
        return ignored.getOrDefault(targetId, Set.of()).contains(requesterId);
    }

    private void pruneCooldowns() {
        TpaConfig config = this.config;
        if (config == null) {
            cooldowns.clear();
            return;
        }
        long total = config.getCooldownSeconds() * 1000L;
        if (total <= 0) {
            cooldowns.clear();
            return;
        }
        long now = System.currentTimeMillis();
        cooldowns.entrySet().removeIf(entry -> now - entry.getValue() >= total);
    }

    private void sendButtons(Player target, String requesterName) {
        Component accept = Component.text("[Aceptar]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/ndh tpa aceptar " + requesterName))
                .hoverEvent(HoverEvent.showText(Component.text("Aceptar la solicitud de " + requesterName)));
        Component deny = Component.text("[Rechazar]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/ndh tpa rechazar " + requesterName))
                .hoverEvent(HoverEvent.showText(Component.text("Rechazar la solicitud de " + requesterName)));
        target.sendMessage(accept.append(Component.text("   ")).append(deny));
    }

    private void send(CommandSender receiver, String key, Map<String, String> placeholders) {
        TpaConfig config = this.config;
        if (config == null) {
            return;
        }
        String raw = config.getMessage(key);
        if (raw == null || raw.isBlank()) {
            return;
        }
        raw = raw.replace("{prefix}", config.getMessage("prefix"));
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            raw = raw.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        receiver.sendMessage(MINI.deserialize(raw));
    }

    private void sendActionBar(Player player, String key, Map<String, String> placeholders) {
        TpaConfig config = this.config;
        if (config == null) {
            return;
        }
        String raw = config.getMessage(key);
        if (raw == null || raw.isBlank()) {
            return;
        }
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            raw = raw.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        player.sendActionBar(MINI.deserialize(raw));
    }

    private final class WarmupSession {

        private final UUID moverId;
        private final UUID destinationId;
        private final Location initialLocation;
        private int secondsLeft;
        private @Nullable BukkitTask task;

        private WarmupSession(UUID moverId, UUID destinationId, Location initialLocation, int seconds) {
            this.moverId = moverId;
            this.destinationId = destinationId;
            this.initialLocation = initialLocation;
            this.secondsLeft = seconds;
        }

        private void start() {
            this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 20L);
        }

        private void tick() {
            Player mover = Bukkit.getPlayer(moverId);
            if (mover == null || !mover.isOnline()) {
                warmups.remove(moverId, this);
                cancelTask();
                return;
            }
            if (secondsLeft <= 0) {
                warmups.remove(moverId, this);
                cancelTask();
                executeTeleport(mover, destinationId);
                return;
            }
            sendActionBar(mover, "warmup-tick", Map.of("seconds", String.valueOf(secondsLeft)));
            secondsLeft--;
        }

        private void cancelTask() {
            BukkitTask current = this.task;
            if (current != null) {
                current.cancel();
                this.task = null;
            }
        }
    }
}
