package monster.east.matchaff.client;

import monster.east.matchaff.inventory.KettleMenu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import monster.east.matchaff.compat.TrinketsCompat;
import monster.east.matchaff.MatchaFlavouredFabric;
import monster.east.matchaff.entity.BirdEntities;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import monster.east.matchaff.network.AnglersAlmanacPayload;
import monster.east.matchaff.network.SleepFastForwardPayload;
import monster.east.matchaff.network.BlazeRodDropsPayload;
import monster.east.matchaff.network.HeartContainerLossPayload;

public final class MatchaFlavouredClient implements ClientModInitializer {
	private static final int CLOUD_TIME_SCALE = 100;
	private static int sleepRate;
	private static ClientLevel trackedLevel;
	private static long extraCloudTicks;
	private static volatile boolean leafExtensionsActive = true;
	public static final String NO_LEAF_EXTENSIONS_PACK = "matcha-flavoured:no_leaf_extensions";
	public static final String VANILLA_PREVIEW_PACK = "matcha-flavoured:vanilla_preview";
	public static final String TRINKETS_MATCHA_PACK = "matcha-flavoured:trinkets_matcha";

	@Override
	public void onInitializeClient() {
		MenuScreens.register(KettleMenu.TYPE, KettleScreen::new);
		EntityRendererRegistry.register(BirdEntities.DUCK, ChickenRenderer::new);
		EntityRendererRegistry.register(BirdEntities.SEAGULL, ChickenRenderer::new);
		EntityRendererRegistry.register(BirdEntities.BOBWHITE, ChickenRenderer::new);
		ScreenEvents.AFTER_INIT.register(PauseMenuSettings::afterInit);
		ItemTooltipCallback.EVENT.register(ItemTooltipHandler::appendFoodHealingTooltip);
		Identifier lorePhase = Identifier.fromNamespaceAndPath("matcha", "equipment_lore");
		ItemTooltipCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, lorePhase);
		ItemTooltipCallback.EVENT.register(lorePhase, ItemTooltipHandler::appendDynamicEquipmentLore);
		ItemTooltipCallback.EVENT.register(lorePhase, ItemTooltipHandler::appendRepairTooltip);
		ClientPlayNetworking.registerGlobalReceiver(SleepFastForwardPayload.TYPE, (payload, context) ->
				context.client().execute(() -> sleepRate = payload.active() ? CLOUD_TIME_SCALE : 0));
		ClientPlayNetworking.registerGlobalReceiver(AnglersAlmanacPayload.TYPE, (payload, context) -> {
			context.client().setScreenAndShow(new AnglersAlmanacScreen(payload));
			context.client().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F));
		});
		ClientPlayNetworking.registerGlobalReceiver(BlazeRodDropsPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					if (context.client().gui.screen() instanceof MatchaConfigScreen screen) {
						screen.updateBlazeRodDrops(payload.enabled());
					}
				}));
		ClientPlayNetworking.registerGlobalReceiver(HeartContainerLossPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					if (context.client().gui.screen() instanceof MatchaConfigScreen screen) {
						screen.updateHeartContainerLoss(payload.enabled());
					}
				}));
		ClientTickEvents.END_CLIENT_TICK.register(MatchaFlavouredClient::tickCloudTime);
		ClientTickEvents.END_CLIENT_TICK.register(DolabraVisuals::tick);
		if (FabricLoader.getInstance().isModLoaded(TrinketsCompat.MOD_ID)) {
			TrinketsCompatClient.init(lorePhase);
			ResourceLoader.registerBuiltinPack(
					Identifier.parse(TRINKETS_MATCHA_PACK),
					FabricLoader.getInstance().getModContainer("matcha-flavoured").orElseThrow(),
					Component.translatable("matcha.config.trinkets_matcha.pack"),
					PackActivationType.ALWAYS_ENABLED
			);
		}
		MatchaClientConfig.load();
		if (FabricLoader.getInstance().isModLoaded("sodium")) {
			ResourceLoader.registerBuiltinPack(
					Identifier.parse("matcha:sodium_compat"),
					FabricLoader.getInstance().getModContainer("matcha-flavoured").orElseThrow(),
					Component.literal("Matcha Flavoured: Sodium compatibility"),
					PackActivationType.ALWAYS_ENABLED
			);
		}
		if (FabricLoader.getInstance().isModLoaded("presencefootsteps")) {
			ResourceLoader.registerBuiltinPack(
					Identifier.parse("matcha:presence_footsteps_compat"),
					FabricLoader.getInstance().getModContainer("matcha-flavoured").orElseThrow(),
					Component.literal("Matcha Flavoured: Presence Footsteps compatibility"),
					PackActivationType.ALWAYS_ENABLED
			);
		}
		ClientLifecycleEvents.CLIENT_STARTED.register(MatchaFlavouredClient::refreshResourcePackState);
		InvalidateRenderStateCallback.EVENT.register(() -> refreshResourcePackState(Minecraft.getInstance()));
		ResourceLoader.registerBuiltinPack(
				Identifier.parse(NO_LEAF_EXTENSIONS_PACK),
				FabricLoader.getInstance().getModContainer("matcha-flavoured").orElseThrow(),
				Component.translatable("matcha.config.no_leaf_extensions.pack"),
				PackActivationType.NORMAL
		);
		ResourceLoader.registerBuiltinPack(
				Identifier.parse(VANILLA_PREVIEW_PACK),
				FabricLoader.getInstance().getModContainer("matcha-flavoured").orElseThrow(),
				Component.translatable("matcha.config.vanilla_preview.pack"),
				PackActivationType.NORMAL
		);
	}

	public static long acceleratedCloudTime(long gameTime) {
		return gameTime + extraCloudTicks;
	}

	private static void tickCloudTime(Minecraft client) {
		if (client.level != trackedLevel) {
			trackedLevel = client.level;
			extraCloudTicks = 0;
			sleepRate = 0;
		}
		if (client.level != null && sleepRate > 0) {
			extraCloudTicks += CLOUD_TIME_SCALE - 1L;
		}
	}

	public static boolean leafExtensionsActive() {
		return leafExtensionsActive;
	}

	private static void refreshResourcePackState(Minecraft client) {
		var selected = client.getResourcePackRepository().getSelectedIds();
		boolean active = selected.contains(VANILLA_PREVIEW_PACK);
		leafExtensionsActive = !active && !selected.contains(NO_LEAF_EXTENSIONS_PACK);
		boolean changed = active != MatchaFlavouredFabric.vanillaPreviewActive();
		MatchaFlavouredFabric.setVanillaPreviewActive(active);
		if (client.level != null && (active || changed)) {
			client.level.clearTintCaches();
		}
	}
}
