package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.StableMasterMechanics;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.ResetProfession;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(VillagerGoalPackages.class)
public abstract class StableMasterJobSiteMixin {
	@Redirect(method = "getCorePackage", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/behavior/ResetProfession;create()Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
	private static BehaviorControl<Villager> matcha$preserveStableMasterProfession() {
		// ResetProfession.create returns a OneShot; keep its memory requirements and vanilla behavior.
		OneShot<Villager> reset = (OneShot<Villager>) ResetProfession.create();
		return BehaviorBuilder.triggerIf(villager -> !StableMasterMechanics.isStableMaster(villager), reset);
	}
}
