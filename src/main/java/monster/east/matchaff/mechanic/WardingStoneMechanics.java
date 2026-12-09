package monster.east.matchaff.mechanic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

final class WardingStoneMechanics {
	private static final TagKey<EntityType<?>> VILLAGER_FRIENDS = TagKey.create(
			Registries.ENTITY_TYPE, id("villager_friends")
	);
	private static final TagKey<EntityType<?>> WARDING_STONE_TARGETS = TagKey.create(
			Registries.ENTITY_TYPE, id("warding_stone_targets")
	);
	private static final ResourceKey<Structure> TRIAL_CHAMBERS = ResourceKey.create(
			Registries.STRUCTURE, Identifier.fromNamespaceAndPath("minecraft", "trial_chambers")
	);
	private static final ResourceKey<Structure> ABBEY = ResourceKey.create(
			Registries.STRUCTURE, Identifier.fromNamespaceAndPath("matcha-flavoured", "abbey_overgrown")
	);
	private static HolderSet<Structure> forbiddenStructures;
	private static final Set<ArmorStand> WARDING_STONES =
			Collections.newSetFromMap(new IdentityHashMap<>());

	private WardingStoneMechanics() {
	}

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WARDING_STONES.clear();
			forbiddenStructures = null;
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
			if (success) {
				forbiddenStructures = null;
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register(WardingStoneMechanics::trackEntity);
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> WARDING_STONES.remove(entity));
	}

	static void tick() {
		WARDING_STONES.removeIf(stone ->
				stone.isRemoved() || !stone.entityTags().contains("WardingStone"));
		for (ArmorStand stone : List.copyOf(WARDING_STONES)) {
			if (!(stone.level() instanceof ServerLevel level)) {
				continue;
			}
			BlockPos pos = stone.blockPosition();
			double stoneX = stone.getX();
			double stoneY = stone.getY();
			double stoneZ = stone.getZ();
			boolean setup = stone.entityTags().contains("WardingStoneSetup");
			boolean effectsTick = level.getServer().getTickCount() % 10 == 0;

			// Heal friendly villagers nearby.
			if (effectsTick) {
				for (LivingEntity friend : level.getEntitiesOfClass(LivingEntity.class, stone.getBoundingBox().inflate(32.0),
						f -> f.is(VILLAGER_FRIENDS)
								&& !f.hasEffect(MobEffects.REGENERATION)
								&& f.distanceToSqr(stone) <= 32.0 * 32.0)) {
					if (!(friend instanceof net.minecraft.world.entity.player.Player)) {
						friend.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1, false, false));
						friend.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 1, false, false));
					}
					friend.addEffect(new MobEffectInstance(
							MobEffects.REGENERATION, 60, 0, false, false));
				}
			}

			boolean anchored = level.getBlockState(pos).is(Blocks.LODESTONE);
			if (!setup) {
				if (!anchored) {
					var lodestone = Blocks.LODESTONE.defaultBlockState();
					if (!level.getBlockState(pos).canBeReplaced()
							|| !lodestone.canSurvive(level, pos)
							|| !level.setBlockAndUpdate(pos, lodestone)) {
						stone.discard();
						continue;
					}
				}
				level.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 0.25F, 1.0F);
				level.sendParticles(ParticleTypes.SCULK_SOUL, stoneX, stoneY + 0.5, stoneZ,
						10, 0.25, 0.1, 0.25, 0.05);
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, stoneX, stoneY + 0.5, stoneZ,
						10, 0.5, 0.1, 0.5, 0.1);
				stone.addTag("WardingStoneSetup");
			}

			// Anchor destroyed: refund Raw Estus and remove the stone.
			if (!level.getBlockState(pos).is(Blocks.LODESTONE)) {
				for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, stone.getBoundingBox().inflate(3.0))) {
					if (item.getItem().is(Items.LODESTONE) && item.distanceToSqr(stone) <= 9.0) {
						item.discard();
					}
				}
				level.sendParticles(ParticleTypes.LARGE_SMOKE, stoneX, stoneY + 0.25, stoneZ,
						20, 0.25, 0.5, 0.25, 0.01);
				level.addFreshEntity(new ItemEntity(level, stoneX, stoneY, stoneZ,
						new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("matcha", "raw_estus")))));
				stone.discard();
				continue;
			}

			// Placed inside a forbidden structure: destroy it. The structure cannot
			// change around a normally placed stone, so test each stone once.
			if (!stone.entityTags().contains("WardingStoneForbiddenChecked")) {
				if (level.structureManager().getStructureWithPieceAt(pos, forbiddenStructures(level)).isValid()) {
					var tnt = EntityTypes.TNT.create(level, EntitySpawnReason.EVENT);
					if (tnt == null) continue;
					level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
					tnt.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
					tnt.setFuse(0);
					level.addFreshEntity(tnt);
					level.sendParticles(ParticleTypes.SCULK_SOUL, stoneX, stoneY, stoneZ,
							100, 0.1, 0.1, 0.1, 0.5);
					continue;
				}
				stone.addTag("WardingStoneForbiddenChecked");
			}

			// Aura: slow and damage the dedicated 1.10 target set (including pillagers).
			level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, stoneX, stoneY + 0.5, stoneZ,
					1, 0.5, 0.5, 0.5, 0);
			if (effectsTick) {
				// Withers have damage priority even though they are not in the stone's target tag.
				List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, stone.getBoundingBox().inflate(16.0),
						u -> (u.is(WARDING_STONE_TARGETS) || u.getType() == EntityTypes.WITHER)
								&& u.distanceToSqr(stone) <= 16.0 * 16.0);
				for (LivingEntity target : targets) {
					if (!target.is(WARDING_STONE_TARGETS)) {
						continue;
					}
					target.addEffect(new MobEffectInstance(
							MobEffects.SLOWNESS, 20, 2, false, false));
					level.sendParticles(ParticleTypes.SCULK_SOUL, target.getX(), target.getY() + 0.1, target.getZ(),
							5, 0.25, 0.0, 0.25, 0.01);
				}

				LivingEntity witherTarget = nearestTarget(targets, stone,
						target -> target.getType() == EntityTypes.WITHER);
				if (witherTarget != null) {
					damage(level, witherTarget, 2.0F);
					continue;
				}

				LivingEntity damageTarget = nearestTarget(targets, stone, target -> target.is(WARDING_STONE_TARGETS));
				if (damageTarget != null) {
					damage(level, damageTarget, 7.0F);
				}
			}
		}
	}

	private static void trackEntity(Entity entity, ServerLevel level) {
		if (entity instanceof ArmorStand stone && stone.entityTags().contains("WardingStone")) {
			WARDING_STONES.add(stone);
		}
	}

	private static LivingEntity nearestTarget(
			List<LivingEntity> targets, LivingEntity center, Predicate<LivingEntity> predicate
	) {
		return targets.stream()
				.filter(target -> target.isAlive() && predicate.test(target) && target.distanceToSqr(center) <= 16.0 * 16.0)
				.min(Comparator.comparingDouble(target -> target.distanceToSqr(center)))
				.orElse(null);
	}

	private static void damage(ServerLevel level, LivingEntity target, float amount) {
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, target.getX(), target.getEyeY(), target.getZ(),
				10, 0.1, 0.2, 0.1, 0.05);
		target.hurtServer(level, level.damageSources().fellOutOfWorld(), amount);
	}

	private static HolderSet<Structure> forbiddenStructures(ServerLevel level) {
		if (forbiddenStructures == null) {
			var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
			forbiddenStructures = HolderSet.direct(
					structures.getOrThrow(TRIAL_CHAMBERS), structures.getOrThrow(ABBEY));
		}
		return forbiddenStructures;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("matcha", path);
	}
}
