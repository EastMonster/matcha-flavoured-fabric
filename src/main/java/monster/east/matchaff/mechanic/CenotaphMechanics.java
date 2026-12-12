package monster.east.matchaff.mechanic;

import com.mojang.serialization.Codec;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.waypoints.WaypointStyleAsset;
import net.minecraft.world.waypoints.WaypointStyleAssets;

final class CenotaphMechanics {
	private static final Identifier ADVANCEMENT = id("with_songs/altar");
	private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, id("chests/altar/abandoned_camp"));
	private static final ResourceKey<WaypointStyleAsset> STYLE = ResourceKey.create(WaypointStyleAssets.ROOT_ID, id("cenotaph"));
	private static final AttachmentType<Integer> ANIMATION = AttachmentRegistry.create(id("cenotaph_animation"), builder -> builder.persistent(Codec.INT));
	private static final Set<ItemEntity> ANIMATING = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Set<Pending> PENDING = new java.util.HashSet<>();
	private record Pending(ServerLevel level, BlockPos campfire, boolean wasLit) {}
	private CenotaphMechanics() {}
	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("matcha", path); }

	static void init() {
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (!(world instanceof ServerLevel level) || player.isSpectator()) return InteractionResult.PASS;
			var state = level.getBlockState(hit.getBlockPos());
			if (state.is(Blocks.SOUL_CAMPFIRE)) {
				PENDING.add(new Pending(level, hit.getBlockPos().immutable(), state.getValue(CampfireBlock.LIT)));
			}
			return InteractionResult.PASS;
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.hasAttached(ANIMATION)) ANIMATING.add(item);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> ANIMATING.remove(entity));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { PENDING.clear(); ANIMATING.clear(); });
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Pending pending : Set.copyOf(PENDING)) {
				PENDING.remove(pending);
				var state = pending.level().getBlockState(pending.campfire());
				if (!state.is(Blocks.SOUL_CAMPFIRE) || state.getValue(CampfireBlock.LIT) == pending.wasLit()) continue;
				boolean lit = state.getValue(CampfireBlock.LIT);
				for (ArmorStand stone : pending.level().getEntitiesOfClass(ArmorStand.class,
						new AABB(pending.campfire()).inflate(3), e -> e.entityTags().contains("altar"))) {
					BlockPos delta = stone.blockPosition().subtract(pending.campfire());
					if (delta.getY() != 2 || Math.abs(delta.getX()) + Math.abs(delta.getZ()) != 1) continue;
					if (lit) activate(pending.level(), stone, pending.campfire());
					else if (stone.entityTags().contains("looted")) setWaypoint(pending.level(), stone, false);
				}
			}
			for (ItemEntity item : Set.copyOf(ANIMATING)) {
				if (item.isRemoved()) { ANIMATING.remove(item); continue; }
				int ticks = item.getAttachedOrElse(ANIMATION, 0) - 1;
				if (ticks <= 0) { item.setNoGravity(false); item.removeAttached(ANIMATION); ANIMATING.remove(item); continue; }
				item.setAttached(ANIMATION, ticks);
				item.setNoGravity(true);
				item.setDeltaMovement(0, ticks <= 30 ? 0.01 : 0, 0);
				if (ticks % 5 == 0 && item.level() instanceof ServerLevel level)
					level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, item.getX(), item.getY() + 0.2, item.getZ(), 2, 0.15, 0.1, 0.15, 0);
			}
		});
	}

	private static void activate(ServerLevel level, ArmorStand stone, BlockPos campfire) {
		setWaypoint(level, stone, true);
		if (stone.entityTags().contains("looted")) return;
		stone.addTag("looted");
		BlockPos origin = campfire.offset(campfire.getX() - stone.blockPosition().getX(), 2, campfire.getZ() - stone.blockPosition().getZ());
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin)).create(LootContextParamSets.COMMAND);
		for (var stack : level.getServer().reloadableRegistries().getLootTable(LOOT).getRandomItems(params)) {
			ItemEntity item = new ItemEntity(level, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, stack);
			item.setDefaultPickUpDelay();
			item.setAttached(ANIMATION, 41);
			item.setNoGravity(true);
			if (level.addFreshEntity(item)) ANIMATING.add(item);
		}
		level.playSound(null, origin, SoundEvents.WEATHER_END_FLASH, SoundSource.AMBIENT, 1, 1);
		level.playSound(null, origin, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.5F, 1);
		var advancement = level.getServer().getAdvancements().get(ADVANCEMENT);
		Vec3 activationPos = stone.position().add(2 * (campfire.getX() - stone.blockPosition().getX()), -2,
				2 * (campfire.getZ() - stone.blockPosition().getZ()));
		if (advancement != null) for (var player : level.players())
			if (player.distanceToSqr(activationPos) <= 400) player.getAdvancements().award(advancement, "placed_trough");
	}

	private static void setWaypoint(ServerLevel level, ArmorStand stone, boolean enabled) {
		level.getWaypointManager().untrackWaypoint(stone);
		stone.getAttribute(Attributes.WAYPOINT_TRANSMIT_RANGE).setBaseValue(enabled ? 1000 : 0);
		if (!enabled) return;
		stone.waypointIcon().style = STYLE;
		stone.waypointIcon().color = java.util.Optional.of(0xFFFFFF);
		level.getWaypointManager().trackWaypoint(stone);
	}
}
