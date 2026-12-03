package dev.ndh.survival.modules.invsee;

import dev.ndh.survival.NdhSurvivalPlugin;
import dev.ndh.survival.modules.invsee.command.EnderChestSubCommand;
import dev.ndh.survival.modules.invsee.command.InventarioSubCommand;
import dev.ndh.survival.core.message.MessageService;
import dev.ndh.survival.core.module.SurvivalModule;
import dev.ndh.survival.modules.invsee.gui.EnderSeeHolder;
import dev.ndh.survival.modules.invsee.gui.InvSeeHolder;
import dev.ndh.survival.modules.invsee.listener.InventorySyncListener;
import dev.ndh.survival.modules.invsee.manager.SessionManager;
import dev.ndh.survival.modules.invsee.storage.OfflineDataAccess;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Módulo InvSee: permite ver y editar inventarios, armadura, mano secundaria y Ender Chest (online y offline).
 * Registra subcomandos en /ndh:
 * - /ndh openinv <jugador|uuid> [ender] (alias: invsee, inv)
 * - /ndh endersee <jugador|uuid> (alias: ecsee, openender)
 */
public final class InvSeeModule implements SurvivalModule {

    private final NdhSurvivalPlugin plugin;
    private @Nullable OfflineDataAccess offlineDataAccess;
    private @Nullable SessionManager sessionManager;
    private @Nullable BukkitTask syncTask;
    private @Nullable InventorySyncListener listener;

    public InvSeeModule(NdhSurvivalPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "invsee";
    }

    @Override
    public String getDisplayName() {
        return "InvSee";
    }

    @Override
    public String getDescription() {
        return "Inspección y edición en tiempo real de inventarios, equipamiento y Ender Chest (online/offline).";
    }

    @Override
    public void onEnable() {
        registerSubCommands();
        onReload();
    }

