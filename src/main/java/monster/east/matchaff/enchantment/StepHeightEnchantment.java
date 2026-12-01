package monster.east.matchaff.enchantment;

import org.jspecify.annotations.NullMarked;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.EnchantmentEntityEffect;
import net.minecraft.world.phys.Vec3;

/** Tick updates follow movement state; the location effect removes the modifier on unequip. */
public record StepHeightEnchantment(double amount) implements EnchantmentEntityEffect {
	private static final Identifier MODIFIER = EnchantmentUtil.id("step_height_intrinsic");
	private static final MapCodec<StepHeightEnchantment> CODEC = RecordCodecBuilder.mapCodec(instance ->
			instance.group(Codec.DOUBLE.fieldOf("amount").forGetter(StepHeightEnchantment::amount))
					.apply(instance, StepHeightEnchantment::new));

	static void init() {
		Registry.register(BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE, EnchantmentUtil.id("step_height"), CODEC);
		Registry.register(BuiltInRegistries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE, EnchantmentUtil.id("step_height"), CODEC);
	}

	@NullMarked
	@Override
	public void apply(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, Entity entity, Vec3 position) {
		if (!(entity instanceof LivingEntity living)) return;
		var attribute = living.getAttribute(Attributes.STEP_HEIGHT);
		if (attribute == null) return;
		var current = attribute.getModifier(MODIFIER);
		if (entity.isSprinting() && !entity.isCrouching() && !entity.isSwimming()) {
			if (current == null || current.amount() != amount) {
				attribute.removeModifier(MODIFIER);
				attribute.addTransientModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_VALUE));
			}
		} else if (current != null) {
			attribute.removeModifier(MODIFIER);
		}
	}

	@NullMarked
	@Override
	public void onDeactivated(EnchantedItemInUse item, Entity entity, Vec3 position, int level) {
		if (entity instanceof LivingEntity living) {
			var attribute = living.getAttribute(Attributes.STEP_HEIGHT);
			if (attribute != null) attribute.removeModifier(MODIFIER);
		}
	}

	@NullMarked
	@Override
	public MapCodec<StepHeightEnchantment> codec() {
		return CODEC;
	}
}
