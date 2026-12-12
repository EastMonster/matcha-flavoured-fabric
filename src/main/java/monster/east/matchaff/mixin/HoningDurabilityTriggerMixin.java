package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.HoningMechanics;
import net.minecraft.advancements.triggers.ItemDurabilityTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemDurabilityTrigger.class)
public abstract class HoningDurabilityTriggerMixin {
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"))
	private void matcha$honeTool(ServerPlayer player, ItemStack stack, int newDamage, CallbackInfo ci) {
		HoningMechanics.durabilityChanged(player, stack, newDamage);
	}
}
