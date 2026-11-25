package com.gugucraft.guguaddons.dungeon;

import java.util.List;
import java.util.Optional;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** {@code /gugudungeon}: admin and testing commands (permission level 2). */
public final class DungeonCommands {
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
                .then(Commands.literal("time")
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                                .executes(ctx -> setTime(ctx, ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "seconds")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> setTime(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "seconds")))))));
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
        DungeonManager.extract(DungeonSavedData.get(player.server), run, member, player);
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
}
