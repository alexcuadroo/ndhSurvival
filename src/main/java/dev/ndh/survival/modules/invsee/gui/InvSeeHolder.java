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
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class InvSeeHolder implements InventoryHolder {

    public static final int GUI_SIZE = 54;

    public static final int SLOT_STATUS_INFO = 40;
    public static final int SLOT_STATS_INFO = 43;
    public static final int SLOT_ENDERCHEST_BTN = 44;

    public static final int SLOT_HELMET = 45;
    public static final int SLOT_CHESTPLATE = 46;
    public static final int SLOT_LEGGINGS = 47;
    public static final int SLOT_BOOTS = 48;
    public static final int SLOT_OFFHAND = 50;
    public static final int SLOT_MAINHAND_MIRROR = 52;

    private final UUID targetUuid;
    private final String targetName;
    private final MessageService messages;
    private final Inventory inventory;
    private PlayerInventoryData backingData;
    private boolean online;
    private boolean updating = false;
    private boolean modificationPending = false;

    public InvSeeHolder(UUID targetUuid, String targetName, PlayerInventoryData initialData, boolean online,
                        MessageService messages) {
        this.targetUuid = targetUuid;
        this.targetName = targetName;
        this.backingData = initialData;
        this.online = online;
        this.messages = messages;

        Component title = messages.component(
                online ? "invsee.gui.title-online" : "invsee.gui.title-offline",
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

    /**
     * Marca que el jugador ha modificado el GUI y la edición se aplicará en el
     * siguiente tick.
     */
    public void markModificationPending() {
        this.modificationPending = true;
    }

    /** Limpia el estado de edición pendiente. */
    public void clearModificationPending() {
        this.modificationPending = false;
    }

    public static boolean isDecorativeOrActionSlot(int rawSlot) {
        if (rawSlot < 0 || rawSlot >= GUI_SIZE) {
            return false;
        }
        if (rawSlot >= 36 && rawSlot <= 44) {
            return true;
        }
        // El espejo de la mano principal es solo lectura: la mano se edita
        // desde su slot real de la hotbar para evitar duplicaciones.
        return rawSlot == SLOT_MAINHAND_MIRROR || rawSlot == 49 || rawSlot == 51 || rawSlot == 53;
    }

    public void pullFromOnlinePlayer(Player target) {
        PlayerInventory playerInv = target.getInventory();
        ItemStack[] storage = playerInv.getStorageContents();
        for (int i = 0; i < 36; i++) {
            backingData.getStorageContents()[i] = cloneOrNull(storage[i]);
        }
        backingData.setBoots(cloneOrNull(playerInv.getBoots()));
        backingData.setLeggings(cloneOrNull(playerInv.getLeggings()));
        backingData.setChestplate(cloneOrNull(playerInv.getChestplate()));
        backingData.setHelmet(cloneOrNull(playerInv.getHelmet()));
        backingData.setOffhandItem(cloneOrNull(playerInv.getItemInOffHand()));

        ItemStack[] ender = target.getEnderChest().getContents();
        for (int i = 0; i < Math.min(27, ender.length); i++) {
            backingData.getEnderChestContents()[i] = cloneOrNull(ender[i]);
        }

        backingData.setSelectedHotbarSlot(playerInv.getHeldItemSlot());
        backingData.setHealth(target.getHealth());
        backingData.setFoodLevel(target.getFoodLevel());
        backingData.setExpLevel(target.getLevel());
    }

    public void refreshGuiFromBackingData() {
        if (updating) return;
        updating = true;
        try {
            ItemStack[] storage = backingData.getStorageContents();
            for (int playerSlot = 9; playerSlot < 36; playerSlot++) {
                inventory.setItem(playerSlot - 9, cloneOrNull(storage[playerSlot]));
            }
            for (int hotbarSlot = 0; hotbarSlot < 9; hotbarSlot++) {
                inventory.setItem(27 + hotbarSlot, cloneOrNull(storage[hotbarSlot]));
            }

            inventory.setItem(SLOT_HELMET, cloneOrNull(backingData.getHelmet()));
            inventory.setItem(SLOT_CHESTPLATE, cloneOrNull(backingData.getChestplate()));
            inventory.setItem(SLOT_LEGGINGS, cloneOrNull(backingData.getLeggings()));
            inventory.setItem(SLOT_BOOTS, cloneOrNull(backingData.getBoots()));

            inventory.setItem(SLOT_OFFHAND, cloneOrNull(backingData.getOffhandItem()));

            int heldSlot = backingData.getSelectedHotbarSlot();
            inventory.setItem(SLOT_MAINHAND_MIRROR, cloneOrNull(storage[heldSlot]));

            renderDecorations();
        } finally {
            updating = false;
        }
    }

    public void readGuiIntoBackingData() {
        if (updating) return;
        updating = true;
        try {
            int heldSlot = backingData.getSelectedHotbarSlot();
            int heldGuiSlot = 27 + heldSlot;

            // El espejo es solo una previsualización: la fuente de verdad es el
            // slot real de la hotbar.
            ItemStack hotbarItem = cloneOrNull(inventory.getItem(heldGuiSlot));
            inventory.setItem(SLOT_MAINHAND_MIRROR, cloneOrNull(hotbarItem));

            ItemStack[] storage = backingData.getStorageContents();
            for (int guiSlot = 0; guiSlot < 27; guiSlot++) {
                storage[guiSlot + 9] = cloneOrNull(inventory.getItem(guiSlot));
            }
            for (int hotbarSlot = 0; hotbarSlot < 9; hotbarSlot++) {
                storage[hotbarSlot] = cloneOrNull(inventory.getItem(27 + hotbarSlot));
            }

            backingData.setHelmet(cloneOrNull(inventory.getItem(SLOT_HELMET)));
            backingData.setChestplate(cloneOrNull(inventory.getItem(SLOT_CHESTPLATE)));
            backingData.setLeggings(cloneOrNull(inventory.getItem(SLOT_LEGGINGS)));
            backingData.setBoots(cloneOrNull(inventory.getItem(SLOT_BOOTS)));

            backingData.setOffhandItem(cloneOrNull(inventory.getItem(SLOT_OFFHAND)));
        } finally {
            updating = false;
        }
    }

    public void pushToOnlinePlayer(Player target) {
        PlayerInventory playerInv = target.getInventory();
        ItemStack[] storage = backingData.getStorageContents();
        for (int i = 0; i < 36; i++) {
            playerInv.setItem(i, cloneOrNull(storage[i]));
        }
        playerInv.setHelmet(cloneOrNull(backingData.getHelmet()));
        playerInv.setChestplate(cloneOrNull(backingData.getChestplate()));
        playerInv.setLeggings(cloneOrNull(backingData.getLeggings()));
        playerInv.setBoots(cloneOrNull(backingData.getBoots()));
        playerInv.setItemInOffHand(cloneOrNull(backingData.getOffhandItem()));
    }

    public void renderDecorations() {
        ItemStack filler = createPane(Material.GRAY_STAINED_GLASS_PANE,
                Component.text(" ", NamedTextColor.GRAY), List.of());

        for (int i = 36; i <= 44; i++) {
            inventory.setItem(i, filler);
        }

        inventory.setItem(36, createPane(Material.BLUE_STAINED_GLASS_PANE,
                messages.component("invsee.gui.armor-helmet-name"),
                List.of(messages.component("invsee.gui.armor-helmet-lore"))));
        inventory.setItem(37, createPane(Material.BLUE_STAINED_GLASS_PANE,
                messages.component("invsee.gui.armor-chestplate-name"),
                List.of(messages.component("invsee.gui.armor-chestplate-lore"))));
        inventory.setItem(38, createPane(Material.BLUE_STAINED_GLASS_PANE,
                messages.component("invsee.gui.armor-leggings-name"),
                List.of(messages.component("invsee.gui.armor-leggings-lore"))));
        inventory.setItem(39, createPane(Material.BLUE_STAINED_GLASS_PANE,
                messages.component("invsee.gui.armor-boots-name"),
                List.of(messages.component("invsee.gui.armor-boots-lore"))));

        Material statusMat = online ? Material.LIME_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE;
        Component statusTitle = messages.component(
                online ? "invsee.gui.status-online" : "invsee.gui.status-offline");
        List<Component> statusLore = online
                ? List.of(
                messages.component("invsee.gui.status-online-lore-1"),
                messages.component("invsee.gui.status-online-lore-2"))
                : List.of(
                messages.component("invsee.gui.status-offline-lore-1"),
                messages.component("invsee.gui.status-offline-lore-2"),
                messages.component("invsee.gui.status-offline-lore-3"));
        inventory.setItem(SLOT_STATUS_INFO, createPane(statusMat, statusTitle, statusLore));

        inventory.setItem(41, createPane(Material.PURPLE_STAINED_GLASS_PANE,
                messages.component("invsee.gui.offhand-name"),
                List.of(messages.component("invsee.gui.offhand-lore"))));

        int heldSlot = backingData.getSelectedHotbarSlot();
        Map<String, String> slotPlaceholder = Map.of("slot", String.valueOf(heldSlot + 1));
        inventory.setItem(42, createPane(Material.YELLOW_STAINED_GLASS_PANE,
                messages.component("invsee.gui.mainhand-name", slotPlaceholder),
                List.of(
                        messages.component("invsee.gui.mainhand-lore-1"),
                        messages.component("invsee.gui.mainhand-lore-2", slotPlaceholder))));

        Map<String, String> statsPlaceholders = Map.of(
                "target", targetName,
                "uuid", targetUuid.toString(),
                "health", String.format("%.1f", backingData.getHealth()),
                "food", String.valueOf(backingData.getFoodLevel()),
                "level", String.valueOf(backingData.getExpLevel()),
                "slot", String.valueOf(heldSlot + 1));
        ItemStack statsItem = new ItemStack(Material.BOOK);
        ItemMeta statsMeta = statsItem.getItemMeta();
        if (statsMeta != null) {
            statsMeta.displayName(messages.component("invsee.gui.stats-title", statsPlaceholders));
            statsMeta.lore(List.of(
                    messages.component("invsee.gui.stats-uuid", statsPlaceholders),
                    messages.component("invsee.gui.stats-health", statsPlaceholders),
                    messages.component("invsee.gui.stats-food", statsPlaceholders),
                    messages.component("invsee.gui.stats-level", statsPlaceholders),
                    messages.component("invsee.gui.stats-slot", statsPlaceholders)));
            statsItem.setItemMeta(statsMeta);
        }
        inventory.setItem(SLOT_STATS_INFO, statsItem);

        ItemStack enderBtn = new ItemStack(Material.ENDER_CHEST);
        ItemMeta enderMeta = enderBtn.getItemMeta();
        if (enderMeta != null) {
            Map<String, String> targetPlaceholder = Map.of("target", targetName);
            enderMeta.displayName(messages.component("invsee.gui.ender-button", targetPlaceholder));
            enderMeta.lore(List.of(
                    messages.component("invsee.gui.ender-button-lore-1", targetPlaceholder),
                    messages.component("invsee.gui.ender-button-lore-2", targetPlaceholder)));
            enderBtn.setItemMeta(enderMeta);
        }
        inventory.setItem(SLOT_ENDERCHEST_BTN, enderBtn);

        inventory.setItem(49, createPane(Material.BLACK_STAINED_GLASS_PANE,
                messages.component("invsee.gui.separator-armor"), List.of()));
        inventory.setItem(51, createPane(Material.BLACK_STAINED_GLASS_PANE,
                messages.component("invsee.gui.separator-offhand"), List.of()));
        inventory.setItem(53, createPane(Material.BLACK_STAINED_GLASS_PANE,
                messages.component("invsee.gui.footer-name", slotPlaceholder),
                List.of(
                        messages.component("invsee.gui.footer-lore-1"),
                        messages.component("invsee.gui.footer-lore-2"),
                        messages.component("invsee.gui.footer-lore-3"))));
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
