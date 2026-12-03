package dev.ndh.survival.core.command.impl;

import dev.ndh.survival.NdhSurvivalPlugin;
import dev.ndh.survival.core.audit.AuditEntry;
import dev.ndh.survival.core.audit.AuditService;
import dev.ndh.survival.core.command.NdhSubCommand;
import dev.ndh.survival.core.message.MessageService;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Subcomando {@code /ndh auditoria} para consultar las acciones
 * administrativas registradas.
 */
public final class AuditoriaSubCommand implements NdhSubCommand {

    private static final List<String> ACTIONS = List.of("jugador", "staff", "buscar", "estado");

    private final NdhSurvivalPlugin plugin;

    public AuditoriaSubCommand(NdhSurvivalPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "auditoria";
    }

    @Override
    public List<String> getAliases() {
        return List.of("audit", "logs", "registro");
    }

    @Override
    public String getDescription() {
        return "Consulta el registro de acciones administrativas.";
    }

    @Override
    public String getUsage() {
        return "/ndh auditoria [jugador <nombre>|staff <nombre>|buscar <texto>|estado]";
    }

    @Override
    public @Nullable String getPermission() {
        return "ndh.auditoria.ver";
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        MessageService messages = plugin.getMessageService();
        AuditService audit = plugin.getAuditService();
        int limit = audit.getMaxResults();

        if (args.length == 0) {
            show(sender, audit.recent(limit), messages.raw("auditoria.filter-latest"), messages);
            return;
        }

        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "estado" -> showStatus(sender, audit, messages);
            case "jugador" -> {
                if (args.length < 2) {
                    messages.send(sender, "auditoria.usage");
                    return;
                }
                String term = join(args, 1);
                show(sender, audit.byTarget(term, limit), filter(messages, "auditoria.filter-target", term), messages);
            }
            case "staff" -> {
                if (args.length < 2) {
                    messages.send(sender, "auditoria.usage");
                    return;
                }
                String term = join(args, 1);
                show(sender, audit.byActor(term, limit), filter(messages, "auditoria.filter-actor", term), messages);
            }
            case "buscar" -> {
                if (args.length < 2) {
                    messages.send(sender, "auditoria.usage");
                    return;
                }
                String term = join(args, 1);
                show(sender, audit.search(term, limit), filter(messages, "auditoria.filter-search", term), messages);
            }
            default -> messages.send(sender, "auditoria.usage");
        }
    }

    private void show(CommandSender sender, List<AuditEntry> entries, String filter, MessageService messages) {
        Map<String, String> header = new LinkedHashMap<>();
        header.put("count", String.valueOf(entries.size()));
        header.put("filter", filter);
        messages.send(sender, "auditoria.header", header);

        if (entries.isEmpty()) {
            messages.send(sender, "auditoria.no-results");
            return;
        }

        for (AuditEntry entry : entries) {
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("time", entry.formattedTime());
            placeholders.put("actor", entry.actor());
            placeholders.put("action", entry.actionLabel());
            placeholders.put("target", entry.target() == null ? "-" : entry.target());
            String key = entry.result().equalsIgnoreCase("OK")
                    ? "auditoria.entry-ok"
                    : "auditoria.entry-fail";
            messages.send(sender, key, placeholders);

            String world = entry.world() == null ? "-" : entry.world();
            String location = entry.location() == null ? "-" : entry.location();
            String details = entry.detailsLabel();
            if (!world.equals("-") || !location.equals("-") || !details.equals("-")) {
                Map<String, String> detail = new LinkedHashMap<>();
                detail.put("world", world);
                detail.put("location", location);
                detail.put("details", details);
                messages.send(sender, "auditoria.detail", detail);
            }
        }
    }

    private void showStatus(CommandSender sender, AuditService audit, MessageService messages) {
        AuditService.Status status = audit.status();
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("files", String.valueOf(status.files()));
        placeholders.put("size", formatBytes(status.bytes()));
        placeholders.put("retention", String.valueOf(status.retentionDays()));
        placeholders.put("directory", status.directory().toString());
        messages.send(sender, status.enabled() ? "auditoria.status-enabled" : "auditoria.status-disabled",
                placeholders);
    }

    private String filter(MessageService messages, String key, String value) {
        return messages.raw(key).replace("{value}", value);
    }

    private String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length)).trim();
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kibibytes = bytes / 1024.0;
        if (kibibytes < 1024.0) {
            return String.format(Locale.ROOT, "%.1f KiB", kibibytes);
        }
        return String.format(Locale.ROOT, "%.1f MiB", kibibytes / 1024.0);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return ACTIONS.stream()
                    .filter(option -> option.startsWith(prefix))
                    .toList();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if (action.equals("jugador") || action.equals("staff")) {
                String prefix = args[1].toLowerCase(Locale.ROOT);
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
            }
        }
        return List.of();
    }
}
