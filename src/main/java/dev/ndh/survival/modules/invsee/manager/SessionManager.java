package dev.ndh.survival.modules.invsee.manager;

import dev.ndh.survival.NdhSurvivalPlugin;
import dev.ndh.survival.core.audit.AuditAction;
import dev.ndh.survival.core.audit.AuditService;
import dev.ndh.survival.core.message.MessageService;
import dev.ndh.survival.modules.invsee.gui.EnderSeeHolder;
import dev.ndh.survival.modules.invsee.gui.InvSeeHolder;
import dev.ndh.survival.modules.invsee.model.PlayerInventoryData;
import dev.ndh.survival.modules.invsee.storage.OfflineDataAccess;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    private final NdhSurvivalPlugin plugin;
    private final OfflineDataAccess offlineDataAccess;
    private final MessageService messages;
    private final AuditService audit;

    private final Map<UUID, InvSeeHolder> activeInvSessions = new ConcurrentHashMap<>();
    private final Map<UUID, EnderSeeHolder> activeEnderSessions = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> returnToInvSeeOnEnderClose = new ConcurrentHashMap<>();
    private final Set<UUID> programmaticSwitchingViewers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, PlayerInventoryData> pendingOfflineEdits = new ConcurrentHashMap<>();

    public SessionManager(NdhSurvivalPlugin plugin, OfflineDataAccess offlineDataAccess) {
        this.plugin = plugin;
        this.offlineDataAccess = offlineDataAccess;
        this.messages = plugin.getMessageService();
        this.audit = plugin.getAuditService();
    }

    public Map<UUID, InvSeeHolder> getActiveInvSessions() {
        return activeInvSessions;
    }

    public Map<UUID, EnderSeeHolder> getActiveEnderSessions() {
        return activeEnderSessions;
    }

    public void openInventorySee(Player viewer, OfflinePlayer target) {
        returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());
        UUID targetUuid = target.getUniqueId();
        String knownName = target.getName();
        String targetName = knownName != null ? knownName : targetUuid.toString().substring(0, 8);
        Player onlineTarget = target.getPlayer();

        InvSeeHolder existing = activeInvSessions.get(targetUuid);
        if (existing != null) {
            if (onlineTarget != null && onlineTarget.isOnline()) {
                existing.setOnline(true);
                existing.pullFromOnlinePlayer(onlineTarget);
                existing.refreshGuiFromBackingData();
            }
            openInventorySafely(viewer, existing.getInventory());
            auditOpen(viewer, targetUuid, targetName, AuditAction.INVSEE_OPEN, existing.isOnline());
            return;
        }

        if (onlineTarget != null && onlineTarget.isOnline()) {
            PlayerInventoryData data = getOrCreateSharedData(targetUuid, targetName, onlineTarget);
            InvSeeHolder holder = new InvSeeHolder(targetUuid, targetName, data, true, messages);
            holder.pullFromOnlinePlayer(onlineTarget);
            holder.refreshGuiFromBackingData();
            activeInvSessions.put(targetUuid, holder);
            openInventorySafely(viewer, holder.getInventory());
            auditOpen(viewer, targetUuid, targetName, AuditAction.INVSEE_OPEN, true);
            return;
        }

        if (!viewer.hasPermission("invsee.offline") && !viewer.hasPermission("ndh.admin")) {
            messages.send(viewer, "invsee.offline-no-permission-inventory");
            return;
        }

        if (!offlineDataAccess.hasPlayerData(targetUuid)) {
            messages.send(viewer, "invsee.offline-no-data", Map.of("player", targetName));
            return;
        }

        messages.send(viewer, "invsee.loading-inventory", Map.of("player", targetName));

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerInventoryData loadedData = offlineDataAccess.loadOfflineData(targetUuid, targetName);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!viewer.isOnline()) return;

                if (loadedData == null) {
                    messages.send(viewer, "invsee.load-error", Map.of("player", targetName));
                    return;
                }

                Player nowOnline = Bukkit.getPlayer(targetUuid);
                boolean isNowOnline = (nowOnline != null && nowOnline.isOnline());

                EnderSeeHolder enderSession = activeEnderSessions.get(targetUuid);
                PlayerInventoryData sharedData = (enderSession != null) ? enderSession.getBackingData() : loadedData;

                InvSeeHolder holder = activeInvSessions.computeIfAbsent(
                        targetUuid,
                        k -> new InvSeeHolder(targetUuid, targetName, sharedData, isNowOnline, messages)
                );

                if (nowOnline != null && isNowOnline) {
                    holder.setOnline(true);
                    holder.pullFromOnlinePlayer(nowOnline);
                }
                holder.refreshGuiFromBackingData();
                openInventorySafely(viewer, holder.getInventory());
                auditOpen(viewer, targetUuid, targetName, AuditAction.INVSEE_OPEN, isNowOnline);
            });
        });
    }

    public void openEnderChestSee(Player viewer, OfflinePlayer target, boolean returnToInvSeeOnEsc) {
        UUID targetUuid = target.getUniqueId();
        String knownName = target.getName();
        String targetName = knownName != null ? knownName : targetUuid.toString().substring(0, 8);
        Player onlineTarget = target.getPlayer();

        if (returnToInvSeeOnEsc) {
            returnToInvSeeOnEnderClose.put(viewer.getUniqueId(), targetUuid);
        } else {
            returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());
        }

        EnderSeeHolder existing = activeEnderSessions.get(targetUuid);
        if (existing != null) {
            if (onlineTarget != null && onlineTarget.isOnline()) {
                existing.setOnline(true);
                existing.pullFromOnlinePlayer(onlineTarget);
                existing.refreshGuiFromBackingData();
            }
            openInventorySafely(viewer, existing.getInventory());
            auditOpen(viewer, targetUuid, targetName, AuditAction.ENDERCHEST_OPEN, existing.isOnline());
            return;
        }

        if (onlineTarget != null && onlineTarget.isOnline()) {
            PlayerInventoryData data = getOrCreateSharedData(targetUuid, targetName, onlineTarget);
            EnderSeeHolder holder = new EnderSeeHolder(targetUuid, targetName, data, true, messages);
            holder.pullFromOnlinePlayer(onlineTarget);
            holder.refreshGuiFromBackingData();
            activeEnderSessions.put(targetUuid, holder);
            openInventorySafely(viewer, holder.getInventory());
            auditOpen(viewer, targetUuid, targetName, AuditAction.ENDERCHEST_OPEN, true);
            return;
        }

        if (!viewer.hasPermission("invsee.offline") && !viewer.hasPermission("ndh.admin")) {
            returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());
            messages.send(viewer, "invsee.offline-no-permission-ender");
            return;
        }

        if (!offlineDataAccess.hasPlayerData(targetUuid)) {
            returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());
            messages.send(viewer, "invsee.offline-no-data", Map.of("player", targetName));
            return;
        }

        messages.send(viewer, "invsee.loading-ender", Map.of("player", targetName));

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerInventoryData loadedData = offlineDataAccess.loadOfflineData(targetUuid, targetName);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!viewer.isOnline()) return;

                if (loadedData == null) {
                    returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());
                    messages.send(viewer, "invsee.load-error", Map.of("player", targetName));
                    return;
                }

                Player nowOnline = Bukkit.getPlayer(targetUuid);
                boolean isNowOnline = (nowOnline != null && nowOnline.isOnline());

                InvSeeHolder invSession = activeInvSessions.get(targetUuid);
                PlayerInventoryData sharedData = (invSession != null) ? invSession.getBackingData() : loadedData;

                EnderSeeHolder holder = activeEnderSessions.computeIfAbsent(
                        targetUuid,
                        k -> new EnderSeeHolder(targetUuid, targetName, sharedData, isNowOnline, messages)
                );

                if (nowOnline != null && isNowOnline) {
                    holder.setOnline(true);
                    holder.pullFromOnlinePlayer(nowOnline);
                }
                holder.refreshGuiFromBackingData();
                openInventorySafely(viewer, holder.getInventory());
                auditOpen(viewer, targetUuid, targetName, AuditAction.ENDERCHEST_OPEN, isNowOnline);
            });
        });
    }

    public void openEnderChestSee(Player viewer, OfflinePlayer target) {
        openEnderChestSee(viewer, target, true);
    }

    public void cancelReturnToInvSee(UUID viewerUuid) {
        returnToInvSeeOnEnderClose.remove(viewerUuid);
    }

    private void openInventorySafely(Player viewer, org.bukkit.inventory.Inventory inventory) {
        programmaticSwitchingViewers.add(viewer.getUniqueId());
        try {
            viewer.openInventory(inventory);
        } finally {
            programmaticSwitchingViewers.remove(viewer.getUniqueId());
        }
    }

    public void handleInvSeeGuiModification(Player viewer, InvSeeHolder holder) {
        if (holder.isUpdating()) {
            holder.clearModificationPending();
            return;
        }

        try {
            holder.readGuiIntoBackingData();

            Player onlineTarget = Bukkit.getPlayer(holder.getTargetUuid());
            boolean online = onlineTarget != null && onlineTarget.isOnline();
            if (online) {
                holder.setOnline(true);
                holder.pushToOnlinePlayer(onlineTarget);
                onlineTarget.updateInventory();
            } else {
                holder.setOnline(false);
                PlayerInventoryData data = holder.getBackingData();
                pendingOfflineEdits.put(holder.getTargetUuid(), data);
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    offlineDataAccess.saveOfflineData(data, true, false);
                });
            }
            auditEdit(viewer, holder.getTargetUuid(), holder.getTargetName(), AuditAction.INVSEE_EDIT, online);
        } finally {
            holder.clearModificationPending();
        }
    }

    public void handleEnderSeeGuiModification(Player viewer, EnderSeeHolder holder) {
        if (holder.isUpdating()) {
            holder.clearModificationPending();
            return;
        }

        try {
            holder.readGuiIntoBackingData();

            Player onlineTarget = Bukkit.getPlayer(holder.getTargetUuid());
            boolean online = onlineTarget != null && onlineTarget.isOnline();
            if (online) {
                holder.setOnline(true);
                holder.pushToOnlinePlayer(onlineTarget);
                onlineTarget.updateInventory();
            } else {
                holder.setOnline(false);
                PlayerInventoryData data = holder.getBackingData();
                pendingOfflineEdits.put(holder.getTargetUuid(), data);
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    offlineDataAccess.saveOfflineData(data, false, true);
                });
            }
            auditEdit(viewer, holder.getTargetUuid(), holder.getTargetName(), AuditAction.ENDERCHEST_EDIT, online);
        } finally {
            holder.clearModificationPending();
        }
    }

    public void syncFromOnlineTargetToViewers(Player target) {
        UUID uuid = target.getUniqueId();
        InvSeeHolder invHolder = activeInvSessions.get(uuid);
        if (invHolder != null && !invHolder.isUpdating()) {
            invHolder.setOnline(true);
            invHolder.pullFromOnlinePlayer(target);
            invHolder.refreshGuiFromBackingData();
        }

        EnderSeeHolder enderHolder = activeEnderSessions.get(uuid);
        if (enderHolder != null && !enderHolder.isUpdating()) {
            enderHolder.setOnline(true);
            enderHolder.pullFromOnlinePlayer(target);
            enderHolder.refreshGuiFromBackingData();
        }
    }

    public void handleTargetPlayerJoin(Player joiningPlayer) {
        UUID uuid = joiningPlayer.getUniqueId();
        InvSeeHolder invHolder = activeInvSessions.get(uuid);
        EnderSeeHolder enderHolder = activeEnderSessions.get(uuid);
        PlayerInventoryData pendingData = pendingOfflineEdits.remove(uuid);

        if (invHolder != null) {
            invHolder.setOnline(true);
            invHolder.readGuiIntoBackingData();
            invHolder.pushToOnlinePlayer(joiningPlayer);
            invHolder.pullFromOnlinePlayer(joiningPlayer);
            invHolder.refreshGuiFromBackingData();
        } else if (pendingData != null) {
            InvSeeHolder temp = new InvSeeHolder(uuid, joiningPlayer.getName(), pendingData, true, messages);
            temp.pushToOnlinePlayer(joiningPlayer);
        }

        if (enderHolder != null) {
            enderHolder.setOnline(true);
            enderHolder.readGuiIntoBackingData();
            enderHolder.pushToOnlinePlayer(joiningPlayer);
            enderHolder.pullFromOnlinePlayer(joiningPlayer);
            enderHolder.refreshGuiFromBackingData();
        } else if (pendingData != null) {
            EnderSeeHolder tempEnder = new EnderSeeHolder(uuid, joiningPlayer.getName(), pendingData, true, messages);
            tempEnder.pushToOnlinePlayer(joiningPlayer);
        }

        joiningPlayer.updateInventory();
    }

    public void handleTargetPlayerQuit(Player quittingPlayer) {
        UUID uuid = quittingPlayer.getUniqueId();
        InvSeeHolder invHolder = activeInvSessions.get(uuid);
        if (invHolder != null) {
            invHolder.pullFromOnlinePlayer(quittingPlayer);
            invHolder.setOnline(false);
            invHolder.refreshGuiFromBackingData();
        }

        EnderSeeHolder enderHolder = activeEnderSessions.get(uuid);
        if (enderHolder != null) {
            enderHolder.pullFromOnlinePlayer(quittingPlayer);
            enderHolder.setOnline(false);
            enderHolder.refreshGuiFromBackingData();
        }
    }

    public void handleInvSeeClose(InvSeeHolder holder) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (holder.getInventory().getViewers().isEmpty()
                    && !returnToInvSeeOnEnderClose.containsValue(holder.getTargetUuid())) {
                activeInvSessions.remove(holder.getTargetUuid(), holder);
                if (!holder.isOnline()) {
                    PlayerInventoryData data = holder.getBackingData();
                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                        offlineDataAccess.saveOfflineData(data, true, false);
                        if (!activeEnderSessions.containsKey(holder.getTargetUuid())) {
                            pendingOfflineEdits.remove(holder.getTargetUuid());
                        }
                    });
                }
            }
        });
    }

    public void handleEnderSeeClose(Player viewer, EnderSeeHolder holder) {
        boolean isProgrammatic = programmaticSwitchingViewers.contains(viewer.getUniqueId());
        UUID returnTargetUuid = isProgrammatic ? null : returnToInvSeeOnEnderClose.remove(viewer.getUniqueId());

        if (viewer.hasPermission("invsee.enderchest.edit") || viewer.hasPermission("ndh.admin")) {
            holder.readGuiIntoBackingData();
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (returnTargetUuid != null && viewer.isOnline() && (viewer.hasPermission("invsee.use") || viewer.hasPermission("ndh.admin"))) {
                OfflinePlayer target = Bukkit.getOfflinePlayer(returnTargetUuid);
                openInventorySee(viewer, target);
            }

            if (holder.getInventory().getViewers().isEmpty()) {
                activeEnderSessions.remove(holder.getTargetUuid(), holder);
                if (!holder.isOnline()) {
                    PlayerInventoryData data = holder.getBackingData();
                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                        offlineDataAccess.saveOfflineData(data, false, true);
                        if (!activeInvSessions.containsKey(holder.getTargetUuid())) {
                            pendingOfflineEdits.remove(holder.getTargetUuid());
                        }
                    });
                }
            }
        });
    }

    public void flushAllOnShutdown() {
        returnToInvSeeOnEnderClose.clear();
        for (InvSeeHolder holder : activeInvSessions.values()) {
            holder.clearModificationPending();
            if (!holder.isOnline()) {
                holder.readGuiIntoBackingData();
                offlineDataAccess.saveOfflineData(holder.getBackingData(), true, false);
            }
            new java.util.ArrayList<>(holder.getInventory().getViewers()).forEach(human -> human.closeInventory());
        }
        for (EnderSeeHolder holder : activeEnderSessions.values()) {
            holder.clearModificationPending();
            if (!holder.isOnline()) {
                holder.readGuiIntoBackingData();
                offlineDataAccess.saveOfflineData(holder.getBackingData(), false, true);
            }
            new java.util.ArrayList<>(holder.getInventory().getViewers()).forEach(human -> human.closeInventory());
        }
        activeInvSessions.clear();
        activeEnderSessions.clear();
        pendingOfflineEdits.clear();
    }

    private PlayerInventoryData getOrCreateSharedData(UUID targetUuid, String targetName, Player onlineTarget) {
        InvSeeHolder inv = activeInvSessions.get(targetUuid);
        if (inv != null) return inv.getBackingData();
        EnderSeeHolder ender = activeEnderSessions.get(targetUuid);
        if (ender != null) return ender.getBackingData();

        PlayerInventoryData data = new PlayerInventoryData(targetUuid, targetName);
        if (onlineTarget != null) {
            data.setSelectedHotbarSlot(onlineTarget.getInventory().getHeldItemSlot());
        }
        return data;
    }

    private void auditOpen(Player viewer, UUID targetUuid, String targetName, AuditAction action, boolean online) {
        audit.record(action, viewer, targetName, true, Map.of(
                "uuid", targetUuid.toString(),
                "online", String.valueOf(online)));
    }

    private void auditEdit(Player viewer, UUID targetUuid, String targetName, AuditAction action, boolean online) {
        audit.record(action, viewer, targetName, true, Map.of(
                "uuid", targetUuid.toString(),
                "online", String.valueOf(online),
                "origen", "gui"));
    }
}
