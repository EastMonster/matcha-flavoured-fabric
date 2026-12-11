package monster.east.matchaff.mechanic;

import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.TradeSet;
import monster.east.matchaff.mixin.HorseVariantAccessor;

public final class StableMasterMechanics {
	private static final ResourceKey<VillagerProfession> PROFESSION = ResourceKey.create(Registries.VILLAGER_PROFESSION, id("stable_master"));
	private static final ResourceKey<TradeSet> TRADES = ResourceKey.create(Registries.TRADE_SET, id("stable_master/level_1"));
	private static final Set<Villager> PENDING = Collections.newSetFromMap(new IdentityHashMap<>());
	private StableMasterMechanics() {}
	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("matcha", path); }

	public static void init() {
		Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, PROFESSION, new VillagerProfession(
				Component.translatable("entity.matcha.villager.stable_master"), poi -> poi.is(PoiTypes.FARMER), poi -> poi.is(PoiTypes.FARMER),
				ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_FARMER,
				Int2ObjectMap.ofEntries(Int2ObjectMap.entry(1, TRADES))));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Villager villager : Set.copyOf(PENDING)) {
				PENDING.remove(villager);
				if (villager.isRemoved() || !(villager.level() instanceof ServerLevel level)
						|| !villager.getVillagerData().profession().is(VillagerProfession.FARMER)) continue;
				if (villager.getTradingPlayer() instanceof ServerPlayer player) player.closeContainer();
				villager.setVillagerXp(0);
				villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), PROFESSION).withLevel(1));
				villager.refreshBrain(level);
				var horse = EntityTypes.HORSE.create(level, EntitySpawnReason.EVENT);
				if (horse != null) {
					horse.setPos(villager.getX(), villager.getY(), villager.getZ());
					horse.setAge(-12000);
					((HorseVariantAccessor) horse).matcha$setTypeVariant(300);
					horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
					if (level.addFreshEntity(horse)) horse.setLeashedTo(villager, true);
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
	}

	public static boolean isStableMaster(Villager villager) {
		return villager.getVillagerData().profession().is(PROFESSION);
	}

	public static void onTrade(Villager villager, MerchantOffer offer) {
		if (villager.getVillagerData().profession().is(VillagerProfession.FARMER)
				&& villager.getVillagerData().level() == 4
				&& BuiltInRegistries.ITEM.getKey(offer.getBaseCostA().getItem()).equals(id("crate_horse"))
				&& offer.getCostB().is(Items.SADDLE) && offer.getResult().is(Items.EMERALD)
				&& offer.getResult().getCount() == 2) PENDING.add(villager);
	}
}
