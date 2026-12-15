package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonDimension;
import com.gugucraft.guguaddons.dungeon.ExtractionPoint;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionData;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;
import com.gugucraft.guguaddons.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Builds a run's room grid (D8): the start room in the centre, extraction rooms on the outer ring, a random tree
 * of rooms with a few loops in between. Rings by Chebyshev distance d from the centre with grid radius R:
 * d = R is the outer ring, d &lt;= ceil(R / 3) the inner ring, the rest the middle ring.
 */
public final class LayoutGenerator {
    private static final int[][] DIRECTIONS = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private record Cell(int x, int z) {
        Cell offset(int dx, int dz) {
            return new Cell(x + dx, z + dz);
        }

        int distance() {
            return Math.max(Math.abs(x), Math.abs(z));
        }
    }

    /** An undirected connection; {@code a} is always west or north of {@code b}. */
    private record Edge(Cell a, Cell b) {
        static Edge of(Cell first, Cell second) {
            boolean ordered = first.x < second.x || (first.x == second.x && first.z < second.z);
            return ordered ? new Edge(first, second) : new Edge(second, first);
        }
    }

    public static final class LayoutException extends Exception {
        public LayoutException(String message) {
            super(message);
        }
    }

    private LayoutGenerator() {
    }

    public static RunLayout generate(ServerLevel level, BlockPos origin, int slot, int runId, RunParams params)
            throws LayoutException {
        ExpeditionTheme theme = ExpeditionData.theme(params.theme());
        long seed = level.getRandom().nextLong() ^ ((long) runId << 32);
        RandomSource random = RandomSource.create(seed);
        StructureTemplateManager manager = level.getServer().getStructureManager();
        Map<ResourceLocation, StructureTemplate> templates = new HashMap<>();

        int size = theme.roomSize();
        int center = (size - 1) / 2;
        int pitch = size + theme.tunnelLength();
        int maxRadius = Math.max(1, (DungeonDimension.SLOT_HALF_EXTENT - size) / pitch);
        int radius = Mth.clamp(params.getInt(RunParams.GRID_RADIUS), 1, Math.min(8, maxRadius));
        BlockPos base = new BlockPos(origin.getX() - center, origin.getY() - 1, origin.getZ() - center);

        // 1. Cells and connections.
        Set<Cell> cells = new LinkedHashSet<>();
        Set<Edge> edges = new HashSet<>();
        Cell start = new Cell(0, 0);
        cells.add(start);
        int exitCount = Mth.clamp(params.getInt(RunParams.EXTRACTION_POINTS), 1, 8);
        List<Cell> exits = pickExits(radius, exitCount, random);
        for (Cell exit : exits) {
            carvePath(start, exit, cells, edges, random);
        }
        int roomsMin = Math.max(1, params.getInt(RunParams.ROOMS_MIN));
        int roomsMax = Math.max(roomsMin, params.getInt(RunParams.ROOMS_MAX));
        int target = Math.min((2 * radius + 1) * (2 * radius + 1), 1 + roomsMin + random.nextInt(roomsMax - roomsMin + 1));
        grow(cells, edges, radius, target, random);
        addLoops(cells, edges, params.get(RunParams.LOOP_CHANCE), random);

        // 2. Objective rooms: middle/outer ring cells that are neither the start nor an exit.
        List<Cell> objectiveCandidates = new ArrayList<>();
        for (Cell cell : cells) {
            if (!cell.equals(start) && !exits.contains(cell) && ring(cell, radius) >= 2) {
                objectiveCandidates.add(cell);
            }
        }
        Map<Cell, String> objectives = new HashMap<>();
        int objectiveCount = Math.max(0, params.getInt(RunParams.OBJECTIVE_ROOMS));
        List<String> objectiveKinds = objectiveKinds(theme, params,
                Math.min(objectiveCount, objectiveCandidates.size()), random);
        for (String objectiveKind : objectiveKinds) {
            objectives.put(objectiveCandidates.remove(random.nextInt(objectiveCandidates.size())), objectiveKind);
        }

        // 3. Pieces.
        List<RunLayout.Piece> pieces = new ArrayList<>();
        List<ExtractionPoint> extractionPoints = new ArrayList<>();
        BlockPos spawn = base.offset(center, theme.doorY(), center);
        double conditionalChance = params.get(RunParams.CONDITIONAL_EXTRACTION_CHANCE);
        int timedCycle = Math.max(20, Mth.floor(params.get(RunParams.TIMED_CYCLE_SECONDS) * 20.0D));
        boolean openExitPlaced = false;
        for (Cell cell : cells) {
            int ring = ring(cell, radius);
            BlockPos cellMin = base.offset(cell.x * pitch, 0, cell.z * pitch);
            RunLayout.Kind kind;
            ExpeditionTheme.RoomEntry entry;
            if (cell.equals(start)) {
                kind = RunLayout.Kind.START;
                entry = choose(theme.start(), ring, random);
            } else if (exits.contains(cell)) {
                kind = RunLayout.Kind.EXTRACTION;
                boolean conditional = openExitPlaced && random.nextDouble() < conditionalChance;
                entry = chooseExit(theme.extractionRooms(), conditional, random);
            } else if (objectives.containsKey(cell)) {
                kind = RunLayout.Kind.OBJECTIVE;
                entry = chooseObjective(theme.objectiveRooms(), objectives.get(cell), ring, random);
            } else {
                kind = RunLayout.Kind.ROOM;
                entry = choose(theme.rooms(), ring, random);
            }
            if (entry == null) {
                entry = choose(theme.rooms(), ring, random);
            }
            if (entry == null) {
                throw new LayoutException("Theme " + theme.id() + " has no room templates");
            }
            StructureTemplate template = template(manager, templates, entry.template());
            Rotation rotation = Rotation.getRandom(random);
            BlockPos zero = template.getZeroPositionWithTransform(cellMin, Mirror.NONE, rotation);
            Vec3i rotated = template.getSize(rotation);
            BoundingBox box = BoundingBox.fromCorners(cellMin, cellMin.offset(rotated.getX() - 1,
                    rotated.getY() - 1, rotated.getZ() - 1));
            pieces.add(new RunLayout.Piece(entry.template(), zero, rotation, box, ring, kind, entry.valuables()));

            if (kind == RunLayout.Kind.START) {
                spawn = cellMin.offset(center, theme.doorY(), center);
            } else if (kind == RunLayout.Kind.EXTRACTION) {
                ExtractionPoint.Condition condition = ExtractionPoint.Condition.parse(entry.condition());
                openExitPlaced |= condition == ExtractionPoint.Condition.NONE;
                BlockPos marker = findMarker(template, zero, rotation, ModBlocks.MARKER_EXTRACTION.get())
                        .orElse(cellMin.offset(center, 0, center));
                extractionPoints.add(new ExtractionPoint(marker, condition, random.nextInt(timedCycle)));
            }
        }

        for (Edge edge : edges) {
            pieces.add(tunnel(theme, manager, templates, base, pitch, center, edge, ring(edge.b, radius) > ring(edge.a,
                    radius) ? ring(edge.b, radius) : ring(edge.a, radius), random));
        }

        List<BoundingBox> seals = new ArrayList<>();
        int doorLow = (theme.doorWidth() - 1) / 2;
        for (Cell cell : cells) {
            BlockPos cellMin = base.offset(cell.x * pitch, 0, cell.z * pitch);
            int y0 = cellMin.getY() + theme.doorY();
            int y1 = y0 + theme.doorHeight() - 1;
            for (int[] dir : DIRECTIONS) {
                if (edges.contains(Edge.of(cell, cell.offset(dir[0], dir[1])))) {
                    continue;
                }
                int fromAlong = center - doorLow;
                int toAlong = fromAlong + theme.doorWidth() - 1;
                if (dir[0] != 0) {
                    int x = dir[0] > 0 ? cellMin.getX() + size - 1 : cellMin.getX();
                    seals.add(new BoundingBox(x, y0, cellMin.getZ() + fromAlong, x, y1, cellMin.getZ() + toAlong));
                } else {
                    int z = dir[1] > 0 ? cellMin.getZ() + size - 1 : cellMin.getZ();
                    seals.add(new BoundingBox(cellMin.getX() + fromAlong, y0, z, cellMin.getX() + toAlong, y1, z));
                }
            }
        }

        // Decor pieces: a missing one only leaves its slots empty.
        for (List<ExpeditionTheme.DecorEntry> pool : theme.decor().values()) {
            for (ExpeditionTheme.DecorEntry entry : pool) {
                if (entry.template() != null && !templates.containsKey(entry.template())) {
                    try {
                        template(manager, templates, entry.template());
                    } catch (LayoutException e) {
                        GuGuAddons.LOGGER.warn("Expedition theme {}: {}", theme.id(), e.getMessage());
                    }
                }
            }
        }

        List<BlockState> ores = pickOres(theme, params.getInt(RunParams.ORE_TYPES), params.tier(), random);
        GuGuAddons.LOGGER.info("Expedition run {}: {} rooms, {} tunnels, radius {}, extraction points {}, "
                + "objective rooms {}", runId, cells.size(), edges.size(), radius, extractionPoints.stream()
                        .map(point -> point.condition() + "@" + point.pos().toShortString()).toList(), objectiveKinds);
        return new RunLayout(runId, slot, seed, theme, params, spawn, List.copyOf(pieces), List.copyOf(seals),
                List.copyOf(extractionPoints), List.copyOf(ores), Map.copyOf(templates));
    }

