package com.gugucraft.guguaddons.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import com.gugucraft.guguaddons.dungeon.loot.SearchContainer;
import com.gugucraft.guguaddons.menu.ExpeditionCrateMenu;
import com.gugucraft.guguaddons.registry.ModEntities;

import net.minecraft.Util;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The body an elite leaves behind (D10): drawn as the elite's own model lying down, wearing its gear. Its contents
 * (the elite's Tinkers' gear plus random supplies, in random slots) are searched like an expedition crate, in the
 * same screen. Removed when emptied or when the run closes.
 */
public class ExpeditionCorpseEntity extends Entity {
    public static final EquipmentSlot[] SHOWN_SLOTS = { EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
    private static final int SIZE = SearchContainer.SIZE;
    private static final int EMPTY_DESPAWN_TICKS = 600;

    private static final EntityDataAccessor<String> BODY_TYPE = SynchedEntityData.defineId(ExpeditionCorpseEntity.class,
            EntityDataSerializers.STRING);
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<ItemStack>[] SHOWN = new EntityDataAccessor[SHOWN_SLOTS.length];

    static {
        for (int i = 0; i < SHOWN.length; i++) {
            SHOWN[i] = SynchedEntityData.defineId(ExpeditionCorpseEntity.class, EntityDataSerializers.ITEM_STACK);
        }
    }

    private final SearchContainer inventory = new SearchContainer(
            player -> !isRemoved() && player.distanceToSqr(this) <= 64.0D);
    private int emptyTicks;

    public ExpeditionCorpseEntity(EntityType<? extends ExpeditionCorpseEntity> type, Level level) {
        super(type, level);
    }

    public static ExpeditionCorpseEntity create(ServerLevel level, Mob mob, ItemStack[] shown, List<ItemStack> contents,
            float revealMultiplier) {
        ExpeditionCorpseEntity corpse = new ExpeditionCorpseEntity(ModEntities.EXPEDITION_CORPSE.get(), level);
        corpse.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0.0F);
        corpse.entityData.set(BODY_TYPE, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
        for (int i = 0; i < SHOWN.length && i < shown.length; i++) {
            corpse.entityData.set(SHOWN[i], shown[i] == null ? ItemStack.EMPTY : shown[i]);
        }
        List<Integer> slots = new ArrayList<>(IntStream.range(0, SIZE).boxed().toList());
        Util.shuffle(slots, level.getRandom());
        for (int i = 0; i < contents.size() && i < SIZE; i++) {
            corpse.inventory.setItem(slots.get(i), contents.get(i));
        }
        corpse.inventory.beginSearch(revealMultiplier);
        corpse.setCustomName(Component.translatable("entity.guguaddons.expedition_corpse.named",
                mob.getDisplayName()));
        return corpse;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BODY_TYPE, "minecraft:zombie");
        for (EntityDataAccessor<ItemStack> accessor : SHOWN) {
            builder.define(accessor, ItemStack.EMPTY);
        }
    }

    public String bodyType() {
        return entityData.get(BODY_TYPE);
    }

    public ItemStack shown(int index) {
        return entityData.get(SHOWN[index]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!onGround()) {
            setDeltaMovement(getDeltaMovement().add(0.0D, -0.04D, 0.0D));
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().multiply(0.6D, 0.98D, 0.6D));
        }
        if (!level().isClientSide) {
            inventory.tick(level(), position());
            if (inventory.isEmpty()) {
                if (++emptyTicks > EMPTY_DESPAWN_TICKS) {
                    discard();
                }
            } else {
                emptyTicks = 0;
            }
            // Keep the shown gear in sync with what is left inside.
            if (tickCount % 20 == 0) {
                for (int i = 0; i < SHOWN.length; i++) {
                    ItemStack stack = entityData.get(SHOWN[i]);
                    if (!stack.isEmpty() && !contains(stack)) {
                        entityData.set(SHOWN[i], ItemStack.EMPTY);
                    }
                }
            }
        }
    }

    private boolean contains(ItemStack shown) {
        for (int i = 0; i < SIZE; i++) {
            if (ItemStack.isSameItem(inventory.getItem(i), shown)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide && player.isAlive()) {
            Component title = getCustomName() != null ? getCustomName()
                    : Component.translatable("entity.guguaddons.expedition_corpse");
            player.openMenu(new SimpleMenuProvider((id, playerInventory, p) -> new ExpeditionCrateMenu(id,
                    playerInventory, inventory), title));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(BODY_TYPE, tag.getString("BodyType"));
        inventory.load(tag, registryAccess());
        NonNullList<ItemStack> shown = NonNullList.withSize(SHOWN.length, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag.getCompound("Shown"), shown, registryAccess());
        for (int i = 0; i < SHOWN.length; i++) {
            entityData.set(SHOWN[i], shown.get(i));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("BodyType", bodyType());
        inventory.save(tag, registryAccess());
        NonNullList<ItemStack> shown = NonNullList.withSize(SHOWN.length, ItemStack.EMPTY);
        for (int i = 0; i < SHOWN.length; i++) {
            shown.set(i, entityData.get(SHOWN[i]));
        }
        CompoundTag shownTag = new CompoundTag();
        ContainerHelper.saveAllItems(shownTag, shown, registryAccess());
        tag.put("Shown", shownTag);
    }
}
