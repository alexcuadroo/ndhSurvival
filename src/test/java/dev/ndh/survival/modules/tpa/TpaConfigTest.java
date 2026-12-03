package dev.ndh.survival.modules.tpa;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifica los valores por defecto y las sobrescrituras de TPA. */
class TpaConfigTest {

    @Test
    void defaultsEnableModuleAndUseSaneValues() {
        TpaConfig config = new TpaConfig(null);

        assertTrue(config.isEnabled());
        assertEquals(60, config.getRequestTimeoutSeconds());
        assertEquals(30, config.getCooldownSeconds());
        assertEquals(3, config.getWarmupSeconds());
        assertTrue(config.isCancelOnMove());
        assertTrue(config.isCancelOnDamage());
        assertEquals(5, config.getMaxPendingRequests());
        assertTrue(config.getMessage("request-sent").contains("{target}"));
    }

    @Test
    void readsOverridesAndCustomMessages() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", false);
        yaml.set("request-timeout-seconds", 10);
        yaml.set("cooldown-seconds", 0);
        yaml.set("warmup-seconds", 1);
        yaml.set("cancel-on-move", false);
        yaml.set("cancel-on-damage", false);
        yaml.set("max-pending-requests", 2);
        yaml.set("messages.request-sent", "Hola {target}");

        TpaConfig config = new TpaConfig(yaml);

        assertFalse(config.isEnabled());
        assertEquals(10, config.getRequestTimeoutSeconds());
        assertEquals(0, config.getCooldownSeconds());
        assertEquals(1, config.getWarmupSeconds());
        assertFalse(config.isCancelOnMove());
        assertFalse(config.isCancelOnDamage());
        assertEquals(2, config.getMaxPendingRequests());
        assertEquals("Hola {target}", config.getMessage("request-sent"));
        assertEquals("<aqua>[TPA]</aqua>", config.getMessage("prefix"));
    }
}
