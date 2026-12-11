package monster.east.matchaff.mixin;

import monster.east.matchaff.mechanic.CowMechanics;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractCow.class)
public abstract class CowInteractionMixin extends Animal {
	protected CowInteractionMixin(EntityType<? extends Animal> type, Level level) { super(type, level); }
	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void matcha$foraging(CallbackInfo ci) {
		if ((Object) this instanceof Cow cow) {
			this.goalSelector.addGoal(-1, new CowMechanics.ForagingGoal(cow));
			this.goalSelector.addGoal(3, new TemptGoal(cow, 1.25, item -> item.is(Items.HAY_BLOCK) || item.is(CowMechanics.EDIBLE), false));
		}
	}
	@Inject(method = "isFood", at = @At("HEAD"), cancellable = true)
	private void matcha$hayFood(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Cow && stack.is(Items.HAY_BLOCK)) cir.setReturnValue(true);
	}
}
