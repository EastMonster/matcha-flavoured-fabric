package monster.east.matchaff.mechanic;

import java.util.Set;
import monster.east.matchaff.item.HoningProgress;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Tool and weapon progression, based on the upstream indev equipment rules. */
public final class HoningMechanics {
	private static final Set<String> VANILLA_MATERIALS = Set.of("copper", "iron", "golden", "diamond", "netherite");
	private static final Set<String> MATCHA_MATERIALS = Set.of("copper", "iron", "diamond", "adamant", "steel", "electrum", "hepatizon", "shakudo");
	private static final Set<String> KINDS = Set.of("axe", "pickaxe", "shovel", "hoe", "dolabra", "mattock", "sword", "spear");
	private HoningMechanics() {}

	private record Rule(String material, String kind) {
		boolean weapon() { return kind.equals("sword") || kind.equals("spear"); }
	}

	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("matcha", path); }

	private static Rule rule(ItemStack stack) {
		Identifier item = BuiltInRegistries.ITEM.getKey(stack.getItem());
		String path = item.getPath();
		int separator = path.indexOf('_');
		if (separator < 0) return null;
		String material = path.substring(0, separator);
		String kind = path.substring(separator + 1);
		if (!KINDS.contains(kind)) return null;
		if (item.getNamespace().equals("minecraft") && VANILLA_MATERIALS.contains(material)
				&& !kind.equals("dolabra") && !kind.equals("mattock")) return new Rule(material, kind);
		if (item.getNamespace().equals("matcha") && MATCHA_MATERIALS.contains(material)) return new Rule(material, kind);
		return null;
	}

	public static void durabilityChanged(ServerPlayer player, ItemStack stack, int newDamage) {
		if (stack != player.getMainHandItem() || newDamage == stack.getDamageValue()) return;
		Rule rule = rule(stack);
		if (rule != null && newDamage < stack.getMaxDamage()) gain(player, stack, rule);
	}

	private static void gain(ServerPlayer player, ItemStack stack, Rule rule) {
		if (stack.has(DataComponents.WAXED) || !stack.isDamageableItem()) return;
		HoningProgress old = stack.getOrDefault(HoningProgress.TYPE, new HoningProgress(0, 0));
		if (old.level() >= 6) return;
		if (old.xp() < stack.getMaxDamage()) {
			stack.set(HoningProgress.TYPE, new HoningProgress(old.xp() + 1, old.level()));
			return;
		}
		int level = old.level() + 1;
		stack.set(HoningProgress.TYPE, new HoningProgress(0, level));
		applyLevel(player, stack, rule, level);
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP),
				SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 0.25F, 0.75F, player.getRandom().nextLong()));
		var advancement = player.level().getServer().getAdvancements().get(id("tutorial/hone_tool"));
		if (advancement != null) player.getAdvancements().award(advancement, "hone_tool");
	}

	private static void applyLevel(ServerPlayer player, ItemStack stack, Rule rule, int level) {
		ItemEnchantments.Mutable enchants = new ItemEnchantments.Mutable(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
		boolean gold = rule.material().equals("golden");
		if (rule.weapon()) {
			if (level == 1 || level >= 3) add(player, enchants, "minecraft:sharpness", 1, 5);
			if (level == 2 || level == 4 || level == 5) add(player, enchants, "minecraft:unbreaking", 1, 3);
			if (gold && (level == 3 || level == 5)) add(player, enchants, "minecraft:looting", 1, 3);
			if (rule.material().equals("steel") && level == 6) add(player, enchants, "minecraft:knockback", 1, 2);
		} else {
			if (level == 1 || level == 2 || level == 4) add(player, enchants, "minecraft:unbreaking", 1, 3);
			if (level >= 2) add(player, enchants, "minecraft:efficiency", 1, 5);
			if (rule.kind().equals("axe") && (level == 6 || (!gold && (level == 2 || level == 4)))) add(player, enchants, "minecraft:sharpness", 1, 5);
			if (gold && rule.kind().equals("axe") && (level == 3 || level == 5)) add(player, enchants, "minecraft:looting", 1, 3);
			if (rule.material().equals("steel") && rule.kind().equals("axe") && level == 6) add(player, enchants, "minecraft:knockback", 1, 2);
			if (gold && level == 6) {
				add(player, enchants, "matcha:electrum_tool", 2, 255);
				add(player, enchants, "minecraft:fortune", -1, 255);
			}
		}
		stack.set(DataComponents.ENCHANTMENTS, enchants.toImmutable());
	}

	private static void add(ServerPlayer player, ItemEnchantments.Mutable enchants, String name, int amount, int maximum) {
		var registry = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		var holder = registry.get(Identifier.parse(name)).orElse(null);
		if (holder == null) return;
		int old = enchants.getLevel(holder);
		if (amount > 0 && old >= maximum) return;
		enchants.set(holder, Math.clamp(old + amount, 0, maximum));
	}
}
