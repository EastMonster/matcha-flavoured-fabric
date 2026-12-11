package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.StableMasterMechanics;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractVillager.class)
public abstract class StableMasterTradeMixin {
	@Inject(method = "notifyTrade", at = @At("TAIL"))
	private void matcha$afterTrade(MerchantOffer offer, CallbackInfo ci) {
		if ((Object) this instanceof Villager villager) StableMasterMechanics.onTrade(villager, offer);
	}
}
