package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.CowMechanics;
import net.minecraft.client.renderer.entity.CowRenderer;
import net.minecraft.client.renderer.entity.state.CowRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.cow.Cow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CowRenderer.class)
public abstract class CowRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/animal/cow/Cow;Lnet/minecraft/client/renderer/entity/state/CowRenderState;F)V", at = @At("TAIL"))
	private void matcha$animateCow(Cow cow, CowRenderState state, float partialTicks, CallbackInfo ci) {
		int remaining = CowMechanics.animationTicks(cow);
		if (remaining <= 0) return;
		state.walkAnimationSpeed = 0;
		state.yRot = 0;
		state.xRot = Mth.lerp(partialTicks, CowMechanics.grazingPitch(remaining + 1), CowMechanics.grazingPitch(remaining));
	}
}
