package com.gugucraft.guguaddons.block.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.gugucraft.guguaddons.block.custom.expedition.ExpeditionCrateBlock;
import com.gugucraft.guguaddons.dungeon.DungeonMobs;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;
import com.gugucraft.guguaddons.dungeon.loot.SearchContainer;
import com.gugucraft.guguaddons.menu.ExpeditionCrateMenu;
import com.gugucraft.guguaddons.registry.ModBlockEntities;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Expedition container (D11). Settings come from the marker processor; loot is rolled from
 * {@code <loot>/tier_<n>} (falling back to {@code <loot>}) on first opening and placed in random slots, then searched
 * through a {@link SearchContainer}. Some containers are trapped.
 */
public class ExpeditionCrateBlockEntity extends BlockEntity implements MenuProvider {
    public static final int SIZE = SearchContainer.SIZE;

    public enum Trap {
        NONE,
        EXPLOSION,
        MOBS,
        POISON
    }

    private final SearchContainer contents = new SearchContainer(
            player -> Container.stillValidBlockEntity(this, player));
    private int runId;
    private int tier = 1;
    private ResourceLocation lootTable;
    private float revealMultiplier = 1.0F;
    private long seed;
    private Trap trap = Trap.NONE;
    private boolean generated;

    public ExpeditionCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXPEDITION_CRATE.get(), pos, state);
        contents.addListener(container -> setChanged());
    }

    /* ---------------------------------------------------------------- opening */

    public void open(ServerPlayer player) {
        if (!generated) {
            generate(player);
            springTrap(player);
        }
        player.openMenu(this, buf -> buf.writeBlockPos(worldPosition));
    }

    private void generate(ServerPlayer player) {
        generated = true;
        BlockState state = getBlockState();
        if (level != null && state.hasProperty(ExpeditionCrateBlock.OPEN) && !state.getValue(ExpeditionCrateBlock.OPEN)) {
            level.setBlock(worldPosition, state.setValue(ExpeditionCrateBlock.OPEN, true), Block.UPDATE_CLIENTS);
        }
        if (!(level instanceof ServerLevel serverLevel) || lootTable == null) {
            setChanged();
            return;
        }
        LootTable table = table(serverLevel, lootTable.withSuffix("/tier_" + tier));
        if (table == LootTable.EMPTY) {
            table = table(serverLevel, lootTable);
        }
        LootParams params = new LootParams.Builder(serverLevel)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(worldPosition))
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.CHEST);
        List<ItemStack> loot = table.getRandomItems(params, seed);
        // Loot functions may drop an item (expedition_material with no fitting material).
        loot.removeIf(ItemStack::isEmpty);
        RandomSource random = RandomSource.create(seed);
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            slots.add(i);
        }
        net.minecraft.Util.shuffle(slots, random);
        for (int i = 0; i < loot.size() && i < SIZE; i++) {
            ItemStack stack = loot.get(i);
            LootMarks.mark(stack, runId);
            contents.setItem(slots.get(i), stack);
        }
        contents.beginSearch(revealMultiplier);
    }

    private static LootTable table(ServerLevel level, ResourceLocation id) {
        return level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }

    private void springTrap(ServerPlayer player) {
        if (trap == Trap.NONE || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        Trap sprung = trap;
        trap = Trap.NONE;
        setChanged();
        player.displayClientMessage(Component.translatable("message.guguaddons.expedition.trap."
                + sprung.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.RED), true);
        Vec3 center = Vec3.atCenterOf(worldPosition);
        switch (sprung) {
            case EXPLOSION -> serverLevel.explode(null, center.x, center.y + 0.5D, center.z, 2.5F,
                    Level.ExplosionInteraction.NONE);
            case MOBS -> DungeonMobs.spawnTrapMobs(serverLevel, worldPosition, player, 2);
            case POISON -> {
                AreaEffectCloud cloud = new AreaEffectCloud(serverLevel, center.x, center.y, center.z);
                cloud.setRadius(3.0F);
                cloud.setDuration(160);
                cloud.setRadiusPerTick(-0.005F);
                cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
                serverLevel.addFreshEntity(cloud);
            }
            default -> {
            }
        }
    }

    /* ---------------------------------------------------------------- searching */

    public void serverTick() {
        if (generated && level != null) {
            contents.tick(level, Vec3.atCenterOf(worldPosition));
        }
    }

    /* ---------------------------------------------------------------- settings */

    /** Called through block entity NBT by the marker processor. */
    public static CompoundTag settings(int runId, int tier, ResourceLocation lootTable, float revealMultiplier,
            long seed, Trap trap) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("RunId", runId);
        tag.putInt("Tier", tier);
        tag.putString("LootTable", lootTable.toString());
        tag.putFloat("Reveal", revealMultiplier);
        tag.putLong("Seed", seed);
        tag.putString("Trap", trap.name());
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        runId = tag.getInt("RunId");
        tier = Math.max(1, tag.getInt("Tier"));
        lootTable = ResourceLocation.tryParse(tag.getString("LootTable"));
        revealMultiplier = tag.contains("Reveal") ? tag.getFloat("Reveal") : 1.0F;
        seed = tag.getLong("Seed");
        try {
            trap = Trap.valueOf(tag.getString("Trap"));
        } catch (IllegalArgumentException e) {
            trap = Trap.NONE;
        }
        generated = tag.getBoolean("Generated");
        contents.load(tag, registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("RunId", runId);
        tag.putInt("Tier", tier);
        if (lootTable != null) {
            tag.putString("LootTable", lootTable.toString());
        }
        tag.putFloat("Reveal", revealMultiplier);
        tag.putLong("Seed", seed);
        tag.putString("Trap", trap.name());
        tag.putBoolean("Generated", generated);
        contents.save(tag, registries);
    }

    /* ---------------------------------------------------------------- menu */

    @Override
    public Component getDisplayName() {
        if (getBlockState().getBlock() instanceof ExpeditionCrateBlock crate) {
            return Component.translatable("container.guguaddons.expedition_" + crate.kind().getSerializedName());
        }
        return Component.translatable("container.guguaddons.expedition_supply");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ExpeditionCrateMenu(id, inventory, contents);
    }
}
