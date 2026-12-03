package dev.ndh.survival.modules.tpa;

import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Configuración tipada del módulo TPA. Los mensajes ausentes usan los valores
 * por defecto, de modo que un servidor puede sobrescribir solo los que le
 * interesen.
 */
public final class TpaConfig {

    private static final Map<String, String> DEFAULT_MESSAGES = Map.ofEntries(
            Map.entry("prefix", "<aqua>[TPA]</aqua>"),
            Map.entry("module-disabled", "{prefix} <red>El módulo de solicitudes de teletransporte está desactivado.</red>"),
            Map.entry("player-only", "{prefix} <red>Este comando solo puede usarlo un jugador.</red>"),
            Map.entry("no-permission", "{prefix} <red>No tienes permiso para usar esta función.</red>"),
            Map.entry("player-not-found", "{prefix} <red>No se encontró al jugador <yellow>{player}</yellow>.</red>"),
            Map.entry("self", "{prefix} <red>No puedes enviarte una solicitud a ti mismo.</red>"),
            Map.entry("target-offline", "{prefix} <red>El jugador ya no está conectado.</red>"),
            Map.entry("cooldown", "{prefix} <red>Debes esperar <yellow>{seconds}s</yellow> antes de volver a usar TPA.</red>"),
            Map.entry("already-sent", "{prefix} <yellow>Ya tienes una solicitud pendiente con ese jugador.</yellow>"),
            Map.entry("target-busy", "{prefix} <yellow>Ese jugador tiene demasiadas solicitudes pendientes.</yellow>"),
            Map.entry("already-teleporting", "{prefix} <yellow>Ya tienes un teletransporte en curso.</yellow>"),
            Map.entry("request-sent", "{prefix} <green>Solicitud enviada a <yellow>{target}</yellow>.</green>"),
            Map.entry("request-sent-here", "{prefix} <green>Solicitud enviada a <yellow>{target}</yellow> para que venga a ti.</green>"),
            Map.entry("request-received", "{prefix} <yellow>{sender}</yellow> <gray>quiere teletransportarse a ti.</gray>"),
            Map.entry("request-received-here", "{prefix} <yellow>{sender}</yellow> <gray>quiere que vayas a su posición.</gray>"),
            Map.entry("accept-hint", "{prefix} <gray>Usa <yellow>/ndh tpa aceptar {sender}</yellow> o pulsa un botón.</gray>"),
            Map.entry("request-accepted", "{prefix} <green>{target} aceptó tu solicitud.</green>"),
            Map.entry("request-denied", "{prefix} <red>{target} rechazó tu solicitud.</red>"),
            Map.entry("request-cancelled", "{prefix} <yellow>{sender} canceló su solicitud.</yellow>"),
            Map.entry("request-expired", "{prefix} <gray>La solicitud con <yellow>{player}</yellow> ha caducado.</gray>"),
            Map.entry("accepted-target", "{prefix} <green>Has aceptado la solicitud de <yellow>{sender}</yellow>.</green>"),
            Map.entry("denied-target", "{prefix} <yellow>Has rechazado la solicitud de <yellow>{sender}</yellow>.</yellow>"),
            Map.entry("cancelled-sender", "{prefix} <yellow>Has cancelado la solicitud a <yellow>{target}</yellow>.</yellow>"),
            Map.entry("no-requests", "{prefix} <gray>No tienes solicitudes pendientes.</gray>"),
            Map.entry("ignored", "{prefix} <red>No puedes enviar solicitudes a ese jugador.</red>"),
            Map.entry("ignore-enabled", "{prefix} <green>Has ignorado a <yellow>{player}</yellow>.</green>"),
            Map.entry("ignore-disabled", "{prefix} <green>Has dejado de ignorar a <yellow>{player}</yellow>.</green>"),
            Map.entry("warmup-start", "{prefix} <yellow>Teletransportando en <gold>{seconds}s</gold>. No te muevas ni recibas daño.</yellow>"),
            Map.entry("warmup-tick", "<gold>Teletransportando en <yellow>{seconds}s</yellow>...</gold>"),
            Map.entry("cancelled-move", "{prefix} <red>Teletransporte cancelado porque te moviste.</red>"),
            Map.entry("cancelled-damage", "{prefix} <red>Teletransporte cancelado porque recibiste daño.</red>"),
            Map.entry("teleport-success", "{prefix} <green>¡Teletransportado!</green>"),
            Map.entry("teleport-failed", "{prefix} <red>No se pudo completar el teletransporte.</red>"),
            Map.entry("usage", "{prefix} <yellow>Uso: /ndh tpa <jugador> | /ndh tpa aceptar|rechazar|cancelar|ignorar|desbloquear|estado</yellow>"),
            Map.entry("usage-here", "{prefix} <yellow>Uso: /ndh tpaqui <jugador></yellow>"),
            Map.entry("status-incoming", "{prefix} <yellow>Entrantes:</yellow> <gray>{list}</gray>"),
            Map.entry("status-outgoing", "{prefix} <yellow>Enviadas:</yellow> <gray>{list}</gray>"),
            Map.entry("status-none", "{prefix} <gray>No tienes solicitudes pendientes.</gray>")
    );

    private final boolean enabled;
    private final int requestTimeoutSeconds;
    private final int cooldownSeconds;
    private final int warmupSeconds;
    private final boolean cancelOnMove;
    private final boolean cancelOnDamage;
    private final int maxPendingRequests;
    private final Map<String, String> messages;

    /**
     * Carga la configuración desde la sección {@code tpa}.
     *
     * @param section sección de configuración, o {@code null} para usar valores por defecto
     */
    public TpaConfig(@Nullable ConfigurationSection section) {
        if (section == null) {
            this.enabled = true;
            this.requestTimeoutSeconds = 60;
            this.cooldownSeconds = 30;
            this.warmupSeconds = 3;
            this.cancelOnMove = true;
            this.cancelOnDamage = true;
            this.maxPendingRequests = 5;
            this.messages = DEFAULT_MESSAGES;
            return;
        }

        this.enabled = section.getBoolean("enabled", true);
        this.requestTimeoutSeconds = Math.max(0, section.getInt("request-timeout-seconds", 60));
        this.cooldownSeconds = Math.max(0, section.getInt("cooldown-seconds", 30));
        this.warmupSeconds = Math.max(0, section.getInt("warmup-seconds", 3));
        this.cancelOnMove = section.getBoolean("cancel-on-move", true);
        this.cancelOnDamage = section.getBoolean("cancel-on-damage", true);
        this.maxPendingRequests = Math.max(1, section.getInt("max-pending-requests", 5));

        Map<String, String> loaded = new HashMap<>(DEFAULT_MESSAGES);
        ConfigurationSection messagesSection = section.getConfigurationSection("messages");
        if (messagesSection != null) {
            for (String key : messagesSection.getKeys(false)) {
                String value = messagesSection.getString(key);
                if (value != null) {
                    loaded.put(key.toLowerCase(Locale.ROOT), value);
                }
            }
        }
        this.messages = Map.copyOf(loaded);
    }

    /**
     * @param key clave del mensaje
     * @return plantilla MiniMessage configurada o la propia clave si no existe
     */
    public String getMessage(String key) {
        return messages.getOrDefault(key.toLowerCase(Locale.ROOT), key);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getRequestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public int getWarmupSeconds() {
        return warmupSeconds;
    }

    public boolean isCancelOnMove() {
        return cancelOnMove;
    }

    public boolean isCancelOnDamage() {
        return cancelOnDamage;
    }

    public int getMaxPendingRequests() {
        return maxPendingRequests;
    }
}
