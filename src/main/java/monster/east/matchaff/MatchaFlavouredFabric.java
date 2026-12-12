package monster.east.matchaff;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import monster.east.matchaff.compat.CliffTreeCompat;
import monster.east.matchaff.compat.EnderscapeCompat;
import monster.east.matchaff.compat.FarmersDelightCompat;
import monster.east.matchaff.compat.ThirdPartyFoodCompat;
import monster.east.matchaff.compat.TrinketsCompat;
import monster.east.matchaff.block.TomatoCropBlock;
import monster.east.matchaff.enchantment.EnchantmentMechanics;
import monster.east.matchaff.entity.BirdEntities;
import monster.east.matchaff.item.*;
import monster.east.matchaff.inventory.KettleMenu;
import monster.east.matchaff.recipe.KettleBrewingRecipe;
import monster.east.matchaff.mechanic.*;
import monster.east.matchaff.network.SleepFastForwardPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.registry.VillagerInteractionRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ClearAllStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.RemoveStatusEffectsConsumeEffect;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.VillagerFood;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class MatchaFlavouredFabric implements ModInitializer {
	private static volatile boolean vanillaPreviewActive;

	public static boolean vanillaPreviewActive() {
		return vanillaPreviewActive;
	}

	public static void setVanillaPreviewActive(boolean active) {
		vanillaPreviewActive = active;
	}

	private static final List<String> SIMPLE_ITEMS = List.of(
			"amber", "opal", "ruby", "topaz",
			"fish_bones", "fox_pelt", "sulfur_goo", "tallow",
			"avesta", "divine_comedy", "enoch", "paradise_lost", "quran", "solomon", "tanakh"
	);

	@Override
	public void onInitialize() {
		HoningProgress.init();
		KettleBrewingRecipe.init();
		StableMasterMechanics.init();
		KettleMenu.init();
		BirdEntities.init();
		registerBlocks();
		initializeMechanics();
		registerDefaultComponents();
		registerItemsAndCreativeTabs();
	}

	private static void registerBlocks() {
		ResourceKey<Block> busterAppearance = ResourceKey.create(Registries.BLOCK,
				Identifier.fromNamespaceAndPath("matcha", "bedrock_buster"));
		// TNT's synchronized block state supplies its appearance without a custom renderer or block item.
		Registry.register(BuiltInRegistries.BLOCK, busterAppearance,
				new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.TNT).noLootTable().setId(busterAppearance)));
	}

	private static void initializeMechanics() {
		MatchaSounds.init();
		SleepFastForwardPayload.register();
		BlazeRodDropsMechanics.init();
		VanillaFoodDefaults.init();
		FarmersDelightCompat.init();
		ThirdPartyFoodCompat.init();
		CliffTreeCompat.init();
		EnderscapeCompat.init();
		PlayerMechanics.init();
		EnchantmentMechanics.init();
		TrinketsCompat.init();
		EffectsMechanics.init();
		GameplayMechanics.init();
		GudiMechanics.init();
		TroughHomes.init();
		PigMechanics.init();
		BirdMechanics.init();
		SheepMechanics.init();
		CowMechanics.init();
		FishingStatsMechanics.init();
		AnglersAlmanac.init();
		AbbeyMechanics.init();
		WorldMechanics.init();
		FoodHealMechanics.init();
	}

	private static void registerItemsAndCreativeTabs() {
		List<Item> items = new ArrayList<>(SIMPLE_ITEMS.stream().map(MatchaFlavouredFabric::register).toList());
		Item kettle = monster.east.matchaff.block.KettleBlock.register();
		Item trough = monster.east.matchaff.block.TroughBlock.register();
		Item pigTrough = monster.east.matchaff.block.TroughBlock.registerPig();
		List<Item> roosts = monster.east.matchaff.block.RoostBlock.register();
		List<Item> foods = registerFoods();
		List<EquipmentRegistrar.EquipmentItem> equipment = EquipmentRegistrar.registerAll();
		List<SimpleItemRegistrar.BatchItem> batchItems = SimpleItemRegistrar.registerAll();
		
		Item tomatoSeed = TomatoCropBlock.register();
		VillagerInteractionRegistries.registerCompostable(tomatoSeed);
		
		List<CreativeOrder.Entry> creativeItems = new ArrayList<>();
		items.forEach(item -> creativeItems.add(new CreativeOrder.Entry(item, CreativeModeTabs.INGREDIENTS)));
		foods.forEach(item -> creativeItems.add(new CreativeOrder.Entry(item, CreativeModeTabs.FOOD_AND_DRINKS)));
		equipment.forEach(entry -> creativeItems.add(new CreativeOrder.Entry(entry.item(), entry.tab())));
		batchItems.stream().filter(entry -> !entry.hidden())
				.forEach(entry -> creativeItems.add(new CreativeOrder.Entry(entry.item(), entry.tab())));
		creativeItems.add(new CreativeOrder.Entry(tomatoSeed, CreativeModeTabs.INGREDIENTS));
		creativeItems.add(new CreativeOrder.Entry(kettle, CreativeModeTabs.FUNCTIONAL_BLOCKS));
		creativeItems.add(new CreativeOrder.Entry(trough, CreativeModeTabs.FUNCTIONAL_BLOCKS));
		creativeItems.add(new CreativeOrder.Entry(pigTrough, CreativeModeTabs.FUNCTIONAL_BLOCKS));
		roosts.forEach(item -> creativeItems.add(new CreativeOrder.Entry(item, CreativeModeTabs.FUNCTIONAL_BLOCKS)));
		CreativeOrder.register(creativeItems);
		CreativeOrder.registerVanillaOverrides();
	}

	private static Item register(String name) {
		Item.Properties properties = new Item.Properties();
		switch (name) {
			case "avesta" -> properties.rarity(Rarity.RARE);
			case "divine_comedy" -> book(properties, "divine_comedy", Rarity.UNCOMMON,
					Component.translatable("item.matcha.divine_comedy.desc"));
			case "enoch" -> book(properties, "enoch", Rarity.RARE, Component.literal("ספר חנוך"));
			case "paradise_lost" -> book(properties, "paradise_lost", Rarity.UNCOMMON,
					Component.translatable("item.matcha.paradise_lost.desc"));
			case "quran" -> book(properties, "quran", Rarity.RARE, Component.literal("القرآن"));
			case "solomon" -> book(properties, "solomon", Rarity.EPIC,
					Component.translatable("item.matcha.solomon.desc"));
			case "tanakh" -> book(properties, "tanakh", Rarity.RARE, Component.literal("התנך"));
			default -> {
			}
		}
		return register(name, properties);
	}

	private static void book(Item.Properties properties, String name, Rarity rarity, Component lore) {
		properties.rarity(rarity)
				.component(DataComponents.ITEM_NAME, Component.translatable("item.matcha." + name))
				.component(DataComponents.MAX_STACK_SIZE, 64)
				.component(DataComponents.LORE, new ItemLore(List.of(
						lore.copy().withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))
				)));
	}

	/**
	 * Set vanilla repair materials and restore coloured display names.
	 * Some display names are coloured in the datapack. Item.Properties-level ITEM_NAME is
	 * overwritten by the default-component baker, and CUSTOM_NAME forces
	 * italics at render time, so the colour is applied through the runtime
	 * default-component event instead (renders non-italic).
	 */
	private static void registerDefaultComponents() {
		DefaultItemComponentEvents.MODIFY.register(context -> {
			context.modify(Items.ELYTRA, (builder, registries, ignored) -> builder.set(
					DataComponents.REPAIRABLE, new Repairable(HolderSet.direct(
							BuiltInRegistries.ITEM.wrapAsHolder(Items.HONEYCOMB),
							BuiltInRegistries.ITEM.wrapAsHolder(Items.FEATHER)))));
			for (String name : List.of(
					"amber", "opal", "ruby", "topaz",
					"baked_golden_apple", "braised_crimson_fungus", "braised_warped_fungus",
					"canned_golden_apples", "chorus_mochi", "crimson_stroganoff", "gnocchi",
					"golden_apple_empanada", "golden_carrot_cupcake", "golden_pickled_carrots",
					"golden_steamed_carrots", "pickled_crimson_fungus", "pickled_warped_fungus", "sweet_berry_toast", "warped_stroganoff",
					"warped_pizza", "hepatizon_elytra", "truffle"
			)) {
				int color = switch (name) {
					case "amber" -> 0xFFAA00;
					case "ruby" -> 0xFF5555;
					case "topaz", "baked_golden_apple", "canned_golden_apples", "golden_apple_empanada",
							"golden_carrot_cupcake", "golden_pickled_carrots", "golden_steamed_carrots", "truffle" -> 0xFFFF55;
					case "braised_crimson_fungus", "crimson_stroganoff", "pickled_crimson_fungus" -> 0xC54457;
					case "braised_warped_fungus", "pickled_warped_fungus", "warped_stroganoff", "warped_pizza" -> 0x3CC6C8;
					case "hepatizon_elytra" -> 0xAC7B5C;
					case "chorus_mochi" -> 0xAE6CBC;
					case "gnocchi" -> 0xE1BC62;
					case "sweet_berry_toast" -> 0xE85E8F;
					default -> 0xAB85AD;
				};
				Item item = Objects.requireNonNull(
						BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("matcha", name)),
						"Unknown gemstone: " + name
				);
				context.modify(item, (builder, registries, ignored) -> builder.set(
						DataComponents.ITEM_NAME,
						Component.translatable("item.matcha." + name).withColor(TextColor.fromRgb(color))));
			}
		});
	}

	private static Item register(String name, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("matcha", name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key,
				name.equals("tallow") ? new HoneycombItem(properties.setId(key)) : new Item(properties.setId(key)));
		if (name.equals("tallow")) {
			DispenserBlock.registerBehavior(item,
					Objects.requireNonNull(DispenserBlock.DISPENSER_REGISTRY.get(Items.HONEYCOMB)));
		}
		return item;
	}

	private static List<Item> registerFoods() {
		try (var stream = MatchaFlavouredFabric.class.getResourceAsStream("/matcha/foods.json")) {
			FoodDefinition[] definitions = new Gson().fromJson(
					new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8), FoodDefinition[].class
			);
			return Arrays.stream(definitions).map(MatchaFlavouredFabric::registerFood).toList();
		} catch (Exception exception) {
			throw new IllegalStateException("Could not load Matcha food definitions", exception);
		}
	}

	private static Item registerFood(FoodDefinition definition) {
		if (definition.components != null) {
			Item.Properties properties = new Item.Properties();
			definition.components.forEach((key, value) -> ItemComponents.apply(properties, key, value));
			return register(definition.id, properties);
		}
		Consumable.Builder consumable = Consumable.builder();
		if (definition.consumeSeconds != null) consumable.consumeSeconds(definition.consumeSeconds);
		if (definition.animation != null) consumable.animation(ItemUseAnimation.valueOf(definition.animation.toUpperCase()));
		if (definition.sound != null) consumable.sound(sound(definition.sound));
		if (definition.particles != null) consumable.hasConsumeParticles(definition.particles);

		for (ConsumeEffectDefinition effect : definition.effects) {
			switch (effect.type) {
				case "apply" -> {
					List<MobEffectInstance> instances = effect.effects.stream()
							.map(value -> new MobEffectInstance(
									mobEffect(value.id), value.duration, value.amplifier,
									value.ambient, value.particles, value.icon
							))
							.toList();
					consumable.onConsume(new ApplyStatusEffectsConsumeEffect(instances, effect.probability));
				}
				case "remove" -> consumable.onConsume(new RemoveStatusEffectsConsumeEffect(
						HolderSet.direct(effect.effectIds.stream().map(MatchaFlavouredFabric::mobEffect).toList())
				));
				case "clear" -> consumable.onConsume(new ClearAllStatusEffectsConsumeEffect());
				default -> throw new IllegalArgumentException("Unknown consume effect: " + effect.type);
			}
		}

		Item.Properties properties = new Item.Properties().food(
				new FoodProperties(definition.nutrition, definition.saturation, definition.alwaysEdible),
				consumable.build()
		);
		if (definition.maxStackSize != null) properties.stacksTo(definition.maxStackSize);
		if (definition.villagerFoodNutrition != null) {
			properties.component(DataComponents.VILLAGER_FOOD, new VillagerFood(definition.villagerFoodNutrition));
		}
		if (definition.customData != null) ItemComponents.apply(properties, "minecraft:custom_data", definition.customData);
		if (definition.remainder != null) {
			properties.usingConvertsTo(Objects.requireNonNull(
					BuiltInRegistries.ITEM.getValue(Identifier.parse(definition.remainder))
			));
		}
		if (definition.craftRemainder != null) {
			properties.craftRemainder(Objects.requireNonNull(
					BuiltInRegistries.ITEM.getValue(Identifier.parse(definition.craftRemainder))
			));
		}
		if (definition.lore != null) {
			JsonElement lore = definition.lore;
			if (lore.isJsonObject()) {
				JsonArray lines = new JsonArray();
				lines.add(lore);
				lore = lines;
			}
			ItemComponents.apply(properties, "minecraft:lore", lore);
		}
		return register(definition.id, properties);
	}

	private static Holder<MobEffect> mobEffect(String id) {
		return BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(id)).orElseThrow();
	}

	private static Holder<SoundEvent> sound(String id) {
		return BuiltInRegistries.SOUND_EVENT.get(Identifier.parse(id)).orElseThrow();
	}

	private record FoodDefinition(
			String id, int nutrition, float saturation, boolean alwaysEdible,
			Float consumeSeconds, String animation, String sound, Boolean particles,
			String remainder, String craftRemainder, Integer maxStackSize, Integer villagerFoodNutrition, JsonElement lore,
			List<ConsumeEffectDefinition> effects, Map<String, JsonElement> components, JsonElement customData
	) {}

	private record ConsumeEffectDefinition(
			String type, float probability, List<StatusEffectDefinition> effects, List<String> effectIds
	) {}

	private record StatusEffectDefinition(
			String id, int duration, int amplifier, boolean ambient, boolean particles, boolean icon
	) {}
}
