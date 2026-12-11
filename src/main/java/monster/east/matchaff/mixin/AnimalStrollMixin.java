package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.TroughHomes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RandomStrollGoal.class)
public abstract class AnimalStrollMixin {
	@Redirect(method = "canUse", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/PathfinderMob;getNoActionTime()I"))
	private int matcha$allowAssociatedAnimalsToStroll(PathfinderMob mob) {
		return TroughHomes.allowsStrolling(mob) ? 0 : mob.getNoActionTime();
	}
}
