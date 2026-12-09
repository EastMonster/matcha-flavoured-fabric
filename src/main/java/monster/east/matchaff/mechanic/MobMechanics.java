package monster.east.matchaff.mechanic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.camel.CamelHusk;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.List;

public final class MobMechanics {
	public interface SpawnExemption {
		boolean matcha$isSpawnExempt();
		void matcha$setSpawnExempt(boolean exempt);
	}

	public static boolean isExemptSpawnReason(EntitySpawnReason reason) {
		return reason == EntitySpawnReason.SPAWN_ITEM_USE
				|| reason == EntitySpawnReason.DISPENSER
				|| reason == EntitySpawnReason.COMMAND;
	}

	private static final TagKey<EntityType<?>> MUNDANE_HOSTILES = TagKey.create(
			Registries.ENTITY_TYPE, id("mundane_hostiles")
	);
	private static final ResourceKey<Structure> TRIAL_CHAMBERS = ResourceKey.create(
			Registries.STRUCTURE, Identifier.fromNamespaceAndPath("minecraft", "trial_chambers")
	);
	private static final ResourceKey<Structure> ABBEY = ResourceKey.create(
			Registries.STRUCTURE, Identifier.fromNamespaceAndPath("matcha-flavoured", "abbey_overgrown")
	);
	private static HolderSet<Structure> dungeonStructures;

