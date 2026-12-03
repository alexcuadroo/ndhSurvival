package dev.ndh.survival.modules.tpa.command;

import dev.ndh.survival.core.command.NdhSubCommand;
import dev.ndh.survival.modules.tpa.TpaModule;
import dev.ndh.survival.modules.tpa.model.TpaType;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Subcomando canónico {@code /ndh tpa} para solicitar teletransportarse a otro
 * jugador y gestionar las solicitudes recibidas.
 */
public final class TpaSubCommand implements NdhSubCommand {

    private static final List<String> ACTIONS = List.of(
            "aceptar", "rechazar", "cancelar", "ignorar", "desbloquear", "estado");

    private final TpaModule module;

    public TpaSubCommand(TpaModule module) {
        this.module = module;
    }

    @Override
    public String getName() {
        return "tpa";
    }

    @Override
    public List<String> getAliases() {
        return List.of("tp", "teleporta");
    }

    @Override
    public String getDescription() {
        return "Solicita teletransportarte a un jugador o gestiona solicitudes pendientes.";
    }

    @Override
    public String getUsage() {
        return "/ndh tpa <jugador|aceptar|rechazar|cancelar|ignorar|desbloquear|estado>";
    }

    @Override
    public @Nullable String getPermission() {
        return "ndh.tpa.use";
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            module.sendPlayerOnly(sender);
            return;
        }
        if (args.length == 0) {
            module.sendUsage(sender);
            return;
        }

        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "aceptar" -> module.accept(player, argument(args, 1));
            case "rechazar", "denegar" -> module.deny(player, argument(args, 1));
            case "cancelar" -> module.cancel(player, argument(args, 1));
            case "ignorar" -> {
                if (args.length < 2) {
                    module.sendUsage(sender);
                    return;
                }
                module.setIgnored(player, args[1], true);
            }
            case "desbloquear", "designorar" -> {
                if (args.length < 2) {
                    module.sendUsage(sender);
                    return;
                }
                module.setIgnored(player, args[1], false);
            }
            case "estado" -> module.showStatus(player);
            default -> module.requestTeleport(player, args[0], TpaType.TO_TARGET);
        }
    }

    private @Nullable String argument(String[] args, int index) {
        return args.length > index && !args[index].isBlank() ? args[index] : null;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        Player player = sender instanceof Player value ? value : null;

        if (args.length == 1) {
            List<String> options = new ArrayList<>(ACTIONS);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (player == null || !online.getUniqueId().equals(player.getUniqueId())) {
                    options.add(online.getName());
                }
            }
            return filter(options, args[0]);
        }

        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            List<String> options = switch (action) {
                case "aceptar", "rechazar", "denegar" ->
                        player == null ? onlineNames() : module.incomingNames(player);
                case "cancelar" ->
                        player == null ? onlineNames() : module.outgoingNames(player);
                case "ignorar", "desbloquear", "designorar" -> onlineNames();
                default -> List.of();
            };
            return filter(options, args[1]);
        }

        return List.of();
    }

    private List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private List<String> filter(List<String> options, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(normalized))
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
