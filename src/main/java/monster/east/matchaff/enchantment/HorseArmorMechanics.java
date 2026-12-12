package monster.east.matchaff.enchantment;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;

final class HorseArmorMechanics {
	private static final Set<Horse> HORSES = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Map<UUID, Integer> REGEN_POWER = new HashMap<>();
	private HorseArmorMechanics() {}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> { if (entity instanceof Horse horse) HORSES.add(horse); });
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> HORSES.remove(entity));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { HORSES.clear(); REGEN_POWER.clear(); });
	}

	static void tick(MinecraftServer server) {
		REGEN_POWER.clear();
		for (Horse horse : List.copyOf(HORSES)) {
			if (horse.isRemoved() || !horse.isAlive() || !(horse.level() instanceof ServerLevel level)
					|| !level.isPositionEntityTicking(horse.blockPosition())) continue;
			var armour = horse.getItemBySlot(EquipmentSlot.BODY);
			if (armour.isEmpty()) {
				ShakudoRegenEnchantment.tickHorse(horse, false);
				continue;
			}
			var enchants = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			boolean shakudo = EnchantmentUtil.maxLevel(armour, enchants, EnchantmentUtil.id("shakudo_armour")) > 0;
			ShakudoRegenEnchantment.tickHorse(horse, shakudo);
			if (EnchantmentUtil.maxLevel(armour, enchants, EnchantmentUtil.id("cleanse_armor_maleffect")) > 0) {
				for (var effect : List.of(MobEffects.POISON, MobEffects.MINING_FATIGUE, MobEffects.WEAKNESS,
						MobEffects.BLINDNESS, MobEffects.DARKNESS, MobEffects.INFESTED, MobEffects.WEAVING,
						MobEffects.NAUSEA, MobEffects.OOZING, MobEffects.SLOWNESS)) horse.removeEffect(effect);
			}
			if (shakudo && !horse.getPassengers().isEmpty()) {
				var nearest = level.getNearestPlayer(horse.getX(), horse.getY() + 1, horse.getZ(), -1, false);
				if (nearest instanceof ServerPlayer player) REGEN_POWER.merge(player.getUUID(), 1, Integer::sum);
			}
			if (server.getTickCount() % 20 == 0
					&& EnchantmentUtil.maxLevel(armour, enchants, EnchantmentUtil.id("electrum_armour")) > 0) {
				WardingEnchantment.aura(horse, 2);
			}
		}
	}

	static int riderRegenPower(ServerPlayer player) { return REGEN_POWER.getOrDefault(player.getUUID(), 0); }
}