    /* ---------------------------------------------------------------- grid */

    /** 0 = start, 1 inner, 2 middle, 3 outer. */
    private static int ring(Cell cell, int radius) {
        int d = cell.distance();
        if (d == 0) {
            return 0;
        }
        if (d >= radius) {
            return 3;
        }
        return d <= Mth.ceil(radius / 3.0D) ? 1 : 2;
    }

    /** Outer-ring cells spread around the centre. */
    private static List<Cell> pickExits(int radius, int count, RandomSource random) {
        List<Cell> exits = new ArrayList<>();
        double offset = random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < count; i++) {
            double angle = offset + i * Math.PI * 2.0D / count + (random.nextDouble() - 0.5D) * 0.4D;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double scale = radius / Math.max(Math.abs(cos), Math.abs(sin));
            Cell cell = new Cell(Mth.clamp((int) Math.round(cos * scale), -radius, radius),
                    Mth.clamp((int) Math.round(sin * scale), -radius, radius));
            if (!exits.contains(cell)) {
                exits.add(cell);
            }
        }
        return exits;
    }

    /** A random monotone walk from {@code from} to {@code to}. */
    private static void carvePath(Cell from, Cell to, Set<Cell> cells, Set<Edge> edges, RandomSource random) {
        Cell current = from;
        while (!current.equals(to)) {
            int dx = Integer.signum(to.x - current.x);
            int dz = Integer.signum(to.z - current.z);
            int remainingX = Math.abs(to.x - current.x);
            int remainingZ = Math.abs(to.z - current.z);
            boolean stepX = remainingZ == 0 || (remainingX > 0 && random.nextInt(remainingX + remainingZ) < remainingX);
            Cell next = stepX ? current.offset(dx, 0) : current.offset(0, dz);
            cells.add(next);
            edges.add(Edge.of(current, next));
            current = next;
        }
    }

    private static void grow(Set<Cell> cells, Set<Edge> edges, int radius, int target, RandomSource random) {
        List<Cell> list = new ArrayList<>(cells);
        for (int guard = 0; cells.size() < target && guard < 10000; guard++) {
            Cell from = list.get(random.nextInt(list.size()));
            int[] dir = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
            Cell next = from.offset(dir[0], dir[1]);
            if (next.distance() > radius || cells.contains(next)) {
                continue;
            }
            cells.add(next);
            list.add(next);
            edges.add(Edge.of(from, next));
        }
    }

    private static void addLoops(Set<Cell> cells, Set<Edge> edges, double chance, RandomSource random) {
        for (Cell cell : cells) {
            for (Cell next : new Cell[] { cell.offset(1, 0), cell.offset(0, 1) }) {
                if (cells.contains(next) && random.nextDouble() < chance) {
                    edges.add(Edge.of(cell, next));
                }
            }
        }
    }

    /* ---------------------------------------------------------------- pieces */

    private static RunLayout.Piece tunnel(ExpeditionTheme theme, StructureTemplateManager manager,
            Map<ResourceLocation, StructureTemplate> templates, BlockPos base, int pitch, int center, Edge edge,
            int ring, RandomSource random) throws LayoutException {
        ExpeditionTheme.RoomEntry entry = choose(theme.tunnels(), ring, random);
        if (entry == null) {
            throw new LayoutException("Theme " + theme.id() + " has no tunnel templates");
        }
        StructureTemplate template = template(manager, templates, entry.template());
        int width = template.getSize().getX();
        BlockPos cellMin = base.offset(edge.a.x * pitch, 0, edge.a.z * pitch);
        boolean alongX = edge.b.x != edge.a.x;
        BlockPos footprint;
        Rotation rotation;
        if (alongX) {
            footprint = cellMin.offset(theme.roomSize(), theme.doorY() - 1, center - (width - 1) / 2);
            rotation = random.nextBoolean() ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
        } else {
            footprint = cellMin.offset(center - (width - 1) / 2, theme.doorY() - 1, theme.roomSize());
            rotation = random.nextBoolean() ? Rotation.NONE : Rotation.CLOCKWISE_180;
        }
        BlockPos zero = template.getZeroPositionWithTransform(footprint, Mirror.NONE, rotation);
        Vec3i rotated = template.getSize(rotation);
        BoundingBox box = BoundingBox.fromCorners(footprint, footprint.offset(rotated.getX() - 1, rotated.getY() - 1,
                rotated.getZ() - 1));
        return new RunLayout.Piece(entry.template(), zero, rotation, box, ring, RunLayout.Kind.TUNNEL, "");
    }

    private static StructureTemplate template(StructureTemplateManager manager,
            Map<ResourceLocation, StructureTemplate> cache, ResourceLocation id) throws LayoutException {
        StructureTemplate cached = cache.get(id);
        if (cached != null) {
            return cached;
        }
        Optional<StructureTemplate> template = manager.get(id);
        if (template.isEmpty() || template.get().getSize().getX() == 0) {
            throw new LayoutException("Missing expedition template " + id);
        }
        cache.put(id, template.get());
        return template.get();
    }

    private static Optional<BlockPos> findMarker(StructureTemplate template, BlockPos zero, Rotation rotation,
            Block marker) {
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);
        List<StructureTemplate.StructureBlockInfo> found = template.filterBlocks(zero, settings, marker);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.getFirst().pos());
    }

    @Nullable
    private static ExpeditionTheme.RoomEntry choose(List<ExpeditionTheme.RoomEntry> entries, int ring,
            RandomSource random) {
        List<ExpeditionTheme.RoomEntry> allowed = new ArrayList<>();
        for (ExpeditionTheme.RoomEntry entry : entries) {
            if (ring <= 0 || entry.allows(ring)) {
                allowed.add(entry);
            }
        }
        if (allowed.isEmpty()) {
            allowed.addAll(entries);
        }
        return ExpeditionTheme.pick(allowed, ExpeditionTheme.RoomEntry::weight, random);
    }

    /**
     * Kinds of a run's objective rooms (D8): first the kinds the run guarantees ({@code objective_min.<kind>}, D12),
     * drawn at random when they ask for more rooms than there are, then kinds drawn by
     * {@code objective_weight.<kind>}. Only kinds the theme has rooms for count; a theme without kinds gets empty
     * kinds (any objective room).
     */
    private static List<String> objectiveKinds(ExpeditionTheme theme, RunParams params, int count,
            RandomSource random) {
        List<String> available = new ArrayList<>();
        for (String kind : RunParams.OBJECTIVE_KINDS) {
            if (theme.objectiveRooms().stream().anyMatch(entry -> kind.equals(entry.kind()))) {
                available.add(kind);
            }
        }
        List<String> kinds = new ArrayList<>();
        if (available.isEmpty()) {
            for (int i = 0; i < count; i++) {
                kinds.add("");
            }
            return kinds;
        }
        List<String> guaranteed = new ArrayList<>();
        for (String kind : available) {
            for (int i = params.getInt(RunParams.OBJECTIVE_MIN + kind); i > 0; i--) {
                guaranteed.add(kind);
            }
        }
        while (kinds.size() < count && !guaranteed.isEmpty()) {
            kinds.add(guaranteed.remove(random.nextInt(guaranteed.size())));
        }
        while (kinds.size() < count) {
            String kind = ExpeditionTheme.pick(available,
                    k -> Math.max(0, Mth.floor(params.get(RunParams.OBJECTIVE_WEIGHT + k) * 100.0D)), random);
            kinds.add(kind != null ? kind : available.get(random.nextInt(available.size())));
        }
        return kinds;
    }

    /** An objective room of the given kind (any kind if empty or if the theme has none of it). */
    @Nullable
    private static ExpeditionTheme.RoomEntry chooseObjective(List<ExpeditionTheme.RoomEntry> entries, String kind,
            int ring, RandomSource random) {
        List<ExpeditionTheme.RoomEntry> ofKind = new ArrayList<>();
        for (ExpeditionTheme.RoomEntry entry : entries) {
            if (kind.isEmpty() || kind.equals(entry.kind())) {
                ofKind.add(entry);
            }
        }
        return choose(ofKind.isEmpty() ? entries : ofKind, ring, random);
    }

    @Nullable
    private static ExpeditionTheme.RoomEntry chooseExit(List<ExpeditionTheme.RoomEntry> entries, boolean conditional,
            RandomSource random) {
        List<ExpeditionTheme.RoomEntry> matching = new ArrayList<>();
        for (ExpeditionTheme.RoomEntry entry : entries) {
            boolean isConditional = ExtractionPoint.Condition.parse(entry.condition()) != ExtractionPoint.Condition.NONE;
            if (isConditional == conditional) {
                matching.add(entry);
            }
        }
        if (matching.isEmpty()) {
            matching.addAll(entries);
        }
        return ExpeditionTheme.pick(matching, ExpeditionTheme.RoomEntry::weight, random);
    }

    private static List<BlockState> pickOres(ExpeditionTheme theme, int count, int tier, RandomSource random) {
        List<ExpeditionTheme.Weighted> pool = new ArrayList<>();
        for (ExpeditionTheme.Weighted ore : theme.ores()) {
            if (ore.minTier() <= tier) {
                pool.add(ore);
            }
        }
        List<BlockState> ores = new ArrayList<>();
        while (ores.size() < count && !pool.isEmpty()) {
            ExpeditionTheme.Weighted picked = ExpeditionTheme.pick(pool, ExpeditionTheme.Weighted::weight, random);
            if (picked == null) {
                break;
            }
            pool.remove(picked);
            BuiltInRegistries.BLOCK.getOptional(picked.id()).ifPresent(block -> ores.add(block.defaultBlockState()));
        }
        return ores;
    }
}
