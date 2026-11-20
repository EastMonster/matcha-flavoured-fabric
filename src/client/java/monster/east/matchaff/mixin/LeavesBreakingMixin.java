package monster.east.matchaff.mixin;

import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Fabric adds the mesh overload at the default mixin priority.
@Mixin(value = SubmitNodeCollection.class, priority = 900)
public abstract class LeavesBreakingMixin {
	@ModifyVariable(method = "submitBreakingBlockModel(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/List;Lnet/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh;IZ)V",
			at = @At("HEAD"), argsOnly = true, remap = false)
	private Mesh matcha$dropOutOfBoundsBreakingQuads(Mesh mesh) {
		boolean[] hasOutOfBounds = {false};
		mesh.forEach(quad -> {
			if (matcha$quadOutOfBounds(quad)) {
				hasOutOfBounds[0] = true;
			}
		});
		if (!hasOutOfBounds[0]) {
			return mesh;
		}
		MutableMesh filtered = Renderer.get().mutableMesh();
		mesh.forEach(quad -> {
			if (!matcha$quadOutOfBounds(quad)) {
				filtered.emitter().copyFrom(quad).emit();
			}
		});
		return filtered.immutableCopy();
	}

	@Unique
	private static boolean matcha$quadOutOfBounds(QuadView quad) {
		for (int i = 0; i < 4; i++) {
			if (quad.x(i) < 0.0F || quad.x(i) > 1.0F
					|| quad.y(i) < 0.0F || quad.y(i) > 1.0F
					|| quad.z(i) < 0.0F || quad.z(i) > 1.0F) {
				return true;
			}
		}
		return false;
	}
}
