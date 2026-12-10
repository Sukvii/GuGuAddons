package com.gugucraft.guguaddons.stats;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.gugucraft.guguaddons.GuGuAddons;
import com.mojang.authlib.GameProfile;

import dev.ithundxr.createnumismatics.content.coins.CoinItem;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Pack-wide currency flow (D17), summed by player, source and day: one file per day,
 * {@code <world>/guguaddons/stats/currency/<yyyy-MM-dd>.json}. Amounts are in spurs; income is positive, spending
 * negative, and a refund is a positive amount on the source it refunds (so a source's {@code net} is what it really
 * moved). Each player also gets their online time for the day, so the analysis script can work out hourly income.
 * Trades between players (shops, transfers) are only money changing hands and are not recorded.
 * <p>
 * Nothing runs on a timer: an amount is added in memory when it happens, online time is added from login to logout,
 * and the files are written together with the game's own saves (autosave, {@code /save-all}, shutdown), only when
 * something changed.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class CurrencyLog {
    /* Income. */
    public static final String SELLING_GAME = "selling_game";
    /** Sales by a counter's employee: no player involved, recorded under the counter (see {@link #recordOther}). */
    public static final String SELLING_GAME_EMPLOYEE = "selling_game_employee";
    public static final String FARM_MARKET = "farm_market";
    /** Coin rewards from quest chapters other than the farm market. */
    public static final String QUEST_REWARD = "quest_reward";
    public static final String EXPEDITION_BUYER = "expedition_buyer";
    /* Both ways. */
    /** The system stock market: buys negative; sells and forced liquidations positive; holding fees negative. */
    public static final String STOCK_MARKET = "stock_market";
    /* Spending. */
    public static final String PAID_EXTRACTION = "paid_extraction";
    public static final String CHUNK_CLAIM = "chunk_claim";
    public static final String PROCUREMENT = "procurement";
    public static final String SKILL_RESPEC = "skill_respec";

    private static final Pattern SOURCE = Pattern.compile("[a-z0-9_]+");
    private static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Map<LocalDate, Day> DAYS = new HashMap<>();
    /** Online players, with the time (epoch millis) their online time was last added up to. */
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private CurrencyLog() {
    }

    /** Records money a player received (positive) or paid (negative) through {@code source}. */
    public static void record(ServerPlayer player, String source, long amount) {
        if (amount == 0L || !validSource(source)) {
            return;
        }
        Account account = today(player.server).player(player.getUUID());
        account.name = player.getGameProfile().getName();
        account.add(source, amount);
    }

    /** Same as {@link #record(ServerPlayer, String, long)} for a player who may be offline. */
    public static void recordById(MinecraftServer server, UUID playerId, String source, long amount) {
        if (amount == 0L || !validSource(source)) {
            return;
        }
        Account account = today(server).player(playerId);
        if (account.name == null) {
            account.name = nameOf(server, playerId);
        }
        account.add(source, amount);
    }

    /**
     * Records money that belongs to no player, e.g. a selling counter's employee. {@code key} identifies the
     * payee (such as {@code employee@<dimension>/<x>,<y>,<z>}), {@code name} is shown in the report.
     */
    public static void recordOther(MinecraftServer server, String key, String name, String source, long amount) {
        if (amount == 0L || !validSource(source) || key.isEmpty()) {
            return;
        }
        Account account = today(server).other(key);
        account.name = name;
        account.add(source, amount);
    }

    /** Value in spurs of a stack of Numismatics coins, or 0 for anything else. */
    public static long coinValue(ItemStack stack) {
        return stack.getItem() instanceof CoinItem coin ? (long) coin.coin.value * stack.getCount() : 0L;
    }

    private static boolean validSource(String source) {
        if (source != null && SOURCE.matcher(source).matches()) {
            return true;
        }
        GuGuAddons.LOGGER.warn("Currency log: ignoring an amount with the invalid source '{}'", source);
        return false;
    }

    private static String nameOf(MinecraftServer server, UUID playerId) {
        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        GameProfileCache cache = server.getProfileCache();
        if (cache != null) {
            GameProfile profile = cache.get(playerId).orElse(null);
            if (profile != null) {
                return profile.getName();
            }
        }
        return playerId.toString();
    }

    /* ---------------------------------------------------------------- events */

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SESSIONS.put(player.getUUID(), new Session(player.getGameProfile().getName(), System.currentTimeMillis()));
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Session session = SESSIONS.remove(player.getUUID());
            if (session != null) {
                creditOnline(player.server, player.getUUID(), session.name, session.since, System.currentTimeMillis());
            }
        }
    }

    /**
     * Writes with the overworld's save. At shutdown the players are logged out before the worlds are saved, so their
     * last sessions are in that write.
     */
    @SubscribeEvent
    public static void onLevelSave(LevelEvent.Save event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            flush(level.getServer());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        // Normally a no-op: the shutdown save already wrote everything.
        flush(event.getServer());
        DAYS.clear();
        SESSIONS.clear();
    }

    /** Adds online time to every day the span touches (a session can run past midnight). */
    private static void creditOnline(MinecraftServer server, UUID playerId, String name, long from, long to) {
        ZoneId zone = ZoneId.systemDefault();
        while (from < to) {
            LocalDate date = Instant.ofEpochMilli(from).atZone(zone).toLocalDate();
            long end = Math.min(to, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            Account account = day(server, date).player(playerId);
            account.name = name;
            account.onlineMillis += end - from;
            from = end;
        }
    }

    /* ---------------------------------------------------------------- storage */

    private static Path folder(MinecraftServer server) {
        return RunRecords.folder(server).resolve("currency");
    }

    private static Day today(MinecraftServer server) {
        return day(server, LocalDate.now());
    }

    private static Day day(MinecraftServer server, LocalDate date) {
        Day day = DAYS.get(date);
        if (day == null) {
            day = load(server, date);
            DAYS.put(date, day);
        }
        return day;
    }

    /**
     * Brings the online time of players still online up to now (so a crash loses at most one save interval), writes
     * every changed day, then forgets the days before today (they get no more entries).
     */
    private static void flush(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
            Session session = entry.getValue();
            creditOnline(server, entry.getKey(), session.name, session.since, now);
            session.since = now;
        }
        LocalDate today = LocalDate.now();
        Iterator<Map.Entry<LocalDate, Day>> it = DAYS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LocalDate, Day> entry = it.next();
            Day day = entry.getValue();
            if (day.dirty) {
                save(server, day);
            }
            if (entry.getKey().isBefore(today) && !day.dirty) {
                it.remove();
            }
        }
    }

    private static Day load(MinecraftServer server, LocalDate date) {
        Day day = new Day(date);
        Path file = folder(server).resolve(date + ".json");
        if (!Files.isRegularFile(file)) {
            return day;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            readAccounts(root.getAsJsonObject("players"), day.players);
            readAccounts(root.getAsJsonObject("others"), day.others);
        } catch (IOException | RuntimeException e) {
            GuGuAddons.LOGGER.error("Failed to read the currency log {}; today's entries start over in memory", file,
                    e);
        }
        return day;
    }

    private static void readAccounts(@Nullable JsonObject json, Map<String, Account> into) {
        if (json == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonObject object = entry.getValue().getAsJsonObject();
            Account account = new Account();
            account.name = object.has("name") ? object.get("name").getAsString() : entry.getKey();
            account.onlineMillis = object.has("online_s") ? object.get("online_s").getAsLong() * 1000L : 0L;
            JsonObject sources = object.getAsJsonObject("sources");
            if (sources != null) {
                for (Map.Entry<String, JsonElement> source : sources.entrySet()) {
                    JsonObject totals = source.getValue().getAsJsonObject();
                    account.sources.put(source.getKey(),
                            new long[] { totals.get("net").getAsLong(), totals.get("count").getAsLong() });
                }
            }
            into.put(entry.getKey(), account);
        }
    }

    private static void save(MinecraftServer server, Day day) {
        JsonObject root = new JsonObject();
        root.addProperty("v", VERSION);
        root.addProperty("day", day.date.toString());
        root.add("players", writeAccounts(day.players, true));
        root.add("others", writeAccounts(day.others, false));
        Path folder = folder(server);
        Path file = folder.resolve(day.date + ".json");
        Path temp = folder.resolve(day.date + ".json.tmp");
        try {
            Files.createDirectories(folder);
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            day.dirty = false;
        } catch (IOException e) {
            GuGuAddons.LOGGER.error("Failed to write the currency log {}", file, e);
        }
    }

    private static JsonObject writeAccounts(Map<String, Account> accounts, boolean players) {
        JsonObject json = new JsonObject();
        for (Map.Entry<String, Account> entry : accounts.entrySet()) {
            Account account = entry.getValue();
            JsonObject object = new JsonObject();
            object.addProperty("name", account.name);
            if (players) {
                object.addProperty("online_s", account.onlineMillis / 1000L);
            }
            JsonObject sources = new JsonObject();
            for (Map.Entry<String, long[]> source : account.sources.entrySet()) {
                JsonObject totals = new JsonObject();
                totals.addProperty("net", source.getValue()[0]);
                totals.addProperty("count", source.getValue()[1]);
                sources.add(source.getKey(), totals);
            }
            object.add("sources", sources);
            json.add(entry.getKey(), object);
        }
        return json;
    }

    private static final class Day {
        final LocalDate date;
        /** By player UUID. */
        final Map<String, Account> players = new LinkedHashMap<>();
        /** By free-form key (counter employees and the like). */
        final Map<String, Account> others = new LinkedHashMap<>();
        boolean dirty;

        Day(LocalDate date) {
            this.date = date;
        }

        Account player(UUID playerId) {
            dirty = true;
            return players.computeIfAbsent(playerId.toString(), ignored -> new Account());
        }

        Account other(String key) {
            dirty = true;
            return others.computeIfAbsent(key, ignored -> new Account());
        }
    }

    private static final class Session {
        final String name;
        long since;

        Session(String name, long since) {
            this.name = name;
            this.since = since;
        }
    }

    private static final class Account {
        @Nullable
        String name;
        long onlineMillis;
        /** Source to {net amount, number of entries}. */
        final Map<String, long[]> sources = new LinkedHashMap<>();

        void add(String source, long amount) {
            long[] totals = sources.computeIfAbsent(source, ignored -> new long[2]);
            totals[0] += amount;
            totals[1]++;
        }
    }
}
