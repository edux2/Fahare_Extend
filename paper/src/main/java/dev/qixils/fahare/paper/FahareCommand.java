package dev.qixils.fahare.paper;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.qixils.fahare.core.Backups;
import dev.qixils.fahare.core.RunManager;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** The /fahare command. */
public final class FahareCommand {

    private static final Permission RESET =
            new Permission("fahare.reset", "Whether to allow manually resetting the world", PermissionDefault.OP);
    private static final Permission RESTORE =
            new Permission("fahare.restore", "Whether to allow restoring a past run", PermissionDefault.OP);
    private static final String BACKUP = "backup";

    private final Plugin plugin;
    private final RunManager manager;
    private final Backups backups;

    private FahareCommand(Plugin plugin, RunManager manager, Backups backups) {
        this.plugin = plugin;
        this.manager = manager;
        this.backups = backups;
    }

    public static void register(Plugin plugin, RunManager manager, Backups backups) {
        FahareCommand command = new FahareCommand(plugin, manager, backups);
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(
                Commands.literal("fahare")
                        .then(literal("reset", RESET)
                                .executes(command::reset))
                        .then(literal("restore", RESTORE)
                                .then(Commands.argument(BACKUP, StringArgumentType.word())
                                        .suggests(command::suggestBackups)
                                        .executes(command::restore)))
                        .build()
        ));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name, Permission permission) {
        return Commands.literal(name)
                .requires(Commands.restricted(source -> source.getSender().hasPermission(permission)));
    }

    private int reset(CommandContext<CommandSourceStack> context) {
        if (!manager.requestReset()) {
            context.getSource().getSender().sendMessage(translatable("fhr.chat.already-resetting"));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int restore(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String backup = context.getArgument(BACKUP, String.class);
        try {
            switch (manager.requestRestore(backup)) {
                case STARTED -> {
                    // Everybody is told once it begins
                }
                case BUSY -> sender.sendMessage(translatable("fhr.chat.already-resetting"));
                case NOT_FOUND -> sender.sendMessage(translatable("fhr.chat.backup-not-found", text(backup)));
                case INCOMPLETE -> sender.sendMessage(translatable("fhr.chat.backup-incomplete", text(backup)));
            }
        } catch (IOException e) {
            plugin.getComponentLogger().error(translatable("fhr.log.error.backup-folder"), e);
        }
        return Command.SINGLE_SUCCESS;
    }

    private CompletableFuture<Suggestions> suggestBackups(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        try {
            backups.names().stream().filter(name -> name.startsWith(builder.getRemaining())).forEach(builder::suggest);
        } catch (IOException e) {
            plugin.getComponentLogger().warn(translatable("fhr.log.error.backup-folder"), e);
        }
        return builder.buildFuture();
    }
}
