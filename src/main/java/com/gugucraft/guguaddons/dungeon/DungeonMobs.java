package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;
import com.gugucraft.guguaddons.dungeon.gen.MarkerContent;
import com.gugucraft.guguaddons.dungeon.gen.RunLayout;
import com.gugucraft.guguaddons.dungeon.loot.ExpeditionLoot;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;
import com.gugucraft.guguaddons.entity.ExpeditionCorpseEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

/**
 * Expedition mobs (D10): strength scaled by tier and ring, Tinkers' gear for armed humanoids (never dropped),
 * elites with an aura or on-hit affix that leave a lootable corpse, bosses with a boss bar, roaming mobs that
 * grow over time and waves during extraction.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonMobs {
    public static final String TAG_RUN = "guguaddons_expedition_run";
    public static final String TAG_ROLE = "guguaddons_expedition_role";
    public static final String TAG_AFFIX = "guguaddons_expedition_affix";
    /** Damage factor for arrows the mob shoots (see LauncherAttackGoal), set at spawn. */
    private static final String TAG_RANGED_DAMAGE = "guguaddons_expedition_ranged_damage";
    /** Set at spawn for mobs that get the theme's gear once the vanilla spawn setup has run. */
    private static final String TAG_GEAR = "guguaddons_expedition_gear";
    public static final String ROLE_NORMAL = "normal";
    public static final String ROLE_ROAMING = "roaming";
    public static final String ROLE_WAVE = "wave";
    public static final String ROLE_ELITE = "elite";
    public static final String ROLE_BOSS = "boss";

    private static final ResourceLocation HEALTH_ID = id("expedition_health");
    private static final ResourceLocation DAMAGE_ID = id("expedition_damage");
    private static final ResourceLocation ARMOR_ID = id("expedition_armor");
    private static final ResourceLocation ELITE_HEALTH_ID = id("expedition_elite_health");
    private static final ResourceLocation ELITE_DAMAGE_ID = id("expedition_elite_damage");
    private static final ResourceLocation ELITE_KNOCKBACK_ID = id("expedition_elite_knockback");
    private static final double ELITE_HEALTH = 4.0D;
    private static final double ELITE_DAMAGE = 1.5D;
    /** Wave mobs within this distance of an extraction point count as still answering it. */
    private static final double WAVE_RADIUS = 24.0D;

    public enum Affix {
        REGEN_AURA,
        SPEED_AURA,
        POISON_HIT,
        WEAKNESS_HIT,
        LIFESTEAL;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Map<UUID, Affix> ELITES = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> BOSS_BARS = new HashMap<>();
    private static final Map<Integer, Long> LAST_ROAMING_SPAWN = new HashMap<>();
    /** Roaming mobs spawned per run, so the ones left far behind can be removed. */
    private static final Map<Integer, Set<UUID>> ROAMING = new HashMap<>();

    private DungeonMobs() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, path);
    }

    /* ---------------------------------------------------------------- spawning */

    // Tinkers' mob equipment (5 % of zombies, husks, drowned, vindicators...) runs the mob's own finalizeSpawn and
    // then cancels the event; those mobs still have to become expedition mobs, so take canceled events too.
    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        ServerLevel level = event.getLevel().getLevel();
        if (!DungeonDimension.is(level) || event.isSpawnCancelled()) {
            return;
        }
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(event.getX(), event.getZ()));
        if (layout == null) {
            return;
        }
        int ring = Math.max(1, layout.ringAt(BlockPos.containing(event.getX(), event.getY(), event.getZ())));
        CompoundTag data = mob.getPersistentData();
        if (data.contains(TAG_RUN)) {
            return;
        }
        String role = data.contains(TAG_ROLE) ? data.getString(TAG_ROLE) : ROLE_NORMAL;
        prepare(mob, layout, ring, role, mob.getRandom());
    }

    private static void prepare(Mob mob, RunLayout layout, int ring, String role, RandomSource random) {
        RunParams params = layout.params();
        CompoundTag data = mob.getPersistentData();
        data.putInt(TAG_RUN, layout.runId());
        data.putString(TAG_ROLE, role);
        boolean boss = ROLE_BOSS.equals(role);

        double scaling = params.ringScaling(ring);
        double health = params.get(RunParams.MOB_HEALTH) * scaling * (boss ? params.get(RunParams.BOSS_HEALTH) : 1.0D);
        double damage = params.get(RunParams.MOB_DAMAGE) * scaling * (boss ? params.get(RunParams.BOSS_DAMAGE) : 1.0D);
        multiply(mob, Attributes.MAX_HEALTH, HEALTH_ID, health);
        multiply(mob, Attributes.ATTACK_DAMAGE, DAMAGE_ID, damage);
        data.putDouble(TAG_RANGED_DAMAGE, damage * params.get(RunParams.MOB_RANGED_DAMAGE));
        add(mob, Attributes.ARMOR, ARMOR_ID, params.get(RunParams.MOB_ARMOR));

        ExpeditionTheme theme = layout.theme();
        ExpeditionTheme.MobEntry entry = entryFor(boss ? theme.bosses() : theme.mobs(), mob.getType());
        if (entry != null && entry.armed()) {
            // This event fires before the mob's own finalizeSpawn, whose default equipment (zombies' iron swords and
            // shovels, random armour, enchantments) would replace ours; the gear goes on when it joins the level.
            data.putBoolean(TAG_GEAR, true);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            mob.setDropChance(slot, 0.0F);
        }
        // Extraction and trap waves are pressure, not loot: they never become elites (see onChannelTick).
        if (!boss && !ROLE_WAVE.equals(role) && entry != null && entry.armed()
                && random.nextDouble() < params.get(RunParams.ELITE_CHANCE)) {
            makeElite(mob, random);
        }
        if (boss) {
            mob.setCustomName(Component.translatable("entity.guguaddons.expedition.boss",
                    mob.getType().getDescription()).withStyle(ChatFormatting.DARK_RED));
            mob.setCustomNameVisible(true);
        }
        mob.setPersistenceRequired();
        mob.setHealth(mob.getMaxHealth());
    }

    @Nullable
    private static ExpeditionTheme.MobEntry entryFor(List<ExpeditionTheme.MobEntry> entries, EntityType<?> type) {
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        for (ExpeditionTheme.MobEntry entry : entries) {
            if (entry.entity().equals(typeId)) {
                return entry;
            }
        }
        return null;
    }

    private static void multiply(Mob mob, Holder<Attribute> attribute, ResourceLocation id, double factor) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null && Math.abs(factor - 1.0D) > 1.0E-4D) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(id, factor - 1.0D,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void add(Mob mob, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null && amount != 0.0D) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(id, amount,
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void equip(Mob mob, ExpeditionTheme.Gear gear, RunParams params, int ring, RandomSource random) {
        boolean boss = isBoss(mob);
        boolean elite = isElite(mob);
        // One material grade per mob (D19), the top one for elites and bosses; each part is random within it.
        List<ResourceLocation> grades = MaterialGrades.tagsFrom(params,
                MaterialGrades.pick(params, ring, boss || elite, random));
        // Ranged by what the vanilla setup put in their hand, not by class: wither skeletons and drowned are
        // RangedAttackMobs too, but fight with a sword or bare-handed unless they got a trident.
        // A Tinkers' tool in hand came from Tinkers' own mob equipment (vindicators' war pick is a launcher), not
        // from the vanilla setup, so it is replaced like any melee weapon.
        Item held = mob.getMainHandItem().getItem();
        boolean ranged = !mob.getMainHandItem().is(DungeonTags.TINKERS_MODIFIABLE)
                && (held instanceof ProjectileWeaponItem || held instanceof TridentItem);
        // Replace whatever the vanilla spawn setup handed out, so armed mobs only carry Tinkers' gear (D3) and
        // elite corpses only hold that. Ranged mobs keep their bow, crossbow or trident.
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || slot == EquipmentSlot.OFFHAND
                    || (slot == EquipmentSlot.MAINHAND && !ranged)) {
                mob.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        if (!ranged && !gear.weapons().isEmpty()) {
            ItemStack weapon = TinkersBridge.buildTool(gear.weapons().get(random.nextInt(gear.weapons().size())),
                    grades, null, random);
            if (weapon != null) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
            }
        }
        // Bows and crossbows become Tinkers' launchers, which LauncherAttackGoal fires; tridents stay.
        boolean crossbow = held instanceof CrossbowItem && mob instanceof CrossbowAttackMob;
        List<ResourceLocation> launchers = held instanceof BowItem ? gear.bows()
                : crossbow ? gear.crossbows() : List.of();
        if (!launchers.isEmpty()) {
            ItemStack launcher = TinkersBridge.buildTool(launchers.get(random.nextInt(launchers.size())), grades,
                    null, random);
            if (launcher != null && TinkersBridge.launcher(launcher) != TinkersBridge.Launcher.NONE) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, launcher);
            }
        }
        equipArmor(mob, EquipmentSlot.HEAD, gear.helmets(), gear.armorChance(), boss, grades, random);
        equipArmor(mob, EquipmentSlot.CHEST, gear.chestplates(), gear.armorChance(), boss, grades, random);
        equipArmor(mob, EquipmentSlot.LEGS, gear.leggings(), gear.armorChance(), boss, grades, random);
        equipArmor(mob, EquipmentSlot.FEET, gear.boots(), gear.armorChance(), boss, grades, random);
        if (elite && random.nextDouble() < params.get(RunParams.ELITE_EXCLUSIVE_PART_CHANCE)) {
            giveExclusivePart(mob, grades, random);
        }
    }

    private static void equipArmor(Mob mob, EquipmentSlot slot, List<ResourceLocation> items, double chance,
            boolean always, List<ResourceLocation> grades, RandomSource random) {
        if (items.isEmpty() || (!always && random.nextDouble() >= chance)) {
            return;
        }
        ItemStack armor = TinkersBridge.buildTool(items.get(random.nextInt(items.size())), grades, null, random);
        if (armor != null) {
            mob.setItemSlot(slot, armor);
        }
    }

    /**
     * D10: a tier-3 elite may carry one part of an exclusive material (riftsteel), a surprise for whoever loots its
     * corpse. One random piece of its gear that can take it is rebuilt with that part.
     */
    private static void giveExclusivePart(Mob mob, List<ResourceLocation> grades, RandomSource random) {
        List<EquipmentSlot> slots = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = mob.getItemBySlot(slot);
            if (stack.is(DungeonTags.TINKERS_MODIFIABLE)
                    && TinkersBridge.hasPartFor(stack.getItem(), MaterialGrades.ELITE_EXCLUSIVE)) {
                slots.add(slot);
            }
        }
        if (slots.isEmpty()) {
            return;
        }
        EquipmentSlot slot = slots.get(random.nextInt(slots.size()));
        ItemStack rebuilt = TinkersBridge.buildTool(BuiltInRegistries.ITEM.getKey(mob.getItemBySlot(slot).getItem()),
                grades, MaterialGrades.ELITE_EXCLUSIVE, random);
        if (rebuilt != null) {
            mob.setItemSlot(slot, rebuilt);
        }
    }

    /* ---------------------------------------------------------------- elites */

    private static void makeElite(Mob mob, RandomSource random) {
        Affix affix = Affix.values()[random.nextInt(Affix.values().length)];
        CompoundTag data = mob.getPersistentData();
        data.putString(TAG_ROLE, ROLE_ELITE);
        data.putString(TAG_AFFIX, affix.key());
        multiply(mob, Attributes.MAX_HEALTH, ELITE_HEALTH_ID, ELITE_HEALTH);
        multiply(mob, Attributes.ATTACK_DAMAGE, ELITE_DAMAGE_ID, ELITE_DAMAGE);
        add(mob, Attributes.KNOCKBACK_RESISTANCE, ELITE_KNOCKBACK_ID, 0.8D);
        mob.setCustomName(Component.translatable("entity.guguaddons.expedition.elite",
                Component.translatable("affix.guguaddons.expedition." + affix.key()),
                mob.getType().getDescription()).withStyle(ChatFormatting.GOLD));
        mob.setCustomNameVisible(true);
        ELITES.put(mob.getUUID(), affix);
    }

    @Nullable
    private static Affix affixOf(Entity entity) {
        Affix affix = ELITES.get(entity.getUUID());
        if (affix == null && entity.getPersistentData().contains(TAG_AFFIX)) {
            for (Affix candidate : Affix.values()) {
                if (candidate.key().equals(entity.getPersistentData().getString(TAG_AFFIX))) {
                    affix = candidate;
                    ELITES.put(entity.getUUID(), affix);
                }
            }
        }
        return affix;
    }

    private static boolean isElite(Entity entity) {
        return ROLE_ELITE.equals(entity.getPersistentData().getString(TAG_ROLE));
    }

    /** Arrow damage factor of a dungeon mob: its melee damage scaling times mob_ranged_damage (1 if unknown). */
    static double rangedDamage(Mob mob) {
        CompoundTag data = mob.getPersistentData();
        return data.contains(TAG_RANGED_DAMAGE) ? data.getDouble(TAG_RANGED_DAMAGE) : 1.0D;
    }

    private static boolean isWave(Entity entity) {
        return ROLE_WAVE.equals(entity.getPersistentData().getString(TAG_ROLE));
    }

    private static boolean isBoss(Entity entity) {
        return ROLE_BOSS.equals(entity.getPersistentData().getString(TAG_ROLE));
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        Entity attacker = event.getSource().getEntity();
        LivingEntity victim = event.getEntity();
        if (attacker == null || !DungeonDimension.is(attacker.level()) || !(victim instanceof Player)) {
            return;
        }
        Affix affix = affixOf(attacker);
        if (affix == null) {
            return;
        }
        switch (affix) {
            case POISON_HIT -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), attacker);
            case WEAKNESS_HIT -> victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0), attacker);
            case LIFESTEAL -> {
                if (attacker instanceof LivingEntity living) {
                    living.heal(event.getNewDamage() * 0.5F);
                }
            }
            default -> {
            }
        }
    }

    /** Aura elites buff mobs around them; boss bars follow their boss. Called every 20 ticks. */
    static void tickSpecials(ServerLevel level) {
        Iterator<Map.Entry<UUID, Affix>> elites = ELITES.entrySet().iterator();
        while (elites.hasNext()) {
            Map.Entry<UUID, Affix> entry = elites.next();
            Entity entity = level.getEntity(entry.getKey());
            if (entity == null) {
                continue;
            }
            if (!entity.isAlive()) {
                elites.remove();
                continue;
            }
            if (entry.getValue() == Affix.REGEN_AURA || entry.getValue() == Affix.SPEED_AURA) {
                MobEffectInstance effect = entry.getValue() == Affix.REGEN_AURA
                        ? new MobEffectInstance(MobEffects.REGENERATION, 60, 0)
                        : new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0);
                for (Mob ally : level.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(8.0D),
                        mob -> mob != entity && mob.getPersistentData().contains(TAG_RUN))) {
                    ally.addEffect(new MobEffectInstance(effect));
                }
            }
        }
    }

    static void tickBossBars(ServerLevel level) {
        Iterator<Map.Entry<UUID, ServerBossEvent>> bars = BOSS_BARS.entrySet().iterator();
        while (bars.hasNext()) {
            Map.Entry<UUID, ServerBossEvent> entry = bars.next();
            ServerBossEvent bar = entry.getValue();
            Entity entity = level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity boss) || !boss.isAlive()) {
                if (entity == null && level.getServer().getTickCount() % 200 != 0) {
                    continue;
                }
                bar.removeAllPlayers();
                bars.remove();
                continue;
            }
            bar.setProgress(Mth.clamp(boss.getHealth() / boss.getMaxHealth(), 0.0F, 1.0F));
            for (ServerPlayer player : new ArrayList<>(bar.getPlayers())) {
                if (player.level() != level || player.distanceToSqr(boss) > 48 * 48) {
                    bar.removePlayer(player);
                }
            }
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(boss) <= 32 * 32 && !bar.getPlayers().contains(player)) {
                    bar.addPlayer(player);
                }
            }
        }
    }

    /** Spawns the boss of an objective room (called by the boss altar). */
    @Nullable
    public static Mob spawnBoss(ServerLevel level, BlockPos pos) {
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(pos));
        if (layout == null) {
            return null;
        }
        List<ExpeditionTheme.MobEntry> bosses = new ArrayList<>();
        for (ExpeditionTheme.MobEntry entry : layout.theme().bosses()) {
            if (entry.minTier() <= layout.params().tier() && BuiltInRegistries.ENTITY_TYPE.containsKey(entry.entity())) {
                bosses.add(entry);
            }
        }
        ExpeditionTheme.MobEntry entry = ExpeditionTheme.pick(bosses, ExpeditionTheme.MobEntry::weight,
                level.getRandom());
        if (entry == null) {
            return null;
        }
        Mob boss = spawn(level, entry.entity(), pos.above(), ROLE_BOSS);
        if (boss != null) {
            ServerBossEvent bar = new ServerBossEvent(boss.getDisplayName(), BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.NOTCHED_10);
            BOSS_BARS.put(boss.getUUID(), bar);
        }
        return boss;
    }

    /* ---------------------------------------------------------------- deaths */

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !DungeonDimension.is(mob.level())
                || !(mob.level() instanceof ServerLevel level) || !isElite(mob)) {
            return;
        }
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(mob.position()));
        int runId = mob.getPersistentData().getInt(TAG_RUN);
        List<ItemStack> contents = new ArrayList<>();
        ItemStack[] shown = new ItemStack[ExpeditionCorpseEntity.SHOWN_SLOTS.length];
        for (int i = 0; i < ExpeditionCorpseEntity.SHOWN_SLOTS.length; i++) {
            ItemStack stack = mob.getItemBySlot(ExpeditionCorpseEntity.SHOWN_SLOTS[i]);
            shown[i] = stack.copy();
            if (!stack.isEmpty()) {
                contents.add(stack.copy());
            }
            mob.setItemSlot(ExpeditionCorpseEntity.SHOWN_SLOTS[i], ItemStack.EMPTY);
        }
        if (layout != null) {
            contents.addAll(rollLoot(level, ExpeditionLoot.tiered(layout.theme().eliteLoot(), layout.params().tier()),
                    mob, event.getSource()));
        }
        for (ItemStack stack : contents) {
            LootMarks.mark(stack, runId);
        }
        float reveal = layout != null ? (float) layout.params().get(RunParams.REVEAL_TIME) : 1.0F;
        ExpeditionCorpseEntity corpse = ExpeditionCorpseEntity.create(level, mob, shown, contents, reveal);
        level.addFreshEntity(corpse);
        ELITES.remove(mob.getUUID());
    }

    /**
     * Mobs in the dungeon drop nothing of their own (rotten flesh, bones, slime balls, modded drops): run loot
     * comes from containers, trial spawners, elite corpses and the boss table below. Players are not mobs, so their
     * deaths are left to DungeonDeaths.
     */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Mob) || !(entity.level() instanceof ServerLevel level)
                || !DungeonDimension.is(level)) {
            return;
        }
        event.getDrops().clear();
        if (!isBoss(entity)) {
            return;
        }
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(entity.position()));
        if (layout == null) {
            return;
        }
        int runId = entity.getPersistentData().getInt(TAG_RUN);
        ResourceLocation table = ExpeditionLoot.tiered(layout.theme().bossLoot(), layout.params().tier());
        for (ItemStack stack : rollLoot(level, table, entity, event.getSource())) {
            LootMarks.mark(stack, runId);
            event.getDrops().add(new ItemEntity(level, entity.getX(), entity.getY() + 0.5D, entity.getZ(), stack));
        }
    }

    /** Wave mobs give no experience either. */
    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (isWave(event.getEntity()) && DungeonDimension.is(event.getEntity().level())) {
            event.setDroppedExperience(0);
        }
    }

    private static List<ItemStack> rollLoot(ServerLevel level, ResourceLocation tableId, LivingEntity entity,
            net.minecraft.world.damagesource.DamageSource source) {
        LootTable table = level.getServer().reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity())
                .create(LootContextParamSets.ENTITY);
        return new ArrayList<>(table.getRandomItems(params));
    }

    @SubscribeEvent
    public static void onLeaveLevel(EntityLeaveLevelEvent event) {
        UUID id = event.getEntity().getUUID();
        ServerBossEvent bar = BOSS_BARS.get(id);
        if (bar != null && !event.getEntity().isAlive()) {
            bar.removeAllPlayers();
            BOSS_BARS.remove(id);
        }
    }

    /**
     * House rules for every mob in the dungeon, however it got there (spawned, reinforcement, split, loaded from
     * disk). Runs after the mob's own spawn setup, which may turn item pickup or reinforcements back on.
     */
    @SubscribeEvent
    public static void onJoinLevel(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof AbstractArrow arrow) {
            LauncherAttackGoal.onArrowJoin(arrow);
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !(event.getLevel() instanceof ServerLevel level)
                || !DungeonDimension.is(level)) {
            return;
        }
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(TAG_GEAR)) {
            data.remove(TAG_GEAR);
            RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(mob.position()));
            if (layout != null) {
                equip(mob, layout.theme().gear(), layout.params(), layout.ringAt(mob.blockPosition()),
                        mob.getRandom());
            }
        }
        // Goals are not saved, so mobs holding a Tinkers' launcher get theirs back whenever they load.
        LauncherAttackGoal.addTo(mob);
        // Mobs would otherwise carry off what players drop.
        mob.setCanPickUpLoot(false);
        // No zombie reinforcements (vanilla calls them on Hard): they would bypass the run's mob budget.
        AttributeInstance reinforcements = mob.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforcements != null && reinforcements.getValue() > 0.0D) {
            reinforcements.removeModifiers();
            reinforcements.setBaseValue(0.0D);
        }
    }

    /* ---------------------------------------------------------------- roaming and waves */

    /** Roaming mobs: keeps a growing number of mobs around each player inside. Called every 20 ticks. */
    static void tickRoaming(ServerLevel level, DungeonRun run, long now) {
        RunLayout layout = ActiveLayouts.get(run.slot());
        if (layout == null) {
            return;
        }
        RunParams params = run.params();
        despawnFarRoaming(level, run);
        long interval = Math.max(20L, (long) (params.get(RunParams.ROAMING_INTERVAL_SECONDS) * 20.0D));
        Long last = LAST_ROAMING_SPAWN.get(run.id());
        if (last != null && now - last < interval) {
            return;
        }
        LAST_ROAMING_SPAWN.put(run.id(), now);
        double minutes = (now - run.startTick()) / 1200.0D;
        int target = Math.min(params.getInt(RunParams.ROAMING_MAX),
                Mth.floor(params.get(RunParams.ROAMING_START) + params.get(RunParams.ROAMING_PER_MINUTE) * minutes));
        for (RunMember member : run.members()) {
            ServerPlayer player = member.isInside() ? level.getServer().getPlayerList().getPlayer(member.playerId())
                    : null;
            if (player == null || player.level() != level || player.isDeadOrDying() || player.isSpectator()) {
                continue;
            }
            int around = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32.0D),
                    mob -> ROLE_ROAMING.equals(mob.getPersistentData().getString(TAG_ROLE))).size();
            if (around < target) {
                Mob mob = spawnNear(level, layout, player, 10, 24, ROLE_ROAMING);
                if (mob != null) {
                    ROAMING.computeIfAbsent(run.id(), id -> new HashSet<>()).add(mob.getUUID());
                }
            }
        }
    }

    /**
     * Removes roaming mobs that are far from every member still inside: they are persistent, so without this the
     * ones players leave behind would pile up for the rest of the run. Mobs in unloaded chunks stay tracked and are
     * checked again once loaded.
     */
    private static void despawnFarRoaming(ServerLevel level, DungeonRun run) {
        Set<UUID> tracked = ROAMING.get(run.id());
        if (tracked == null || tracked.isEmpty()) {
            return;
        }
        double distance = run.params().get(RunParams.ROAMING_DESPAWN_DISTANCE);
        double distanceSq = distance * distance;
        List<ServerPlayer> inside = new ArrayList<>();
        for (RunMember member : run.members()) {
            ServerPlayer player = member.isInside() ? level.getServer().getPlayerList().getPlayer(member.playerId())
                    : null;
            if (player != null && player.level() == level && !player.isDeadOrDying()) {
                inside.add(player);
            }
        }
        tracked.removeIf(id -> {
            Entity entity = level.getEntity(id);
            if (entity == null) {
                return false;
            }
            if (!entity.isAlive()) {
                return true;
            }
            for (ServerPlayer player : inside) {
                if (player.distanceToSqr(entity) <= distanceSq) {
                    return false;
                }
            }
            entity.discard();
            return true;
        });
    }

    /** A trapped container releases mobs around the player who opened it. */
    public static void spawnTrapMobs(ServerLevel level, BlockPos pos, ServerPlayer player, int count) {
        RunLayout layout = ActiveLayouts.get(DungeonDimension.slotAt(pos));
        if (layout == null) {
            return;
        }
        for (int i = 0; i < count; i++) {
            spawnNear(level, layout, player, 3, 7, ROLE_WAVE);
        }
    }

    /**
     * Mobs come for players extracting (D7): a wave when a channel starts on a point and another halfway. A point
     * answers once per {@code extraction_wave_cooldown_seconds}, however often channels restart on it or however
     * many players channel together (stepping off and back on used to call a fresh wave every time, which could be
     * farmed), and tops up to at most two waves' worth of its own mobs still alive around it. Wave mobs drop
     * nothing and never become elites.
     */
    static void onChannelTick(ServerPlayer player, DungeonRun run, ExtractionPoint point, int progress, long now) {
        int total = run.params().extractionChannelTicks();
        boolean first = progress == 1;
        if (!first && progress != total / 2) {
            return;
        }
        RunLayout layout = ActiveLayouts.get(run.slot());
        if (layout == null) {
            return;
        }
        long cooldown = Math.max(20L, (long) (run.params().get(RunParams.EXTRACTION_WAVE_COOLDOWN) * 20.0D));
        if (first ? !point.tryStartWave(now, cooldown) : !point.trySecondWave(now, cooldown)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        int count = run.params().getInt(RunParams.EXTRACTION_WAVE_MOBS);
        int alive = level.getEntitiesOfClass(Mob.class, new AABB(point.pos()).inflate(WAVE_RADIUS),
                mob -> mob.isAlive() && isWave(mob) && mob.getPersistentData().getInt(TAG_RUN) == run.id()).size();
        int spawn = Math.min(count, 2 * count - alive);
        for (int i = 0; i < spawn; i++) {
            spawnNear(level, layout, player, 6, 12, ROLE_WAVE);
        }
    }

    @Nullable
    private static Mob spawnNear(ServerLevel level, RunLayout layout, ServerPlayer player, int minDistance,
            int maxDistance, String role) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int distance = minDistance + random.nextInt(Math.max(1, maxDistance - minDistance));
            BlockPos column = player.blockPosition().offset(Mth.floor(Math.cos(angle) * distance), 0,
                    Mth.floor(Math.sin(angle) * distance));
            BlockPos pos = findFloor(level, column, 4);
            if (pos == null) {
                continue;
            }
            int ring = layout.ringAt(pos);
            if (ring <= 0 || isNearPlayer(level, pos, minDistance - 2)) {
                continue;
            }
            List<ExpeditionTheme.MobEntry> mobs = MarkerContent.mobsFor(layout, ring);
            ExpeditionTheme.MobEntry entry = ExpeditionTheme.pick(mobs, ExpeditionTheme.MobEntry::weight, random);
            if (entry == null || !hasRoomFor(level, BuiltInRegistries.ENTITY_TYPE.get(entry.entity()), pos)) {
                continue;
            }
            Mob mob = spawn(level, entry.entity(), pos, role);
            if (mob != null) {
                return mob;
            }
        }
        return null;
    }

    /**
     * The floor accepts this mob type and its full hitbox is free of blocks and fluids at the spot. The column
     * check in {@link #findFloor} only guarantees room for a one-block-wide, two-tall mob; wide or tall ones
     * (spiders, ravagers, endermen) would otherwise spawn into walls.
     */
    private static boolean hasRoomFor(ServerLevel level, EntityType<?> type, BlockPos pos) {
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isValidSpawn(level, below, type)) {
            return false;
        }
        AABB box = type.getSpawnAABB(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        return level.noCollision(box) && !level.containsAnyLiquid(box);
    }

    @Nullable
    private static BlockPos findFloor(ServerLevel level, BlockPos column, int range) {
        if (!level.isLoaded(column)) {
            return null;
        }
        for (int dy = range; dy >= -range; dy--) {
            BlockPos pos = column.above(dy);
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    && level.getFluidState(pos).isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    private static boolean isNearPlayer(ServerLevel level, BlockPos pos, int distance) {
        return !level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(distance)).isEmpty();
    }

    @Nullable
    private static Mob spawn(ServerLevel level, ResourceLocation typeId, BlockPos pos, String role) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(typeId);
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) {
                entity.discard();
            }
            return null;
        }
        mob.moveTo(Vec3.atBottomCenterOf(pos), level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.getPersistentData().putString(TAG_ROLE, role);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        level.addFreshEntityWithPassengers(mob);
        return mob;
    }

    static void clear() {
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.removeAllPlayers();
        }
        BOSS_BARS.clear();
        ELITES.clear();
        LAST_ROAMING_SPAWN.clear();
        ROAMING.clear();
    }

    static void forgetRun(int runId) {
        LAST_ROAMING_SPAWN.remove(runId);
        ROAMING.remove(runId);
    }
}
