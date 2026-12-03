package dev.ndh.survival.modules.barrendero;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifica las protecciones de la limpieza de ítems. */
class BarrenderoConfigTest {

    @Test
    void protectionsAreEnabledByDefault() {
        BarrenderoConfig config = new BarrenderoConfig(new YamlConfiguration());

        assertTrue(config.isProtectNamedItems());
        assertTrue(config.isProtectItemsWithLore());
        assertTrue(config.isProtectItemsWithPdc());
        assertTrue(config.getProtectedMaterials().isEmpty());
    }

    @Test
    void readsProtectionFlagsAndMaterials() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("protect-named-items", false);
        yaml.set("protect-items-with-lore", false);
        yaml.set("protect-items-with-pdc", false);
        yaml.set("protected-materials", java.util.List.of("NETHER_STAR", "material-invalido"));

        BarrenderoConfig config = new BarrenderoConfig(yaml);

        assertFalse(config.isProtectNamedItems());
        assertFalse(config.isProtectItemsWithLore());
        assertFalse(config.isProtectItemsWithPdc());
        assertEquals(java.util.Set.of(Material.NETHER_STAR), config.getProtectedMaterials());
    }
}
