package com.gugucraft.guguaddons.dungeon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.loot.CarriedItems;

import net.minecraft.Util;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * File backups of everything a player carries, taken wherever the expedition moves items around: entering a run,
 * dying in it, extracting (or being settled on login) and logging out inside. A bug or a crash halfway through one
 * of those must never cost items for good, so admins can put a backup back with {@code /gugudungeon backup}.
 * <p>
 * Backups are compressed NBT files in {@code <world>/guguaddons/expedition_backups/<player uuid>/}, named
 * {@code <kind>-<epoch millis>.dat}. Each player keeps the newest {@value #KEEP_PER_KIND} of every kind, none older
 * than {@value #MAX_AGE_DAYS} days. The contents of carried containers are stored with their container, because some
 * (Sophisticated Backpacks) keep their items outside the item stack.
 */
public final class InventoryBackups {
    public enum Kind {
        ENTRY,
        DEATH,
        EXTRACT,
        LOGOUT,
        /** What the player had right before a restore, so a restore can itself be undone. */
        BEFORE_RESTORE;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        @Nullable
        static Kind byId(String id) {
            for (Kind kind : values()) {
                if (kind.id().equals(id)) {
                    return kind;
                }
            }
            return null;
        }
    }

    /** One backup file; {@code name} is the file name without the extension. */
    public record Backup(String name, Kind kind, long time) {
    }

    private static final int KEEP_PER_KIND = 10;
    private static final int MAX_AGE_DAYS = 30;
    private static final long MAX_AGE_MILLIS = MAX_AGE_DAYS * 86_400_000L;
    /** Containers nested deeper than this are stored as plain items. */
    private static final int MAX_DEPTH = 3;
    private static final String SUFFIX = ".dat";
    private static final Pattern NAME = Pattern.compile("([a-z_]+)-(\\d+)");

    private InventoryBackups() {
    }

    /**
     * Snapshots the player now and writes the file in the background. Never throws: a failed backup is logged and
     * must not stop the action it guards.
     *
     * @return the backup's name, or null if it could not be taken
     */
    @Nullable
    public static String create(ServerPlayer player, Kind kind) {
        long time = System.currentTimeMillis();
        String name = kind.id() + "-" + time;
        CompoundTag tag;
        try {
            tag = snapshot(player, kind, time);
        } catch (RuntimeException e) {
            GuGuAddons.LOGGER.error("Failed to take a {} inventory backup of {}", kind.id(),
                    player.getGameProfile().getName(), e);
            return null;
        }
        Path dir = directory(player.server, player.getUUID());
        Util.ioPool().execute(() -> {
            try {
                Files.createDirectories(dir);
                NbtIo.writeCompressed(tag, dir.resolve(name + SUFFIX));
                prune(dir, kind);
            } catch (IOException e) {
                GuGuAddons.LOGGER.error("Failed to write inventory backup {} to {}", name, dir, e);
            }
        });
        return name;
    }

    /** The player's backups, newest first. */
    public static List<Backup> list(MinecraftServer server, UUID playerId) {
        try {
            return list(directory(server, playerId));
        } catch (IOException e) {
            GuGuAddons.LOGGER.error("Failed to list inventory backups of {}", playerId, e);
            return List.of();
        }
    }

    /**
     * Replaces everything the player carries (inventory, Curios, container contents, experience) with the backup.
     * What they had before is backed up first as {@link Kind#BEFORE_RESTORE}; items that no longer fit anywhere are
     * given (or dropped) like normal pickups.
     *
     * @return the name of that new backup, or null if it could not be taken
     */
    @Nullable
    public static String restore(ServerPlayer player, String name) throws IOException {
        Path file = directory(player.server, player.getUUID()).resolve(name + SUFFIX);
        if (parse(name + SUFFIX).isEmpty() || !Files.isRegularFile(file)) {
            throw new NoSuchFileException(name);
        }
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        String before = create(player, Kind.BEFORE_RESTORE);
        HolderLookup.Provider registries = player.registryAccess();
        List<ItemStack> leftovers = new ArrayList<>();

        Inventory inventory = player.getInventory();
        inventory.clearContent();
        for (Tag raw : tag.getList("Inventory", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            ItemStack stack = build(entry, registries, leftovers);
            int slot = entry.getInt("Slot");
            if (stack.isEmpty()) {
                continue;
            }
            if (slot >= 0 && slot < inventory.getContainerSize()) {
                inventory.setItem(slot, stack);
            } else {
                leftovers.add(stack);
            }
        }
        ListTag curiosEntries = tag.getList("Curios", Tag.TAG_COMPOUND);
        IItemHandler curios = player.getCapability(CarriedItems.CURIOS_ITEM_HANDLER);
        if (curios != null) {
            fill(curios, curiosEntries, registries, leftovers);
        } else {
            for (Tag raw : curiosEntries) {
                addIfPresent(leftovers, build((CompoundTag) raw, registries, leftovers));
            }
        }
        player.experienceProgress = tag.getFloat("XpProgress");
        player.totalExperience = tag.getInt("XpTotal");
        player.setExperienceLevels(tag.getInt("XpLevel"));

        for (ItemStack stack : leftovers) {
            inventory.placeItemBackInInventory(stack);
        }
        inventory.setChanged();
        GuGuAddons.LOGGER.info("Restored inventory backup {} to {} (previous items saved as {})", name,
                player.getGameProfile().getName(), before);
        return before;
    }

    /** Deletes backups older than the age limit of every player, in the background. */
    public static void sweepOld(MinecraftServer server) {
        Path root = root(server);
        Util.ioPool().execute(() -> {
            if (!Files.isDirectory(root)) {
                return;
            }
            long cutoff = System.currentTimeMillis() - MAX_AGE_MILLIS;
            List<Path> players;
            try (Stream<Path> dirs = Files.list(root)) {
                players = dirs.filter(Files::isDirectory).toList();
            } catch (IOException e) {
                GuGuAddons.LOGGER.warn("Failed to list inventory backups in {}", root, e);
                return;
            }
            for (Path dir : players) {
                try {
                    for (Backup backup : list(dir)) {
                        if (backup.time() < cutoff) {
                            Files.deleteIfExists(dir.resolve(backup.name() + SUFFIX));
                        }
                    }
                } catch (IOException e) {
                    GuGuAddons.LOGGER.warn("Failed to clean old inventory backups in {}", dir, e);
                }
            }
        });
    }

    /* ---------------------------------------------------------------- snapshot */

    private static CompoundTag snapshot(ServerPlayer player, Kind kind, long time) {
        HolderLookup.Provider registries = player.registryAccess();
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 1);
        tag.putString("Kind", kind.id());
        tag.putLong("Time", time);
        tag.putString("Name", player.getGameProfile().getName());
        tag.putString("Dimension", player.level().dimension().location().toString());
        tag.putString("Pos", player.blockPosition().toShortString());
        tag.putInt("XpLevel", player.experienceLevel);
        tag.putFloat("XpProgress", player.experienceProgress);
        tag.putInt("XpTotal", player.totalExperience);

        ListTag inventory = new ListTag();
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) {
                inventory.add(entry(slot, stack, registries, 1));
            }
        }
        tag.put("Inventory", inventory);
        IItemHandler curios = player.getCapability(CarriedItems.CURIOS_ITEM_HANDLER);
        if (curios != null) {
            tag.put("Curios", entries(curios, registries, 1));
        }
        return tag;
    }

    private static ListTag entries(IItemHandler handler, HolderLookup.Provider registries, int depth) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                list.add(entry(slot, stack, registries, depth));
            }
        }
        return list;
    }

    private static CompoundTag entry(int slot, ItemStack stack, HolderLookup.Provider registries, int depth) {
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", slot);
        // The item codec rejects counts above 99, which backpacks with stack upgrades exceed: store it separately.
        entry.put("Item", stack.copyWithCount(1).save(registries));
        entry.putInt("Count", stack.getCount());
        if (depth <= MAX_DEPTH) {
            IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
            if (handler != null) {
                ListTag contents = entries(handler, registries, depth + 1);
                if (!contents.isEmpty()) {
                    entry.put("Contents", contents);
                }
            }
        }
        return entry;
    }

    /* ---------------------------------------------------------------- restore */

    /** Rebuilds a stack and fills its contents before it is placed anywhere. Empty if the item no longer exists. */
    private static ItemStack build(CompoundTag entry, HolderLookup.Provider registries, List<ItemStack> leftovers) {
        ItemStack stack = ItemStack.parseOptional(registries, entry.getCompound("Item"));
        if (stack.isEmpty()) {
            return stack;
        }
        stack.setCount(Math.max(1, entry.getInt("Count")));
        ListTag contents = entry.getList("Contents", Tag.TAG_COMPOUND);
        if (!contents.isEmpty()) {
            IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
            if (handler != null) {
                fill(handler, contents, registries, leftovers);
            } else {
                for (Tag raw : contents) {
                    addIfPresent(leftovers, build((CompoundTag) raw, registries, leftovers));
                }
            }
        }
        return stack;
    }

    /** Empties the handler, then puts the backed-up stacks back into their slots. */
    private static void fill(IItemHandler handler, ListTag entries, HolderLookup.Provider registries,
            List<ItemStack> leftovers) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            clearSlot(handler, slot);
        }
        for (Tag raw : entries) {
            CompoundTag entry = (CompoundTag) raw;
            ItemStack stack = build(entry, registries, leftovers);
            if (stack.isEmpty()) {
                continue;
            }
            int slot = entry.getInt("Slot");
            ItemStack rest = stack;
            if (slot >= 0 && slot < handler.getSlots()) {
                if (handler instanceof IItemHandlerModifiable modifiable) {
                    modifiable.setStackInSlot(slot, stack);
                    rest = ItemStack.EMPTY;
                } else {
                    rest = handler.insertItem(slot, stack, false);
                }
            }
            if (!rest.isEmpty()) {
                rest = ItemHandlerHelper.insertItem(handler, rest, false);
            }
            addIfPresent(leftovers, rest);
        }
    }

    private static void clearSlot(IItemHandler handler, int slot) {
        if (handler instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(slot, ItemStack.EMPTY);
            return;
        }
        for (int guard = 0; guard < 256; guard++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.isEmpty() || handler.extractItem(slot, inSlot.getCount(), false).isEmpty()) {
                return;
            }
        }
    }

    private static void addIfPresent(List<ItemStack> list, ItemStack stack) {
        if (!stack.isEmpty()) {
            list.add(stack);
        }
    }

    /* ---------------------------------------------------------------- files */

    private static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("guguaddons").resolve("expedition_backups");
    }

    private static Path directory(MinecraftServer server, UUID playerId) {
        return root(server).resolve(playerId.toString());
    }

    private static List<Backup> list(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<Backup> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            files.forEach(path -> parse(path.getFileName().toString()).ifPresent(result::add));
        }
        result.sort(Comparator.comparingLong(Backup::time).reversed());
        return result;
    }

    private static Optional<Backup> parse(String fileName) {
        if (!fileName.endsWith(SUFFIX)) {
            return Optional.empty();
        }
        String name = fileName.substring(0, fileName.length() - SUFFIX.length());
        Matcher matcher = NAME.matcher(name);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Kind kind = Kind.byId(matcher.group(1));
        if (kind == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Backup(name, kind, Long.parseLong(matcher.group(2))));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Keeps the newest {@link #KEEP_PER_KIND} backups of the kind that are within the age limit. */
    private static void prune(Path dir, Kind kind) throws IOException {
        long cutoff = System.currentTimeMillis() - MAX_AGE_MILLIS;
        int kept = 0;
        for (Backup backup : list(dir)) {
            if (backup.kind() != kind) {
                continue;
            }
            if (kept < KEEP_PER_KIND && backup.time() >= cutoff) {
                kept++;
            } else {
                Files.deleteIfExists(dir.resolve(backup.name() + SUFFIX));
            }
        }
    }
}
