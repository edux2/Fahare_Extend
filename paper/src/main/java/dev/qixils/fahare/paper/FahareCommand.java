package dev.qixils.fahare.paper;

import com.mojang.brigadier.Command;
import dev.qixils.fahare.core.RunManager;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;

import static net.kyori.adventure.text.Component.translatable;

/** The /fahare command. */
public final class FahareCommand {

    private static final Permission RESET =
            new Permission("fahare.reset", "Whether to allow manually resetting the world", PermissionDefault.OP);

    private FahareCommand() {
    }

    public static void register(Plugin plugin, RunManager manager) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("fahare")
                        .then(Commands.literal("reset")
                                .requires(Commands.restricted(source -> source.getSender().hasPermission(RESET)))
                                .executes(context -> {
                                    if (!manager.requestReset()) {
                                        context.getSource().getSender().sendMessage(translatable("fhr.chat.already-resetting"));
                                    }
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .build()
        ));
    }
}
