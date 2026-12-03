package dev.ndh.survival.modules.invsee.gui;

import dev.ndh.survival.core.message.MessageService;
import dev.ndh.survival.modules.invsee.model.PlayerInventoryData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EnderSeeHolder implements InventoryHolder {

    public static final int GUI_SIZE = 36;
    public static final int ENDER_SLOTS = 27;

    public static final int SLOT_BACK_BUTTON = 27;
    public static final int SLOT_STATUS_INFO = 31;
    public static final int SLOT_CLOSE_BUTTON = 35;

    private final UUID targetUuid;
    private final String targetName;
    private final MessageService messages;
    private final Inventory inventory;
    private PlayerInventoryData backingData;
    private boolean online;
    private boolean updating = false;
    private boolean modificationPending = false;

    public EnderSeeHolder(UUID targetUuid, String targetName, PlayerInventoryData initialData, boolean online,
                          MessageService messages) {
        this.targetUuid = targetUuid;
        this.targetName = targetName;
        this.backingData = initialData;
        this.online = online;
        this.messages = messages;

        Component title = messages.component(
                online ? "invsee.ender-gui.title-online" : "invsee.ender-gui.title-offline",
                Map.of("target", targetName));

        this.inventory = Bukkit.createInventory(this, GUI_SIZE, title);
        refreshGuiFromBackingData();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID getTargetUuid() {
        return targetUuid;
    }

    public String getTargetName() {
        return targetName;
    }

    public PlayerInventoryData getBackingData() {
        return backingData;
    }

    public void setBackingData(PlayerInventoryData backingData) {
        this.backingData = backingData;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public boolean isUpdating() {
        return updating;
    }

    /**
     * Indica si hay una edición pendiente de aplicarse en el siguiente tick.
     * El refresco automático debe respetar este estado para no sobrescribirla.
     *
     * @return {@code true} si hay una edición pendiente
     */
    public boolean isModificationPending() {
        return modificationPending;
    }

    /** Marca que el jugador ha modificado el GUI. */
    public void markModificationPending() {
        this.modificationPending = true;
    }

    /** Limpia el estado de edición pendiente. */
    public void clearModificationPending() {
        this.modificationPending = false;
    }

    public static boolean isBottomBarSlot(int rawSlot) {
        return rawSlot >= ENDER_SLOTS && rawSlot < GUI_SIZE;
    }

    public void pullFromOnlinePlayer(Player target) {
        ItemStack[] ender = target.getEnderChest().getContents();
        for (int i = 0; i < ENDER_SLOTS; i++) {
            backingData.getEnderChestContents()[i] = (i < ender.length) ? cloneOrNull(ender[i]) : null;
        }
    }

    public void refreshGuiFromBackingData() {
        if (updating) return;
        updating = true;
        try {
            ItemStack[] ender = backingData.getEnderChestContents();
            for (int i = 0; i < ENDER_SLOTS; i++) {
                inventory.setItem(i, cloneOrNull(ender[i]));
            }
            renderBottomBar();
        } finally {
            updating = false;
        }
    }

    public void readGuiIntoBackingData() {
        if (updating) return;
        updating = true;
        try {
            ItemStack[] ender = backingData.getEnderChestContents();
            for (int i = 0; i < ENDER_SLOTS; i++) {
                ender[i] = cloneOrNull(inventory.getItem(i));
            }
        } finally {
            updating = false;
        }
    }

    public void pushToOnlinePlayer(Player target) {
        ItemStack[] ender = backingData.getEnderChestContents();
        for (int i = 0; i < ENDER_SLOTS; i++) {
            target.getEnderChest().setItem(i, cloneOrNull(ender[i]));
        }
    }

    public void renderBottomBar() {
        ItemStack filler = createPane(Material.BLACK_STAINED_GLASS_PANE,
                Component.text(" ", NamedTextColor.DARK_GRAY), List.of());
        for (int i = ENDER_SLOTS; i < GUI_SIZE; i++) {
            inventory.setItem(i, filler);
        }

        Map<String, String> target = Map.of("target", targetName);
        inventory.setItem(SLOT_BACK_BUTTON, createPane(
                Material.ARROW,
                messages.component("invsee.ender-gui.back-name", target),
                List.of(
                        messages.component("invsee.ender-gui.back-lore-1", target),
                        messages.component("invsee.ender-gui.back-lore-2", target)
                )
        ));

        Material statusMat = online ? Material.LIME_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE;
        Component statusTitle = messages.component(
                online ? "invsee.ender-gui.status-online" : "invsee.ender-gui.status-offline");
        List<Component> statusLore = online
                ? List.of(messages.component("invsee.ender-gui.status-online-lore"))
                : List.of(
                messages.component("invsee.ender-gui.status-offline-lore-1"),
                messages.component("invsee.ender-gui.status-offline-lore-2"));
        inventory.setItem(SLOT_STATUS_INFO, createPane(statusMat, statusTitle, statusLore));

        inventory.setItem(SLOT_CLOSE_BUTTON, createPane(
                Material.BARRIER,
                messages.component("invsee.ender-gui.close-name"),
                List.of(messages.component("invsee.ender-gui.close-lore"))
        ));
    }

    private ItemStack createPane(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream()
                    .map(line -> line.decoration(TextDecoration.ITALIC, false))
                    .toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    private static @Nullable ItemStack cloneOrNull(@Nullable ItemStack item) {
        if (item == null || item.getType() == Material.AIR || item.getAmount() <= 0) {
            return null;
        }
        return item.clone();
    }
}
