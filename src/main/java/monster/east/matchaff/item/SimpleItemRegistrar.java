package monster.east.matchaff.item;

import org.jspecify.annotations.NullMarked;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.core.dispenser.FlintAndSteelDispenseItemBehavior;
import net.minecraft.core.dispenser.ShearsDispenseItemBehavior;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemFrameItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.level.block.DispenserBlock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registers the Matcha fish and simple item definition batches.
 *
 * <p>The datapack used vanilla items as carriers (salmon, compass, tipped
 * arrow, ...), so each migrated item keeps its original carrier's behaviour by
 * registering the same vanilla {@link Item} subclass the carrier used.</p>
 */
public final class SimpleItemRegistrar {
	private static final Logger LOGGER = LoggerFactory.getLogger("matcha");
	private static final List<String> RESOURCES = List.of(
			"/matcha/fish.json", "/matcha/simple_items.json", "/matcha/drinks.json", "/matcha/blessings.json", "/matcha/behavior_music.json"
	);

	private SimpleItemRegistrar() {
	}

	public static List<BatchItem> registerAll() {
		List<BatchItem> items = new ArrayList<>();
		for (String resource : RESOURCES) {
			items.addAll(registerFile(resource));
		}
		return items;
	}

	private static List<BatchItem> registerFile(String resource) {
		try (var stream = SimpleItemRegistrar.class.getResourceAsStream(resource)) {
			BatchDefinition[] definitions = new Gson().fromJson(
					new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8),
					BatchDefinition[].class
			);
			List<BatchItem> items = Arrays.stream(definitions).map(SimpleItemRegistrar::register).toList();
			LOGGER.info("Registered {} Matcha items from {}", items.size(), resource);
			return items;
		} catch (Exception exception) {
			throw new IllegalStateException("Could not load Matcha definitions from " + resource, exception);
		}
	}

	private static BatchItem register(BatchDefinition definition) {
		Item.Properties properties = new Item.Properties();
		if (definition.carrier != null) {
			CarrierDefaults.apply(properties, definition.carrier);
		}
		if (definition.craftRemainder != null) {
			properties.craftRemainder(Objects.requireNonNull(
					BuiltInRegistries.ITEM.getValue(Identifier.parse(definition.craftRemainder))));
		}
		for (Map.Entry<String, JsonElement> entry : definition.components.entrySet()) {
			ItemComponents.apply(properties, entry.getKey(), entry.getValue());
		}
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("matcha", definition.id));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, createItem(definition, properties.setId(key)));
		if (item instanceof ArrowItem || item instanceof ThrowablePotionItem || item instanceof EggItem) {
			DispenserBlock.registerProjectileBehavior(item);
		} else if (item instanceof ShearsItem) {
			DispenserBlock.registerBehavior(item, new ShearsDispenseItemBehavior());
		} else if (item instanceof FlintAndSteelItem) {
			DispenserBlock.registerBehavior(item, new FlintAndSteelDispenseItemBehavior());
		} else if (item instanceof BrushItem) {
			DispenserBlock.registerBehavior(item, Objects.requireNonNull(DispenserBlock.DISPENSER_REGISTRY.get(Items.BRUSH)));
		}
		return new BatchItem(item, tab(definition.tab), definition.hidden);
	}


	private static Item createItem(BatchDefinition definition, Item.Properties properties) {
		return switch (definition.type) {
			case "item" -> switch (definition.id) {
				case "crystal_heart" -> new CrystalHeartItem(properties);
				case "beacon_kindling" -> new BeaconKindlingItem(properties);
				case "warding_stone" -> new WardingStoneItem(properties);
				default -> new Item(properties);
			};
			case "arrow" -> "minecraft:tipped_arrow".equals(definition.carrier)
					? new MatchaTippedArrowItem(properties)
					: new ArrowItem(properties);
			case "bow" -> new BowItem(properties);
			case "egg" -> new EggItem(properties);
			case "brush" -> new BrushItem(properties);
			case "compass" -> new CompassItem(properties);
			case "shears" -> new ShearsItem(properties);
			case "flint_and_steel" -> new FlintAndSteelItem(properties);
			case "splash_potion" -> new SplashPotionItem(properties) {
				@Override
				public Component getName(ItemStack stack) {
					return stack.getOrDefault(DataComponents.ITEM_NAME, Component.translatable(getDescriptionId()));
				}

				@Override
				public ItemStack getDefaultInstance() { return new ItemStack(this); }
			};
			case "lingering_potion" -> new LingeringPotionItem(properties) {
				@Override
				public Component getName(ItemStack stack) {
					return stack.getOrDefault(DataComponents.ITEM_NAME, Component.translatable(getDescriptionId()));
				}

				@Override
				public ItemStack getDefaultInstance() { return new ItemStack(this); }
			};
			case "spawn_egg" -> new SpawnEggItem(properties);
			case "item_frame" -> new ItemFrameItem(EntityTypes.ITEM_FRAME, properties);
			case "instrument" -> definition.id.endsWith("_gudi") ? new GudiItem(properties) : new InstrumentItem(properties);
			case "music_disc" -> new Item(properties);
			case "potion" -> new PotionItem(properties);
			case "book" -> new WritableBookItem(properties);
			case "shield" -> new ShieldItem(properties);
			default -> throw new IllegalArgumentException("Unknown item type: " + definition.type);
		};
	}

	private static final class MatchaTippedArrowItem extends TippedArrowItem {
		private MatchaTippedArrowItem(Item.Properties properties) {
			super(properties);
		}

		@NullMarked
		@Override
		public ItemStack getDefaultInstance() {
			return new ItemStack(this);
		}
	}

	private static ResourceKey<CreativeModeTab> tab(String tab) {
		return switch (tab) {
			case "combat" -> CreativeModeTabs.COMBAT;
			case "functional_blocks" -> CreativeModeTabs.FUNCTIONAL_BLOCKS;
			case "tools" -> CreativeModeTabs.TOOLS_AND_UTILITIES;
			case "ingredients" -> CreativeModeTabs.INGREDIENTS;
			case "foods" -> CreativeModeTabs.FOOD_AND_DRINKS;
			case "spawn_eggs" -> CreativeModeTabs.SPAWN_EGGS;
			default -> throw new IllegalArgumentException("Unknown creative tab: " + tab);
		};
	}

	public record BatchItem(Item item, ResourceKey<CreativeModeTab> tab, boolean hidden) {
	}

	private static final class BatchDefinition {
		private String id;
		private String type;
		private String tab;
		private String carrier;
		private String craftRemainder;
		private boolean hidden;
		private Map<String, JsonElement> components;
	}
}
