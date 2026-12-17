package cn.yifang.soundhorn;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.function.Predicate;

final class HornCommands {
    private HornCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Predicate<CommandSourceStack> admin,
                         Predicate<CommandSourceStack> vanillaPvp) {
        var pvp = Commands.literal("pvp")
                .executes(context -> report(context.getSource(), vanillaPvp))
                .then(Commands.literal("on").requires(admin)
                        .executes(context -> update(context.getSource(), HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK, vanillaPvp)))
                .then(Commands.literal("off").requires(admin)
                        .executes(context -> update(context.getSource(), HornServerPolicy.PVP_OFF, vanillaPvp)))
                .then(Commands.literal("reset").requires(admin)
                        .executes(context -> update(context.getSource(), null, vanillaPvp)));
        for (int mode = HornServerPolicy.PVP_OFF; mode <= HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK; mode++) {
            int selected = mode;
            pvp.then(Commands.literal(Integer.toString(selected)).requires(admin)
                    .executes(context -> update(context.getSource(), selected, vanillaPvp)));
        }
        var cooldown = Commands.literal("cooldown")
                .executes(context -> reportCooldown(context.getSource()))
                .then(Commands.literal("on").requires(admin)
                        .executes(context -> setCooldown(context.getSource(), true)))
                .then(Commands.literal("off").requires(admin)
                        .executes(context -> setCooldown(context.getSource(), false)));
        dispatcher.register(Commands.literal("soundhorn").then(pvp).then(cooldown));
    }

    private static int update(CommandSourceStack source, Integer value, Predicate<CommandSourceStack> vanillaPvp) {
        var server = source.getServer();
        try {
            HornServerPolicy.setPvp(server, value);
        } catch (IOException | IllegalArgumentException error) {
            LogUtils.getLogger().error("Could not save the horn's PvP setting", error);
            source.sendFailure(Component.translatableWithFallback("command.soundhorn.pvp.save_failed",
                    "Could not save the horn PvP setting. Check the server log."));
            return 0;
        }
        server.getPlayerList().getPlayers().forEach(HornNetwork::sendInputPolicy);
        if (value == null) {
            source.sendSuccess(() -> Component.translatableWithFallback("command.soundhorn.pvp.reset",
                    "Restored the instance default for horn PvP."), false);
        }
        return report(source, vanillaPvp);
    }

    private static int report(CommandSourceStack source, Predicate<CommandSourceStack> vanillaPvp) {
        int horn = HornServerPolicy.pvp();
        boolean vanilla = vanillaPvp.test(source);
        source.sendSuccess(() -> Component.translatableWithFallback("command.soundhorn.pvp.status",
                "Horn PvP: %s. Vanilla PvP: %s. Effective horn PvP: %s.",
                mode(horn), status(vanilla), mode(vanilla ? horn : HornServerPolicy.PVP_OFF)), false);
        return 1;
    }

    private static Component mode(int value) {
        String description = switch (value) {
            case HornServerPolicy.PVP_DAMAGE -> "1 (damage only)";
            case HornServerPolicy.PVP_DAMAGE_AND_KNOCKBACK -> "2 (damage and knockback)";
            default -> "0 (off)";
        };
        return Component.translatableWithFallback("command.soundhorn.pvp.mode." + value, description);
    }

    private static int setCooldown(CommandSourceStack source, boolean enabled) {
        HornServerPolicy.setCooldownEnabled(enabled);
        source.getServer().getPlayerList().getPlayers().forEach(HornNetwork::sendInputPolicy);
        return reportCooldown(source);
    }

    private static int reportCooldown(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatableWithFallback("command.soundhorn.cooldown.status",
                "Horn cooldowns: %s.", status(HornServerPolicy.cooldownEnabled())), false);
        return 1;
    }

    private static Component status(boolean enabled) {
        String state = enabled ? "on" : "off";
        return Component.translatableWithFallback("command.soundhorn.pvp." + state, state);
    }
}
