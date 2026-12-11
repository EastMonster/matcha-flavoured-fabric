package monster.east.matchaff.mechanic;

import com.mojang.serialization.Codec;
import monster.east.matchaff.block.TroughBlock;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.minecraft.network.codec.ByteBufCodecs;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.CowSoundVariants;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Set;

/** Cow state belongs to each cow and survives unloading; no marker entities are needed. */
public final class CowMechanics {
	public static final TagKey<Item> EDIBLE = TagKey.create(Registries.ITEM, id("cow_edible"));
	private static final TagKey<Block> CROP_EDIBLE = TagKey.create(Registries.BLOCK, id("animal_affects/cow_edible"));
	private static final TagKey<Block> GRAZABLE = TagKey.create(Registries.BLOCK, id("animal_affects/cow_grazable"));
	private static final AttachmentType<Long> GRAZING_END = AttachmentRegistry.create(id("cow_grazing_end"),
			builder -> builder.syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
	private static final AttachmentType<Integer> MILK = timer("cow_milk_reserve");
	private static final AttachmentType<Integer> GRAZE = timer("cow_grazing_cooldown");
	private static final AttachmentType<Integer> HAPPY = timer("cow_happy_cooldown");
	private static final AttachmentType<Boolean> FED = AttachmentRegistry.create(id("cow_fed"), b -> b.persistent(Codec.BOOL));
	private static final AttachmentType<Boolean> SAD = AttachmentRegistry.create(id("cow_sad"), b -> b.persistent(Codec.BOOL));
	private static final AttachmentType<GlobalPos> TROUGH = AttachmentRegistry.create(id("cow_trough"), b -> b.persistent(GlobalPos.CODEC));
	private static final Set<Cow> COWS = Collections.newSetFromMap(new IdentityHashMap<>());
	private CowMechanics() {}
	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("matcha", path); }
	private static AttachmentType<Integer> timer(String path) { return AttachmentRegistry.create(id(path), b -> b.persistent(Codec.INT)); }