    /** Aplica el interruptor de configuración sin duplicar tareas ni listeners. */
    @Override
    public void onReload() {
        boolean enabled = plugin.getConfig().getBoolean("invsee.enabled", false);
        if (!enabled) {
            onDisable();
            return;
        }
        if (isEnabled()) return;
        OfflineDataAccess offlineDataAccess = new OfflineDataAccess(plugin);
        SessionManager sessionManager = new SessionManager(plugin, offlineDataAccess);
        this.offlineDataAccess = offlineDataAccess;
        this.sessionManager = sessionManager;

        InventorySyncListener listener = new InventorySyncListener(plugin, sessionManager);
        this.listener = listener;
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        this.syncTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (InvSeeHolder holder : sessionManager.getActiveInvSessions().values()) {
                if (holder.isOnline() && !holder.isUpdating() && !holder.isModificationPending()) {
                    Player target = Bukkit.getPlayer(holder.getTargetUuid());
                    if (target != null && target.isOnline()) {
                        holder.pullFromOnlinePlayer(target);
                        holder.refreshGuiFromBackingData();
                    }
                }
            }
            for (EnderSeeHolder holder : sessionManager.getActiveEnderSessions().values()) {
                if (holder.isOnline() && !holder.isUpdating() && !holder.isModificationPending()) {
                    Player target = Bukkit.getPlayer(holder.getTargetUuid());
                    if (target != null && target.isOnline()) {
                        holder.pullFromOnlinePlayer(target);
                        holder.refreshGuiFromBackingData();
                    }
                }
            }
        }, 10L, 10L);

    }

    /** Indica si la inspección de inventarios está habilitada. */
    @Override
    public boolean isEnabled() {
        return sessionManager != null;
    }

    @Override
    public void onDisable() {
        BukkitTask syncTask = this.syncTask;
        if (syncTask != null) {
            syncTask.cancel();
            this.syncTask = null;
        }
        SessionManager sessionManager = this.sessionManager;
        if (sessionManager != null) {
            sessionManager.flushAllOnShutdown();
        }
        InventorySyncListener listener = this.listener;
        if (listener != null) org.bukkit.event.HandlerList.unregisterAll(listener);
        this.listener = null;
        this.sessionManager = null;
        this.offlineDataAccess = null;
    }

    private void registerSubCommands() {
        plugin.getCommandRouter().registerSubCommand(new InventarioSubCommand(this));
        plugin.getCommandRouter().registerSubCommand(new EnderChestSubCommand(this));
    }

    public void executeInvSee(CommandSender sender, String[] args) {
        MessageService messages = plugin.getMessageService();
        if (!(sender instanceof Player viewer)) {
            messages.send(sender, "invsee.player-only");
            return;
        }

        if (!viewer.hasPermission("invsee.use") && !viewer.hasPermission("ndh.admin")) {
            messages.send(viewer, "invsee.no-permission");
            return;
        }

        SessionManager sessionManager = this.sessionManager;
        if (sessionManager == null) {
            messages.send(viewer, "invsee.not-initialized");
            return;
        }

        if (args.length < 1) {
            messages.send(viewer, "invsee.usage");
            return;
        }

        String targetArg = args[0];
        boolean openEnder = args.length >= 2 && (args[1].equalsIgnoreCase("ender") || args[1].equalsIgnoreCase("ec"));

        resolveOfflinePlayer(targetArg, target -> {
            if (this.sessionManager != sessionManager) return;
            if (target == null) {
                messages.send(viewer, "invsee.player-not-found", Map.of("player", targetArg));
                return;
            }

            Player onlineTarget = target.getPlayer();
            if (onlineTarget != null && onlineTarget.hasPermission("invsee.exempt")
                    && !viewer.hasPermission("invsee.exempt.bypass")
                    && !viewer.hasPermission("ndh.admin")
                    && !onlineTarget.getUniqueId().equals(viewer.getUniqueId())) {
                messages.send(viewer, "invsee.exempt-inventory");
                return;
            }

            if (openEnder) {
                if (!viewer.hasPermission("invsee.enderchest") && !viewer.hasPermission("ndh.admin")) {
                    messages.send(viewer, "invsee.no-permission-ender");
                    return;
                }
                sessionManager.openEnderChestSee(viewer, target, true);
            } else {
                sessionManager.openInventorySee(viewer, target);
            }
        });
    }

    public void executeEnderSee(CommandSender sender, String[] args) {
        MessageService messages = plugin.getMessageService();
        if (!(sender instanceof Player viewer)) {
            messages.send(sender, "invsee.player-only");
            return;
        }

        if (!viewer.hasPermission("invsee.enderchest") && !viewer.hasPermission("ndh.admin")) {
            messages.send(viewer, "invsee.no-permission");
            return;
        }

        SessionManager sessionManager = this.sessionManager;
        if (sessionManager == null) {
            messages.send(viewer, "invsee.not-initialized");
            return;
        }

        if (args.length < 1) {
            messages.send(viewer, "invsee.usage-ender");
            return;
        }

        String targetArg = args[0];
        resolveOfflinePlayer(targetArg, target -> {
            if (this.sessionManager != sessionManager) return;
            if (target == null) {
                messages.send(viewer, "invsee.player-not-found", Map.of("player", targetArg));
                return;
            }

            Player onlineTarget = target.getPlayer();
            if (onlineTarget != null && onlineTarget.hasPermission("invsee.exempt")
                    && !viewer.hasPermission("invsee.exempt.bypass")
                    && !viewer.hasPermission("ndh.admin")
                    && !onlineTarget.getUniqueId().equals(viewer.getUniqueId())) {
                messages.send(viewer, "invsee.exempt-ender");
                return;
            }

            sessionManager.openEnderChestSee(viewer, target);
        });
    }

    public List<String> suggestInvSee(String[] args) {
        if (args.length <= 1) {
            return suggestPlayers(args);
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("ender").stream()
                    .filter(s -> s.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }

    public List<String> suggestPlayers(String[] args) {
        if (args.length == 0) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .toList();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return Arrays.stream(Bukkit.getOfflinePlayers())
                    .map(OfflinePlayer::getName)
                    .filter(name -> name != null && name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .limit(30)
                    .toList();
        }
        return List.of();
    }

    public void resolveOfflinePlayer(String input, Consumer<@Nullable OfflinePlayer> callback) {
        Player online = Bukkit.getPlayerExact(input);
        if (online != null) {
            callback.accept(online);
            return;
        }

        try {
            UUID uuid = UUID.fromString(input);
            callback.accept(Bukkit.getOfflinePlayer(uuid));
            return;
        } catch (IllegalArgumentException ignored) {
        }

        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(input);
        if (cached != null) {
            callback.accept(cached);
            return;
        }

        // La búsqueda se hace en el hilo principal: Bukkit no garantiza que
        // getOfflinePlayers() sea seguro desde un hilo asíncrono.
        for (OfflinePlayer candidate : Bukkit.getOfflinePlayers()) {
            if (candidate.getName() != null && candidate.getName().equalsIgnoreCase(input)) {
                callback.accept(candidate);
                return;
            }
        }

        callback.accept(null);
    }
}
