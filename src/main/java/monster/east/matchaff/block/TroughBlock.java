package monster.east.matchaff.block;

import monster.east.matchaff.mechanic.CowMechanics;
import monster.east.matchaff.mechanic.PigMechanics;
import monster.east.matchaff.mechanic.SheepMechanics;
import monster.east.matchaff.mixin.PoiTypesAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.ChunkPos;
import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A real block replaces the datapack's cauldron, display entity and marker. */
public final class TroughBlock extends Block {
	public static final ResourceKey<PoiType> CATTLE_POI = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Identifier.fromNamespaceAndPath("matcha", "trough"));
	public static final ResourceKey<PoiType> PIG_POI = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Identifier.fromNamespaceAndPath("matcha", "pig_trough"));
	public static TroughBlock INSTANCE;
	public static TroughBlock PIG;
	private static final int CACHE_TICKS = 600;
	private record CacheKey(long chunk, boolean pig) {}
	private record CacheEntry(long expiresAt, List<BlockPos> positions) {}
	private static final Map<ServerLevel, Map<CacheKey, CacheEntry>> CACHE = new IdentityHashMap<>();
	private static final Map<ServerLevel, Map<Long, Long>> CHANGED = new IdentityHashMap<>();
	private final boolean pig;

	public static void initCache() {
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			long key = chunk.getPos().pack();
			invalidate(level, key);
			var changed = CHANGED.get(level);
			if (changed != null) { changed.remove(key); if (changed.isEmpty()) CHANGED.remove(level); }
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { CACHE.clear(); CHANGED.clear(); });
	}

	private static void invalidate(ServerLevel level, long chunk) {
		var entries = CACHE.get(level);
		if (entries == null) return;
		entries.remove(new CacheKey(chunk, false));
		entries.remove(new CacheKey(chunk, true));
		if (entries.isEmpty()) CACHE.remove(level);
	}

	private static void changed(ServerLevel level, BlockPos pos) {
		long chunk = ChunkPos.containing(pos).pack();
		invalidate(level, chunk);
		CHANGED.computeIfAbsent(level, ignored -> new HashMap<>()).put(chunk, (long) level.getServer().getTickCount());
	}

	private static List<BlockPos> candidates(ServerLevel level, int x, int z, boolean pig) {
		var entries = CACHE.computeIfAbsent(level, ignored -> new HashMap<>());
		var chunk = new ChunkPos(x, z);
		var key = new CacheKey(chunk.pack(), pig);
		long tick = level.getServer().getTickCount();
		var changes = CHANGED.get(level);
		Long changedAt = changes == null ? null : changes.get(chunk.pack());
		boolean settling = changedAt != null && tick - changedAt <= 1;
		if (changedAt != null && !settling) { changes.remove(chunk.pack()); if (changes.isEmpty()) CHANGED.remove(level); }
		var cached = entries.get(key);
		if (!settling && cached != null && tick < cached.expiresAt()) return cached.positions();
		var positions = level.getPoiManager().getInChunk(holder -> holder.is(pig ? PIG_POI : CATTLE_POI),
				chunk, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY)
				.map(record -> record.getPos().immutable()).toList();
		// POI updates can lag block callbacks; never cache a transient result.
		if (!settling) entries.put(key, new CacheEntry(tick + CACHE_TICKS, positions));
		return positions;
	}

	private TroughBlock(BlockBehaviour.Properties properties, boolean pig) { super(properties); this.pig = pig; }

	public static Item register() {
		return register(false);
	}

	public static Item registerPig() { return register(true); }

	private static Item register(boolean pig) {
		Identifier id = Identifier.fromNamespaceAndPath("matcha", pig ? "pig_trough" : "trough");
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
		TroughBlock block = Registry.register(BuiltInRegistries.BLOCK, blockKey,
				new TroughBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CAULDRON).setId(blockKey), pig));
		if (pig) PIG = block; else INSTANCE = block;
		var states = Set.copyOf(block.getStateDefinition().getPossibleStates());
		var holder = Registry.registerForHolder(BuiltInRegistries.POINT_OF_INTEREST_TYPE, pig ? PIG_POI : CATTLE_POI, new PoiType(states, 0, 1));
		states.forEach(state -> PoiTypesAccessor.matcha$typesByState().put(state, holder));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
		return Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey)));
	}

	public static @Nullable BlockPos nearest(ServerLevel level, Mob mob, boolean pig, int radius, @Nullable BlockPos excluded) {
		BlockPos center = mob.blockPosition();
		int minX = Math.floorDiv(center.getX() - radius, 16), maxX = Math.floorDiv(center.getX() + radius, 16);
		int minZ = Math.floorDiv(center.getZ() - radius, 16), maxZ = Math.floorDiv(center.getZ() + radius, 16);
		BlockPos best = null;
		double bestDistance = radius * radius;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				var chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) continue;
				for (BlockPos pos : candidates(level, x, z, pig)) {
					if (pos.equals(excluded) || !chunk.getBlockState(pos).is(pig ? PIG : INSTANCE)) continue;
					double distance = mob.position().distanceToSqr(Vec3.atCenterOf(pos));
					if (distance <= bestDistance) { best = pos; bestDistance = distance; }
				}
			}
		}
		return best;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Blocks.CAULDRON.defaultBlockState().getShape(level, pos, context);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Blocks.CAULDRON.defaultBlockState().getCollisionShape(level, pos, context);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		super.onPlace(state, level, pos, oldState, movedByPiston);
		if (level instanceof ServerLevel server && !oldState.is(this)) {
			changed(server, pos);
			if (pig) PigMechanics.onTroughPlaced(server, pos);
			else { CowMechanics.onTroughPlaced(server, pos); SheepMechanics.onTroughPlaced(server, pos); }
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		if (!level.getBlockState(pos).is(this)) {
			changed(level, pos);
			if (pig) PigMechanics.onTroughRemoved(level, pos);
			else { CowMechanics.onTroughRemoved(level, pos); SheepMechanics.onTroughRemoved(level, pos); }
		}
	}
}
