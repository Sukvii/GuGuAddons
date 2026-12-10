package com.gugucraft.guguaddons.stats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonRun;
import com.gugucraft.guguaddons.dungeon.RunMember;
import com.gugucraft.guguaddons.dungeon.RunParams;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Per-run record (D17): when a run closes, one JSON line goes to {@code <world>/guguaddons/stats/expedition_runs.jsonl}
 * with the run's tier, theme, modifiers and members, and each member's outcome, time inside and exit. Read by the
 * analysis script in the work folder ({@code expedition/numbers/report.py}). Stays on the server; only for tuning.
 */
public final class RunRecords {
    /** Everyone left (extracted or died) before the timer ran out. */
    public static final String END_FINISHED = "finished";
    /** The timer ran out. */
    public static final String END_TIMEOUT = "timeout";
    /** The run was still open when the server stopped; settled at the next start. */
    public static final String END_RESTART = "restart";

    /** Exit of a member who used the paid extraction terminal. */
    public static final String EXIT_PAID = "paid";
    /** Exit of a member extracted by an admin command. */
    public static final String EXIT_COMMAND = "command";

    static final int VERSION = 1;
    private static final String FILE = "expedition_runs.jsonl";
    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();

    private RunRecords() {
    }

    static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(GuGuAddons.MODID).resolve("stats");
    }

    /** Appends the record of a run that is closing; {@code now} is the game time it closes at. */
    public static void append(MinecraftServer server, DungeonRun run, long now, String end) {
        JsonObject record = toJson(run, now, end);
        Path file = folder(server).resolve(FILE);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(record) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            GuGuAddons.LOGGER.error("Failed to write the record of dungeon run {} to {}", run.id(), file, e);
        }
    }

    static JsonObject toJson(DungeonRun run, long now, String end) {
        JsonObject record = new JsonObject();
        record.addProperty("v", VERSION);
        record.addProperty("run", run.id());
        record.addProperty("team", run.teamId() == null ? null : run.teamId().toString());
        record.addProperty("tier", run.params().tier());
        record.addProperty("theme", run.params().theme().toString());
        JsonArray modifiers = new JsonArray();
        for (ResourceLocation modifier : run.modifiers()) {
            modifiers.add(modifier.toString());
        }
        record.add("modifiers", modifiers);
        record.addProperty("started_at", isoTime(run.startedAt()));
        record.addProperty("ended_at", isoTime(System.currentTimeMillis()));
        record.addProperty("end", end);
        record.addProperty("duration_s", seconds(now - run.startTick()));
        // The run's time limit from its params (tier and modifiers), unaffected by admin time changes.
        record.addProperty("limit_s", seconds(run.params().durationTicks()));
        record.addProperty("players", run.members().size());
        int paidPrice = Math.max(0, run.params().getInt(RunParams.PAID_EXTRACTION_PRICE));
        JsonArray members = new JsonArray();
        for (RunMember member : run.members()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("uuid", member.playerId().toString());
            entry.addProperty("name", member.name());
            RunMember.Outcome outcome = member.outcome();
            entry.addProperty("outcome", outcome == null ? null : outcome.name().toLowerCase(Locale.ROOT));
            entry.addProperty("exit", member.exit());
            entry.addProperty("paid", EXIT_PAID.equals(member.exit()) ? paidPrice : 0);
            long endTick = member.endTick() >= 0 ? member.endTick() : now;
            entry.addProperty("time_s", seconds(endTick - run.startTick()));
            entry.addProperty("play_time_s", seconds(member.playTicksAtStart()));
            members.add(entry);
        }
        record.add("members", members);
        return record;
    }

    private static long seconds(long ticks) {
        return Math.max(0L, ticks) / 20L;
    }

    static String isoTime(long epochMillis) {
        return OffsetDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()).withNano(0)
                .toString();
    }
}
