package dev.ndh.survival.core.audit;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Verifica el registro, la consulta y el roundtrip JSON de la auditoría. */
class AuditServiceTest {

    @TempDir
    Path tempDir;

    private JavaPlugin plugin;
    private CommandSender sender;
    private AuditService service;

    @BeforeEach
    void setUp() {
        plugin = mock(JavaPlugin.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("auditoria.enabled", true);
        config.set("auditoria.max-results", 10);
        config.set("auditoria.retention-days", 30);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("AuditServiceTest"));

        sender = mock(CommandSender.class);
        when(sender.getName()).thenReturn("Admin");

        service = new AuditService(plugin, tempDir.resolve("auditoria"));
    }

    @AfterEach
    void tearDown() {
        service.close();
    }

    @Test
    void recordsAndQueriesEntriesNewestFirst() {
        service.record(AuditAction.MODULE_TOGGLE, sender, "rtp", true, Map.of("estado", "activar"));
        service.record(AuditAction.INVSEE_EDIT, sender, "Alex", false, Map.of("online", "true"));
        service.flush();

        List<AuditEntry> recent = service.recent(10);
        assertEquals(2, recent.size());
        assertEquals(AuditAction.INVSEE_EDIT.code(), recent.get(0).action());
        assertEquals("Alex", recent.get(0).target());
        assertFalse(recent.get(0).result().equals("OK"));

        assertEquals(1, service.byTarget("alex", 10).size());
        assertEquals(2, service.byActor("adm", 10).size());
        assertEquals(1, service.search("activar", 10).size());

        AuditService.Status status = service.status();
        assertTrue(status.enabled());
        assertEquals(1, status.files());
        assertTrue(status.bytes() > 0L);
    }

    @Test
    void disabledServiceDoesNotRecordNewEntries() {
        YamlConfiguration disabled = new YamlConfiguration();
        disabled.set("auditoria.enabled", false);
        when(plugin.getConfig()).thenReturn(disabled);
        service.reload();

        service.record(AuditAction.CONFIG_RELOAD, sender, "todos", true, Map.of());
        service.flush();

        assertTrue(service.recent(10).isEmpty());
        assertFalse(service.status().enabled());
    }

    @Test
    void jsonRoundtripPreservesSpecialCharacters() {
        AuditEntry entry = new AuditEntry("id-1", 1_700_000_000_000L, "Admin", "inventario.editar",
                "Alex", "world", "10, 64, -3", "OK",
                Map.of("detalle", "linea\ncon \"comillas\" y \\ barra"));

        AuditEntry parsed = AuditEntry.fromJson(entry.toJson());

        assertNotNull(parsed);
        assertEquals(entry, parsed);
        assertNull(AuditEntry.fromJson("esto no es json"));
    }
}
