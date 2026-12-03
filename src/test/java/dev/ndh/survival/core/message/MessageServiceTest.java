package dev.ndh.survival.core.message;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Verifica la carga, los valores por defecto y el renderizado seguro de mensajes. */
class MessageServiceTest {

    private static final String DEFAULTS = """
            prefix: "<gray>[ndh]</gray>"
            test:
              welcome: "{prefix} Hola <player>, tienes <amount>."
              plain: "Sin placeholders"
            """;

    @TempDir
    Path tempDir;

    private JavaPlugin plugin;

    @BeforeEach
    void setUp() {
        plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("MessageServiceTest"));
        when(plugin.getResource("messages.yml"))
                .thenAnswer(invocation -> new ByteArrayInputStream(DEFAULTS.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void usesBundledDefaultsAndResolvesPlaceholdersSafely() {
        MessageService messages = new MessageService(plugin);

        assertEquals("{prefix} Hola <player>, tienes <amount>.", messages.raw("test.welcome"));

        String rendered = PlainTextComponentSerializer.plainText().serialize(
                messages.component("test.welcome", Map.of(
                        "player", "<red>Alex</red>",
                        "amount", "3")));

        assertEquals("[ndh] Hola <red>Alex</red>, tienes 3.", rendered);
        assertTrue(messages.has("test.plain"));
        assertFalse(messages.has("test.missing"));
    }

    @Test
    void userFileOverridesOnlyTheKeysItDefines() throws Exception {
        Files.writeString(tempDir.resolve("messages.yml"), """
                test:
                  plain: "Texto del servidor"
                """, StandardCharsets.UTF_8);

        MessageService messages = new MessageService(plugin);

        assertEquals("Texto del servidor", messages.raw("test.plain"));
        assertEquals("no-existe", messages.raw("no-existe"));
        assertTrue(messages.raw("test.welcome").contains("Hola"));
    }

    @Test
    void reloadPicksUpFileChanges() throws Exception {
        MessageService messages = new MessageService(plugin);
        assertEquals("Sin placeholders", messages.raw("test.plain"));

        Files.writeString(tempDir.resolve("messages.yml"), """
                test:
                  plain: "Actualizado"
                """, StandardCharsets.UTF_8);
        messages.reload();

        assertEquals("Actualizado", messages.raw("test.plain"));
    }

    @Test
    void bundledMessagesFileIsValidYamlAndContainsCoreKeys() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                getClass().getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));

        assertTrue(yaml.isString("prefix"));
        assertTrue(yaml.isString("invsee.no-permission"));
        assertTrue(yaml.isString("invsee.gui.title-online"));
        assertTrue(yaml.isString("creeperask.gui.title"));
        assertTrue(yaml.isString("auditoria.entry-ok"));
    }
}
