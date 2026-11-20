package monster.east.matchaff.mechanic;

import com.mojang.serialization.Codec;
import monster.east.matchaff.network.HeartContainerLossPayload;
import net.minecraft.ChatFormatting;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.biome.Biome;

/**
 * Matcha player mechanics, replacing the datapack's scoreboard/function tick
 * loop:
 *   * hunger bar is meaningless: food >= 10 drains (hunger 256), food <= 6 is
 *     force-saturated so sprinting always works; natural regen stays off
 *   * crystal hearts: actively used to gain hearts below the 30-heart cap,
 *     and provide vanilla death protection while held.
 *     Death costs two points and can push a player below 10 hearts; the
 *     per-player minimum starts at 20 and drops by 2 each time that player
 *     reaches an "age" milestone. Easy tracks the loss but keeps the
 *     effective 20-point floor.
 *   * sleeping skips 12 hours by day and wakes at morning by night
 *   * icy water in frozen biomes applies blindness, slowness and freeze damage
 *     (any freezing_protection level on the chest blocks it)
 *   * xp is wiped every tick; anvils are free (AnvilMenuMixin)
 */
public final class PlayerMechanics {
	private static final TagKey<Biome> FROZEN_BIOME = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("minecraft", "is_frozen"));
	private static final Identifier FREEZING_PROTECTION = Identifier.fromNamespaceAndPath("matcha", "freezing_protection");

	private PlayerMechanics() {
	}

	public static void init() {
		HeartMechanics.registerCommand();
		HeartContainerLossPayload.register();
		ServerPlayNetworking.registerGlobalReceiver(HeartContainerLossPayload.Request.TYPE, (payload, context) -> {
			DeathSettings settings = deathSettings(context.server());
			if (payload.update() && context.player().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
					&& settings.setEnabled(payload.enabled())) {
				context.server().getPlayerList().broadcastSystemMessage(
						Component.translatable(settings.enabled
								? "message.matcha.heart_container_loss_on_death.enabled"
								: "message.matcha.heart_container_loss_on_death.disabled")
								.withStyle(ChatFormatting.YELLOW), false);
				for (ServerPlayer player : context.server().getPlayerList().getPlayers()) {
					syncDeathSettings(player, settings.enabled);
				}
			} else {
				syncDeathSettings(context.player(), settings.enabled);
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			SleepMechanics.onServerStarted();
			HeartMechanics.initializeObjectives(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SleepMechanics.onServerStopped());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!server.tickRateManager().runsNormally()) {
				SleepMechanics.setSleepRate(server, 0);
				return;
			}
			SleepMechanics.manageSleep(server);
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				tick(player);
			}
		});
		ServerPlayerEvents.JOIN.register(player -> {
			HeartMechanics.initializePlayerState(player);
			SleepMechanics.sendSleepRate(player);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && deathSettings(player.level().getServer()).enabled) {
				loseHeart(player);
			}
		});
	}

	private static DeathSettings deathSettings(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(DeathSettings.TYPE);
	}

	private static void syncDeathSettings(ServerPlayer player, boolean enabled) {
		if (ServerPlayNetworking.canSend(player, HeartContainerLossPayload.TYPE)) {
			ServerPlayNetworking.send(player, new HeartContainerLossPayload(enabled));
		}
	}

	private static final class DeathSettings extends SavedData {
		private static final Codec<DeathSettings> CODEC = Codec.BOOL.optionalFieldOf("heart_container_loss_on_death", true)
				.xmap(DeathSettings::new, settings -> settings.enabled).codec();
		private static final SavedDataType<DeathSettings> TYPE = new SavedDataType<>(
				Identifier.fromNamespaceAndPath("matcha", "heart_container_loss_on_death"),
				() -> new DeathSettings(true), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
		private boolean enabled;

		private DeathSettings(boolean enabled) {
			this.enabled = enabled;
		}

		private boolean setEnabled(boolean enabled) {
			if (this.enabled == enabled) {
				return false;
			}
			this.enabled = enabled;
			setDirty();
			return true;
		}
	}

	private static void tick(ServerPlayer player) {
		HeartMechanics.initializePlayerState(player);
		SleepMechanics.manageSleepDuration(player);
		manageHunger(player);
		HeartMechanics.manageHearts(player);
		manageExperience(player);
		manageFreezingWater(player);
		HeartMechanics.manageAgeMilestones(player);
	}

	private static void manageHunger(Player player) {
		// The hunger bar is meaningless: keep it full so sprinting always works
		// and starvation never happens. Healing comes from eating food directly
		// (see FoodHealMixin) and from food effects.
		var foodData = player.getFoodData();
		if (foodData.getFoodLevel() < 20) {
			foodData.eat(20 - foodData.getFoodLevel(), 1.0F);
		}
	}

	private static void manageExperience(ServerPlayer player) {
		if (player.experienceLevel > 0 || player.totalExperience > 0) {
			player.giveExperienceLevels(-player.experienceLevel);
			player.giveExperiencePoints(-player.totalExperience);
		}
	}

	private static void manageFreezingWater(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		var level = player.level();
		var pos = player.blockPosition();
		if (player.isInWater()
				&& level.getBiome(pos).is(FROZEN_BIOME)
				&& !hasFreezingProtection(player)) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 4, true, false));
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, true, false));
			player.hurtServer(level, level.damageSources().freeze(), 1.0f);
		}
	}

	private static boolean hasFreezingProtection(ServerPlayer player) {
		ItemStack chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
		if (chest.isEmpty()) {
			return false;
		}
		Registry<Enchantment> enchantments = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder.Reference<Enchantment> holder = enchantments.get(FREEZING_PROTECTION).orElse(null);
		return holder != null
				&& chest.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(holder) > 0;
	}

	public static void useCrystalHeart(ServerPlayer player, ItemStack stack) {
		HeartMechanics.useCrystalHeart(player, stack);
	}

	public static void loseHeart(ServerPlayer player) {
		HeartMechanics.loseHeart(player);
	}

}
