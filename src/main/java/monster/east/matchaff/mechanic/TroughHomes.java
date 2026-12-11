package monster.east.matchaff.mechanic;

import monster.east.matchaff.block.TroughBlock;
import monster.east.matchaff.block.RoostBlock;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Persistent association, validated only when its chunk is already loaded. */
public final class TroughHomes {
	private static final AttachmentType<GlobalPos> HOME = AttachmentRegistry.create(
			Identifier.fromNamespaceAndPath("matcha", "animal_trough"), b -> b.persistent(GlobalPos.CODEC));
	private TroughHomes() {}
	public static void init() { TroughBlock.initCache(); }
	public static boolean discoveryDue(Mob mob, long tick) {
		return Math.floorMod(tick, 600) == Math.floorMod(mob.getId(), 30) * 20L;
	}
	public static void assign(Mob mob, BlockPos pos, int radius) {
		BlockPos old = get(mob);
		if (old != null && mob.position().distanceToSqr(Vec3.atCenterOf(old)) < mob.position().distanceToSqr(Vec3.atCenterOf(pos))) return;
		mob.setAttached(HOME, GlobalPos.of(mob.level().dimension(), pos.immutable()));
		mob.setHomeTo(pos, radius);
	}
	public static boolean allowsStrolling(Mob mob) {
		if (mob instanceof Cow cow) return CowMechanics.hasTrough(cow);
		if (get(mob) != null) return true;
		if (!(mob instanceof Chicken chicken) || !BirdMechanics.isManaged(chicken) || !mob.hasHome()
				|| !(mob.level() instanceof ServerLevel level)) return false;
		BlockPos pos = mob.getHomePosition();
		return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
				&& level.getBlockState(pos).getBlock() instanceof RoostBlock;
	}
	public static BlockPos get(Mob mob) {
		GlobalPos home = mob.getAttached(HOME);
		return home != null && home.dimension().equals(mob.level().dimension()) ? home.pos() : null;
	}
	public static void remove(Mob mob, BlockPos pos) {
		GlobalPos home = mob.getAttached(HOME);
		if (home == null || !pos.equals(home.pos())) return;
		boolean sameDimension = home.dimension().equals(mob.level().dimension());
		mob.removeAttached(HOME);
		boolean pig = mob instanceof net.minecraft.world.entity.animal.pig.Pig;
		BlockPos next = mob.level() instanceof ServerLevel level ? TroughBlock.nearest(level, mob, pig, 30, sameDimension ? pos : null) : null;
		if (next != null) assign(mob, next, pig ? 12 : 20);
		else mob.setHomeTo(mob.blockPosition(), 13);
	}
	public static void discover(Mob mob, ServerLevel level, boolean pig, long tick) {
		if (get(mob) != null || !discoveryDue(mob, tick)) return;
		BlockPos nearest = TroughBlock.nearest(level, mob, pig, 30, null);
		if (nearest != null) assign(mob, nearest, pig ? 12 : 20);
	}
	public static void validate(Mob mob, ServerLevel level, boolean pig) {
		GlobalPos home = mob.getAttached(HOME);
		if (home == null) return;
		BlockPos pos = home.pos();
		if (!home.dimension().equals(level.dimension())) { remove(mob, pos); return; }
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null
				&& !level.getBlockState(pos).is(pig ? TroughBlock.PIG : TroughBlock.INSTANCE)) remove(mob, pos);
	}
}