	public static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Cow cow) {
				COWS.add(cow);
				if (!cow.hasAttached(GRAZE)) cow.setAttached(GRAZE, delay(cow));
				if (!cow.hasHome()) home(cow, cow.blockPosition(), 15);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Cow cow) { cow.removeAttached(GRAZING_END); COWS.remove(cow); }
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> COWS.clear());
		ServerTickEvents.END_SERVER_TICK.register(CowMechanics::tick);
	}
	private static int delay(Cow cow) { return 150 + cow.getRandom().nextInt(151); }
	private static void home(Cow cow, BlockPos pos, int radius) {
		cow.setHomeTo(pos, radius);
		if (cow.getAttribute(Attributes.TEMPT_RANGE) != null) cow.getAttribute(Attributes.TEMPT_RANGE).setBaseValue(15);
	}
	private static BlockPos trough(Cow cow) {
		GlobalPos home = cow.getAttached(TROUGH);
		return home != null && home.dimension().equals(cow.level().dimension()) ? home.pos() : null;
	}
	public static boolean hasTrough(Cow cow) { return trough(cow) != null; }
	private static void assignTrough(Cow cow, BlockPos pos) {
		cow.setAttached(TROUGH, GlobalPos.of(cow.level().dimension(), pos.immutable()));
		home(cow, pos, cow.getAttachedOrElse(FED, false) ? 25 : 5);
	}
	public static int animationTicks(Cow cow) {
		return (int) Math.clamp(cow.getAttachedOrElse(GRAZING_END, 0L) - cow.level().getGameTime(), 0L, 30L);
	}
	public static float grazingPitch(int ticks) {
		return ticks > 23 || ticks >= 14 && ticks <= 20 || ticks >= 6 && ticks <= 10 ? 90 : 20;
	}
	static int grazingCooldownTicks(Cow cow) { return Math.max(0, cow.getAttachedOrElse(GRAZE, 0)) * 20; }
	public static void onTroughPlaced(ServerLevel level, BlockPos pos) {
		for (Cow cow : level.getEntitiesOfClass(Cow.class, new AABB(pos).inflate(50), Cow::isAlive)) {
			double d = cow.position().distanceToSqr(Vec3.atCenterOf(pos));
			if (d > 2500) continue;
			BlockPos old = trough(cow);
			if (old != null && cow.position().distanceToSqr(Vec3.atCenterOf(old)) < d) continue;
			assignTrough(cow, pos);
			level.sendParticles(ParticleTypes.HEART, cow.getX(), cow.getY() + 2, cow.getZ(), 1, 0.3, 0.1, 0.3, 0.1);
		}
	}
	public static void onTroughRemoved(ServerLevel level, BlockPos pos) {
		for (Cow cow : COWS) if (cow.level() == level && pos.equals(trough(cow))) {
			cow.removeAttached(TROUGH);
			BlockPos next = TroughBlock.nearest(level, cow, false, 50, pos);
			if (next != null) assignTrough(cow, next);
			else home(cow, cow.blockPosition(), 15);
		}
	}
	private static void tick(MinecraftServer server) {
		if (!server.tickRateManager().runsNormally() || server.getTickCount() % 20 != 0) return;
		for (Cow cow : COWS) {
			if (!cow.isAlive() || cow.isRemoved() || !(cow.level() instanceof ServerLevel level)
					|| !level.isPositionEntityTicking(cow.blockPosition())) continue;
			GlobalPos association = cow.getAttached(TROUGH);
			BlockPos trough = association == null ? null : association.pos();
			if (association != null) {
				boolean sameDimension = association.dimension().equals(level.dimension());
				boolean invalid = !sameDimension || (level.getChunkSource().getChunkNow(trough.getX() >> 4, trough.getZ() >> 4) != null
						&& !level.getBlockState(trough).is(TroughBlock.INSTANCE));
				if (invalid) {
					cow.removeAttached(TROUGH);
					BlockPos next = TroughBlock.nearest(level, cow, false, 50, sameDimension ? trough : null);
					if (next != null) assignTrough(cow, next); else home(cow, cow.blockPosition(), 15);
					trough = next;
				}
			}
			if (trough == null && TroughHomes.discoveryDue(cow, server.getTickCount())) {
				trough = TroughBlock.nearest(level, cow, false, 50, null);
				if (trough != null) assignTrough(cow, trough);
			}
			int happy = cow.getAttachedOrElse(HAPPY, 0);
			if (happy > 0) {
				cow.setAttached(HAPPY, --happy);
				if (happy == 0) { cow.removeAttached(FED); if (trough != null) home(cow, trough, 5); }
			}
			cow.setAttached(GRAZE, cow.getAttachedOrElse(GRAZE, 0) - 1);
		}
	}
	public static InteractionResult interact(Cow cow, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (cow.isBaby()) return InteractionResult.PASS;
		boolean bottle = stack.is(Items.GLASS_BOTTLE), bucket = stack.is(Items.BUCKET);
		if (bottle || bucket) {
			if (cow.level() instanceof ServerLevel level) {
				int reserve = cow.getAttachedOrElse(MILK, 0);
				if (reserve <= 0) {
					cow.hurtServer(level, level.damageSources().generic(), 0.1F);
					level.sendParticles(ParticleTypes.ANGRY_VILLAGER, cow.getX(), cow.getY()+1, cow.getZ(), 1, .3, .1, .3, .1);
				} else {
					ItemStack milk = bottle ? new ItemStack(BuiltInRegistries.ITEM.getValue(id("milk_bottle"))) : new ItemStack(Items.MILK_BUCKET);
					player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, milk));
					cow.setAttached(MILK, reserve - (bottle ? 1 : 4));
					cow.playSound(bottle ? SoundEvents.BOTTLE_FILL : SoundEvents.COW_MILK, 1, 1);
				}
			}
			return InteractionResult.SUCCESS;
		}
		if (stack.is(Items.HAY_BLOCK) && cow.getAge() == 0 && cow.canFallInLove()) {
			if (cow.level() instanceof ServerLevel) { stack.consume(1, player); cow.setInLove(player); }
			return InteractionResult.SUCCESS;
		}
		if (stack.is(EDIBLE) && cow.getAge() == 0 && cow.canFallInLove()) {
			if (cow.level() instanceof ServerLevel level) {
				stack.consume(1, player);
				cow.setAttached(GRAZE, cow.getAttachedOrElse(GRAZE, 0) - 60);
				if (trough(cow) == null) home(cow, cow.blockPosition(), 15);
				level.broadcastEntityEvent(cow, (byte) 18);
				cow.playSound(SoundEvents.COW_SOUNDS.get(CowSoundVariants.SoundSet.CLASSIC).ambientSound().value(), .25F, 1);
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}
	public static final class ForagingGoal extends Goal {
		private final Cow cow;
		private int ticks;
		private boolean crops;
		public ForagingGoal(Cow cow) { this.cow=cow; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }
		private BlockPos front() { return BlockPos.containing(cow.position().add(Vec3.directionFromRotation(0, cow.getYRot())).add(0, .5, 0)); }
		@Override public boolean canUse() {
			if (!cow.isAlive() || cow.isBaby() || cow.isVehicle()) return false;
			BlockPos trough = trough(cow);
			crops = trough != null && !cow.getAttachedOrElse(FED, false)
					&& cow.position().distanceToSqr(Vec3.atCenterOf(trough)) <= 64
					&& cow.level().getBlockState(front()).is(CROP_EDIBLE);
			return crops || (cow.getAttachedOrElse(GRAZE, 1) <= 0
					&& cow.level().getBlockState(cow.blockPosition()).is(GRAZABLE));
		}
		@Override public boolean canContinueToUse() { return ticks > 0 && cow.isAlive() && !cow.isVehicle(); }
		@Override public boolean requiresUpdateEveryTick() { return true; }
		@Override public void start() { ticks=30; cow.setAttached(GRAZING_END, cow.level().getGameTime() + ticks); cow.getNavigation().stop(); }
		@Override public void stop() { cow.removeAttached(GRAZING_END); }
		@Override public void tick() {
			if (!(cow.level() instanceof ServerLevel level)) return;
			--ticks;
			if (ticks == 26 || ticks == 16 || ticks == 6) cow.playSound(SoundEvents.CROP_BREAK, .4F, 1);
			if (ticks != 0) return;
			BlockPos target = crops ? front() : cow.blockPosition();
			var state = level.getBlockState(target);
			boolean wasFed = cow.getAttachedOrElse(FED, false);
			int gain = 0;
			if (crops && state.is(CROP_EDIBLE) && state.is(Blocks.WHEAT)) {
				gain = state.getValue(CropBlock.AGE) == 7 ? 5 : 2;
				level.setBlockAndUpdate(target, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 1));
				cow.setAttached(FED, true);
			} else if (crops && state.is(CROP_EDIBLE) && state.is(Blocks.HAY_BLOCK)) {
				gain = 10; level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState()); cow.setAttached(FED, true);
			} else if (crops && state.is(CROP_EDIBLE)) {
				// A tag-added food has no defined yield or regrowth rule; consume one block for one milk.
				gain = 1; level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState()); cow.setAttached(FED, true);
			} else if (!crops && state.is(GRAZABLE) && state.is(Blocks.SHORT_GRASS)) {
				gain = 1; level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
			} else if (!crops && state.is(GRAZABLE) && state.is(Blocks.TALL_GRASS)) {
				gain = 1; level.setBlockAndUpdate(target, Blocks.SHORT_GRASS.defaultBlockState());
			} else if (!crops && state.is(GRAZABLE)) {
				// Upstream grants milk for any tagged ground but only removes vanilla grass.
				gain = 1;
			}
			if (gain == 0) return;
			if (crops && level.getNearestPlayer(cow, -1) instanceof ServerPlayer player) {
				var advancement = level.getServer().getAdvancements().get(id("tutorial/cow_eats_block"));
				if (advancement != null) player.getAdvancements().award(advancement, "placed_trough");
			}
			int reserve = cow.getAttachedOrElse(MILK, 0);
			BlockPos associated = trough(cow);
			// Upstream labels this a sad-cow penalty; its selector also matches non-sad cows.
			if (wasFed && associated != null && cow.position().distanceToSqr(Vec3.atCenterOf(associated)) <= 49 && reserve <= 0) reserve--;
			cow.setAttached(MILK, reserve + gain);
			cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2, true, false));
			cow.setAttached(GRAZE, delay(cow));
			BlockPos trough = trough(cow);
			if (trough != null && cow.getAttachedOrElse(FED, false)) {
				// Upstream checks mood before setting fed when consuming trough food.
				boolean nearby = cow.position().distanceToSqr(Vec3.atCenterOf(trough)) <= 49;
				if (wasFed) {
					cow.setAttached(SAD, nearby);
					if (!nearby) cow.setAttached(HAPPY, 7200 + cow.getRandom().nextInt(601));
					else cow.removeAttached(HAPPY);
				}
				home(cow, trough, 25);
			}
			level.sendParticles(cow.getAttachedOrElse(SAD, false) ? ParticleTypes.ANGRY_VILLAGER : ParticleTypes.HEART,
				cow.getX(), cow.getY()+1.5, cow.getZ(), 1, .3, .1, .3, .1);
		}
	}
}
