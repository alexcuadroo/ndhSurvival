package dev.ndh.survival.core.message;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * Punto único de carga, recarga y renderizado de los textos del plugin.
 *
 * <p>Los valores por defecto viajan dentro del JAR en {@code messages.yml} y el
 * servidor puede sobrescribir cualquier clave con su propio
 * {@code plugins/ndhSurvival/messages.yml}. Las claves ausentes en el archivo
 * del usuario conservan el valor por defecto, de modo que una actualización del
 * plugin nunca deja mensajes en blanco.</p>
 *
 * <p>Sintaxis: los textos usan MiniMessage. {@code {prefix}} se sustituye por
 * la clave {@code prefix} (contenido de confianza del administrador) y el resto
 * de valores se pasan como {@code <clave>} y se resuelven como texto sin
 * formato, evitando que un nombre de jugador inyecte etiquetas.</p>
 */
public final class MessageService {

    private static final String FILE_NAME = "messages.yml";
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private final Map<String, String> defaults = new LinkedHashMap<>();
    private final Map<String, String> messages = new LinkedHashMap<>();
    private volatile String prefix = "";

    /**
     * Crea el servicio y carga los textos del JAR y del archivo del servidor.
     *
     * @param plugin plugin propietario
     */
    public MessageService(JavaPlugin plugin) {
        this.plugin = plugin;
        loadDefaultMessages();
        reload();
    }

    /**
     * Recarga {@code messages.yml} conservando los valores por defecto para las
     * claves que el archivo no defina.
     */
    public void reload() {
        Map<String, String> loaded = new LinkedHashMap<>(defaults);
        File file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            try {
                plugin.saveResource(FILE_NAME, false);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(Level.WARNING,
                        "No se pudo crear " + FILE_NAME + "; se usarán los textos por defecto", exception);
            }
        }
        if (file.exists()) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            flatten(yaml, loaded);
        }
        synchronized (messages) {
            messages.clear();
            messages.putAll(loaded);
        }
        this.prefix = messages.getOrDefault("prefix", "");
        plugin.getLogger().info("Mensajes cargados: " + messages.size() + " claves.");
    }

    /**
     * @param key clave del mensaje
     * @return plantilla sin procesar, o la propia clave si no existe
     */
    public String raw(String key) {
        synchronized (messages) {
            return messages.getOrDefault(key, key);
        }
    }

    /**
     * @param key clave del mensaje
     * @return {@code true} si la clave está definida y no está vacía
     */
    public boolean has(String key) {
        String value = raw(key);
        return value != null && !value.isBlank() && !value.equals(key);
    }

    /**
     * Renderiza un mensaje con MiniMessage y placeholders seguros.
     *
     * @param key          clave del mensaje
     * @param placeholders valores para las etiquetas {@code <clave>}
     * @return componente listo para enviar
     */
    public Component component(String key, Map<String, String> placeholders) {
        String template = raw(key);
        if (template == null || template.isBlank()) {
            return Component.empty();
        }
        if (!prefix.isEmpty()) {
            template = template.replace("{prefix}", prefix);
        }
        TagResolver[] resolvers = placeholders.entrySet().stream()
                .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue()))
                .toArray(TagResolver[]::new);
        return MINI.deserialize(template, resolvers);
    }

    /**
     * @param key clave del mensaje
     * @return componente renderizado sin placeholders
     */
    public Component component(String key) {
        return component(key, Collections.emptyMap());
    }

    /**
     * Envía un mensaje a un receptor.
     *
     * @param sender       receptor
     * @param key          clave del mensaje
     * @param placeholders valores para las etiquetas {@code <clave>}
     */
    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        Component message = component(key, placeholders);
        if (!message.equals(Component.empty())) {
            sender.sendMessage(message);
        }
    }

    /**
     * @param sender receptor
     * @param key    clave del mensaje
     */
    public void send(CommandSender sender, String key) {
        send(sender, key, Collections.emptyMap());
    }

    /**
     * Envía un mensaje a la barra de acción de un jugador.
     *
     * @param player       jugador
     * @param key          clave del mensaje
     * @param placeholders valores para las etiquetas {@code <clave>}
     */
    public void sendActionBar(Player player, String key, Map<String, String> placeholders) {
        Component message = component(key, placeholders);
        if (!message.equals(Component.empty())) {
            player.sendActionBar(message);
        }
    }

    /**
     * Envía un mensaje a todos los jugadores conectados.
     *
     * @param key          clave del mensaje
     * @param placeholders valores para las etiquetas {@code <clave>}
     */
    public void broadcast(String key, Map<String, String> placeholders) {
        Component message = component(key, placeholders);
        if (!message.equals(Component.empty())) {
            plugin.getServer().broadcast(message);
        }
    }

    private void loadDefaultMessages() {
        try (InputStream stream = plugin.getResource(FILE_NAME)) {
            if (stream == null) {
                plugin.getLogger().warning("No se encontró " + FILE_NAME + " dentro del JAR.");
                return;
            }
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            flatten(yaml, defaults);
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "No se pudieron leer los mensajes por defecto", exception);
        }
    }

    private void flatten(YamlConfiguration yaml, Map<String, String> target) {
        for (String key : yaml.getKeys(true)) {
            if (yaml.isConfigurationSection(key)) {
                continue;
            }
            String value = yaml.getString(key);
            if (value != null) {
                target.put(key, value);
            }
        }
    }
}