	private MobMechanics() {
	}

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> dungeonStructures = null);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
			if (success) {
				dungeonStructures = null;
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register(MobMechanics::initializeMundaneHostile);
	}

	private static void initializeMundaneHostile(Entity entity, ServerLevel level) {
		if (level.dimension() == Level.OVERWORLD && entity instanceof Husk husk
				&& husk.getVehicle() instanceof CamelHusk camel) {
			var replacement = EntityTypes.HUSK.create(level, EntitySpawnReason.EVENT);
			if (replacement != null) {
				replacement.setPos(husk.getX(), husk.getY(), husk.getZ());
				level.addFreshEntity(replacement);
			}
			husk.discard();
			if (!level.getBiome(camel.blockPosition()).is(Biomes.DESERT)) {
				camel.discard();
			}
			return;
		}
		if (!(entity instanceof Mob mob)
				|| !mob.is(MUNDANE_HOSTILES)
				|| mob.entityTags().contains("SpawnChecked")) {
			return;
		}
		if (mob.entityTags().contains("SpawnForbidden")
				|| (!((SpawnExemption) mob).matcha$isSpawnExempt()
						&& isForbiddenSpawn(mob.getType(), level, mob.blockPosition()))) {
			mob.discard();
			return;
		}
		modifyMob(mob, WorldMechanics.cachedDifficulty(level.getServer()));
		mob.addTag("SpawnChecked");
		supplementHusk(mob, level);
	}

	private static void supplementHusk(Mob mob, ServerLevel level) {
		if (mob.getType() != EntityTypes.ZOMBIE || level.dimension() != Level.OVERWORLD
				|| level.getDifficulty() == Difficulty.PEACEFUL
				|| isForbiddenSpawn(EntityTypes.HUSK, level, mob.blockPosition())) {
			return;
		}
		int radius = isSafeSurface(level) ? 45 : 70;
		if (!level.getEntitiesOfClass(Husk.class, mob.getBoundingBox().inflate(radius),
				husk -> husk.getType() == EntityTypes.HUSK && husk.distanceToSqr(mob) <= radius * radius).isEmpty()) {
			return;
		}
		Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.EVENT);
		if (husk == null) return;
		husk.snapTo(mob.getX(), mob.getY(), mob.getZ(), 0, 0);
		// EVENT keeps the supplemental mob subject to the normal load-time restrictions.
		husk.finalizeSpawn(level, level.getCurrentDifficultyAt(husk.blockPosition()), EntitySpawnReason.EVENT, null);
		level.addFreshEntityWithPassengers(husk);
	}

	/**
	 * Datapack spawn rule: newly loaded non-undead mundane hostiles may not remain in
	 * open overworld areas. After the ender dragon dies (safe surface mode) any
	 * mundane hostile at the surface or above sea level is forbidden.
	 */
	public static boolean isForbiddenSpawn(EntityType<?> type, ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD
				|| !BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).is(MUNDANE_HOSTILES)) {
			return false;
		}
		boolean sky = level.canSeeSky(pos);
		if (isSafeSurface(level)) {
			return sky || (pos.getY() >= 63 && (type == EntityTypes.DROWNED || !inDungeon(level, pos)));
		}
		if (type == EntityTypes.CREEPER && (sky || (pos.getY() >= 63 && !inDungeon(level, pos)))) {
			return true;
		}
		return !BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).is(EntityTypeTags.UNDEAD) && sky;
	}

	private static boolean isSafeSurface(ServerLevel level) {
		var objective = level.getServer().getScoreboard().getObjective("gamerule_safe_surface");
		return objective != null && level.getServer().getScoreboard()
				.getOrCreatePlayerScore(net.minecraft.world.scores.ScoreHolder.forNameOnly("gamerule"), objective).get() >= 1;
	}

	private static boolean inDungeon(ServerLevel level, BlockPos pos) {
		if (dungeonStructures == null) {
			var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
			dungeonStructures = HolderSet.direct(
					structures.getOrThrow(TRIAL_CHAMBERS), structures.getOrThrow(ABBEY));
		}
		return level.structureManager().getStructureWithPieceAt(pos, dungeonStructures) != null;
	}

	private static void modifyMob(Mob mob, Difficulty difficulty) {
		if (difficulty == Difficulty.PEACEFUL) {
			return;
		}
		var type = mob.getType();
		if (mob.is(MUNDANE_HOSTILES)
				|| type == EntityTypes.ZOMBIFIED_PIGLIN || type == EntityTypes.PIGLIN) {
			for (EquipmentSlot slot : List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS,
					EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.MAINHAND)) {
				mob.setDropChance(slot, 0);
			}
		}
		boolean baby = mob.isBaby();
		if (mob.is(EntityTypeTags.SKELETONS)) {
			setBase(mob, Attributes.MAX_HEALTH, difficulty == Difficulty.HARD ? 12 : 10);
			if (difficulty != Difficulty.EASY) {
				ItemStack bow = new ItemStack(Items.BOW);
				bow.enchant(mob.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
						.getOrThrow(Enchantments.PUNCH), difficulty == Difficulty.HARD ? 2 : 1);
				mob.setItemSlot(EquipmentSlot.MAINHAND, bow);
			}
		}
		if (type == EntityTypes.CREEPER) {
			setBase(mob, Attributes.MAX_HEALTH, switch (difficulty) {
				case EASY -> 14;
				case HARD -> 18;
				default -> 16;
			});
		}
		if (type == EntityTypes.CAVE_SPIDER) {
			setBase(mob, Attributes.MAX_HEALTH, switch (difficulty) {
				case EASY -> 2;
				case HARD -> 6;
				default -> 4;
			});
			setBase(mob, Attributes.MOVEMENT_SPEED, switch (difficulty) {
				case EASY -> 0.35;
				case HARD -> 0.42;
				default -> 0.4;
			});
		}
		if (type == EntityTypes.SILVERFISH) {
			setBase(mob, Attributes.MAX_HEALTH, difficulty == Difficulty.HARD ? 4 : 2);
		}
		if (baby && mob.is(EntityTypeTags.ZOMBIES)) {
			setBase(mob, Attributes.MAX_HEALTH, difficulty == Difficulty.HARD ? 7 : 4);
		}
		if (difficulty == Difficulty.EASY) {
			return;
		}
		if (type == EntityTypes.FROSTBITE && !baby && mob.getMainHandItem().is(Items.ICE_BALL)) {
			setBase(mob, Attributes.MOVEMENT_SPEED, 0.25);
			setBase(mob, Attributes.MAX_HEALTH, difficulty == Difficulty.HARD ? 15 : 10);
			setBase(mob, Attributes.STEP_HEIGHT, 1);
			if (difficulty == Difficulty.HARD) {
				setBase(mob, Attributes.ATTACK_DAMAGE, 5);
				setBase(mob, Attributes.JUMP_STRENGTH, 0.6);
			}
		}
		if ((type == EntityTypes.ZOMBIE || type == EntityTypes.FROSTBITE && !mob.getMainHandItem().is(Items.ICE_BALL)) && !baby) {
			setBase(mob, Attributes.MAX_HEALTH, difficulty == Difficulty.HARD ? 15 : 10);
			setBase(mob, Attributes.MOVEMENT_SPEED, difficulty == Difficulty.HARD ? 0.38 : 0.34);
			setBase(mob, Attributes.STEP_HEIGHT, 1);
			if (difficulty == Difficulty.HARD) {
				setBase(mob, Attributes.ATTACK_DAMAGE, 5);
				setBase(mob, Attributes.JUMP_STRENGTH, 0.6);
			}
		}
		if (type == EntityTypes.HUSK && !baby) {
			int health = difficulty == Difficulty.HARD ? 40 : 30;
			setBase(mob, Attributes.MAX_HEALTH, health);
			mob.setHealth(health);
			setBase(mob, Attributes.MOVEMENT_SPEED, difficulty == Difficulty.HARD ? 0.265 : 0.25);
			setBase(mob, Attributes.ATTACK_DAMAGE, difficulty == Difficulty.HARD ? 10 : 6);
			setBase(mob, Attributes.ARMOR, difficulty == Difficulty.HARD ? 14 : 12);
			setBase(mob, Attributes.FOLLOW_RANGE, difficulty == Difficulty.HARD ? 60 : 50);
			setBase(mob, Attributes.KNOCKBACK_RESISTANCE, difficulty == Difficulty.HARD ? 1 : 0.9);
			setBase(mob, Attributes.MOVEMENT_EFFICIENCY, 1);
			setBase(mob, Attributes.WATER_MOVEMENT_EFFICIENCY, 1);
			setBase(mob, Attributes.STEP_HEIGHT, 1);
		}
		if (type == EntityTypes.SPIDER) {
			setBase(mob, Attributes.JUMP_STRENGTH, 0.85);
			setBase(mob, Attributes.FALL_DAMAGE_MULTIPLIER, 0);
			mob.addEffect(new MobEffectInstance(MobEffects.WEAVING, MobEffectInstance.INFINITE_DURATION,
					difficulty == Difficulty.HARD ? 1 : 0, false, false));
		}
	}

	private static void setBase(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
		var instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("matcha", path);
	}
}
