package com.gugucraft.guguaddons.dungeon;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.stats.RunRecords;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /gugudungeon}: admin and testing commands (permission level 2). {@code /expedition giveup}: for every
 * player, a downed player dies at once instead of waiting (D15).
 */
public final class DungeonCommands {
    private static final DateTimeFormatter BACKUP_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private DungeonCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("gugudungeon")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("start")
                        .executes(ctx -> start(ctx, 1))
                        .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> start(ctx, IntegerArgumentType.getInteger(ctx, "tier")))))
                .then(Commands.literal("list").executes(DungeonCommands::list))
                .then(Commands.literal("preview")
                        .executes(ctx -> preview(ctx, 1))
                        .then(Commands.argument("tier", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> preview(ctx, IntegerArgumentType.getInteger(ctx, "tier")))))
                .then(Commands.literal("extract")
                        .executes(ctx -> extract(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> extract(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("down")
                        .executes(ctx -> down(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> down(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("time")
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                                .executes(ctx -> setTime(ctx, ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "seconds")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> setTime(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "seconds"))))))
                .then(Commands.literal("backup")
                        .then(Commands.literal("list")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> listBackups(ctx, EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("restore")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .suggests(DungeonCommands::suggestBackups)
                                                .executes(ctx -> restoreBackup(ctx,
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        StringArgumentType.getString(ctx, "name"))))))));
        dispatcher.register(Commands.literal("expedition")
                .then(Commands.literal("giveup").executes(DungeonCommands::giveUp)));
    }

    /** Downs a player inside a run as a lethal hit would, whether or not anyone could help (testing). */
    private static int down(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        if (!DungeonDowned.forceDown(player)) {
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.down.failed",
                    player.getDisplayName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.down.done",
                player.getDisplayName()), true);
        return 1;
    }

    private static int giveUp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!DungeonDowned.giveUp(player)) {
            ctx.getSource().sendFailure(Component.translatable("message.guguaddons.expedition.downed.not_down"));
            return 0;
        }
        return 1;
    }

    /** Starts a run for the executing player alone, skipping the entrance countdown. */
    private static int start(CommandContext<CommandSourceStack> ctx, int tier) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<Component> problem = DungeonManager.entryProblem(player);
        if (problem.isPresent()) {
            ctx.getSource().sendFailure(problem.get());
            return 0;
        }
        DungeonRun run = DungeonManager.startRun(player.server, null, List.of(player), tier, List.of());
        return run == null ? 0 : 1;
    }

    /** Generates a map in a fresh slot without starting a run, for builders to look at. */
    private static int preview(CommandContext<CommandSourceStack> ctx, int tier) {
        BlockPos spawn = DungeonManager.previewLayout(ctx.getSource().getServer(), tier);
        if (spawn == null) {
            ctx.getSource().sendFailure(Component.translatable("message.guguaddons.expedition.start.failed"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.preview", tier,
                spawn.getX(), spawn.getY(), spawn.getZ()), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        DungeonSavedData data = DungeonSavedData.get(server);
        long now = DungeonManager.now(server);
        if (data.runs().isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.list.empty"), false);
            return 0;
        }
        for (DungeonRun run : data.runs()) {
            StringBuilder members = new StringBuilder();
            for (RunMember member : run.members()) {
                if (!members.isEmpty()) {
                    members.append(", ");
                }
                members.append(member.name()).append('(').append(member.state().name().toLowerCase()).append(')');
            }
            Component line = Component.translatable("command.guguaddons.expedition.list.entry", run.id(), run.slot(),
                    run.params().tier(), DungeonManager.formatTime(run.remainingTicks(now)), members.toString(),
                    run.spawn().getX(), run.spawn().getY(), run.spawn().getZ());
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return data.runs().size();
    }

    private static int extract(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        DungeonRun run = DungeonManager.activeRunOf(player);
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null) {
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.not_in_run",
                    player.getDisplayName()));
            return 0;
        }
        DungeonManager.extract(DungeonSavedData.get(player.server), run, member, player, RunRecords.EXIT_COMMAND);
        return 1;
    }

    private static int setTime(CommandContext<CommandSourceStack> ctx, ServerPlayer player, int seconds) {
        DungeonRun run = DungeonManager.runOf(player);
        if (run == null) {
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.not_in_run",
                    player.getDisplayName()));
            return 0;
        }
        DungeonManager.setRemaining(player.server, run, seconds * 20);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.time.set", run.id(),
                DungeonManager.formatTime(seconds * 20)).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    /** Lists the player's inventory backups; each line fills in the restore command when clicked. */
    private static int listBackups(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        List<InventoryBackups.Backup> backups = InventoryBackups.list(player.server, player.getUUID());
        if (backups.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.backup.list.empty",
                    player.getDisplayName()), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.backup.list.header",
                player.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
        String playerName = player.getGameProfile().getName();
        for (InventoryBackups.Backup backup : backups) {
            String command = "/gugudungeon backup restore " + playerName + " " + backup.name();
            Component line = Component.translatable("command.guguaddons.expedition.backup.list.entry", backup.name(),
                    Component.translatable("command.guguaddons.expedition.backup.kind." + backup.kind().id()),
                    BACKUP_TIME.format(Instant.ofEpochMilli(backup.time())))
                    .withStyle(style -> style.withColor(ChatFormatting.YELLOW)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("command.guguaddons.expedition.backup.list.hover"))));
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return backups.size();
    }

    private static int restoreBackup(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String name) {
        if (player.isDeadOrDying()) {
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.backup.dead",
                    player.getDisplayName()));
            return 0;
        }
        String before;
        try {
            before = InventoryBackups.restore(player, name);
        } catch (NoSuchFileException e) {
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.backup.not_found",
                    player.getDisplayName(), name));
            return 0;
        } catch (IOException | RuntimeException e) {
            GuGuAddons.LOGGER.error("Failed to restore inventory backup {} to {}", name,
                    player.getGameProfile().getName(), e);
            ctx.getSource().sendFailure(Component.translatable("command.guguaddons.expedition.backup.failed", name,
                    String.valueOf(e.getMessage())));
            return 0;
        }
        String saved = before == null ? "-" : before;
        ctx.getSource().sendSuccess(() -> Component.translatable("command.guguaddons.expedition.backup.restored",
                name, player.getDisplayName(), saved).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static CompletableFuture<Suggestions> suggestBackups(CommandContext<CommandSourceStack> ctx,
            SuggestionsBuilder builder) {
        try {
            ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
            return SharedSuggestionProvider.suggest(InventoryBackups.list(player.server, player.getUUID()).stream()
                    .map(InventoryBackups.Backup::name), builder);
        } catch (CommandSyntaxException e) {
            return builder.buildFuture();
        }
    }
}
