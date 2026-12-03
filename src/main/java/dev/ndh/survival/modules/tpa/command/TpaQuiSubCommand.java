package dev.ndh.survival.modules.tpa.command;

import dev.ndh.survival.core.command.NdhSubCommand;
import dev.ndh.survival.modules.tpa.TpaModule;
import dev.ndh.survival.modules.tpa.model.TpaType;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Subcomando canónico {@code /ndh tpaqui} para pedir a otro jugador que venga
 * a la posición del solicitante.
 */
public final class TpaQuiSubCommand implements NdhSubCommand {

    private final TpaModule module;

    public TpaQuiSubCommand(TpaModule module) {
        this.module = module;
    }

    @Override
    public String getName() {
        return "tpaqui";
    }

    @Override
    public List<String> getAliases() {
        return List.of("tpahere", "traer");
    }

    @Override
    public String getDescription() {
        return "Pide a un jugador que se teletransporte hasta ti.";
    }

    @Override
    public String getUsage() {
        return "/ndh tpaqui <jugador>";
    }

    @Override
    public @Nullable String getPermission() {
        return "ndh.tpaqui.use";
    }

    @Override
    public void execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            module.sendPlayerOnly(sender);
            return;
        }
        if (args.length == 0) {
            module.sendUsageHere(sender);
            return;
        }
        module.requestTeleport(player, args[0], TpaType.TO_SENDER);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .filter(player -> !(sender instanceof Player self) || !player.getUniqueId().equals(self.getUniqueId()))
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
