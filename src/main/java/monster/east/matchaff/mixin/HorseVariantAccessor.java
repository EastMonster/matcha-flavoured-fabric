package monster.east.matchaff.mixin;

import net.minecraft.world.entity.animal.equine.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Horse.class)
public interface HorseVariantAccessor {
	@Invoker("setTypeVariant")
	void matcha$setTypeVariant(int variant);
}
