package monster.east.matchaff.mechanic;

import monster.east.matchaff.compat.EnderscapeCompat;
import net.minecraft.ChatFormatting;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

final class HeartMechanics {
	private static final int MAX_HEARTS = 60;
	private static final int DEFAULT_MINIMUM_HEARTS = 20;
	private static final int ABSOLUTE_MINIMUM_HEARTS = 6;
	private static final int CRYSTAL_HEART_COOLDOWN_TICKS = 20;
	private static final String MINIMUM_HEARTS_OBJECTIVE = "minimum_hearts";
	private static final String AGE_PROGRESS_OBJECTIVE = "matcha_heart_ages";
	private static final String HEART_MIGRATION_OBJECTIVE = "matcha_heart_ver";
	private static final int HEART_MIGRATION_VERSION = 2;
	private static final String[] AGE_ADVANCEMENTS = {
			"matcha:tutorial/obtain_copper", "matcha:tutorial/obtain_iron_ingot",
			"matcha:tutorial/obtain_diamond", "matcha:tutorial/enter_nether",
			"matcha:tutorial/obtain_electrum", "matcha:tutorial/obtain_adamant",
			"matcha:tutorial/find_stronghold"
	};
	private static final String HEARTS_OBJECTIVE = "Hearts";

	private HeartMechanics() {
	}

	static void registerCommand() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("undo_heartbreaker").executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					initializePlayerState(player);
					int floor = getStoredMinimumHearts(player);
					if (floor >= DEFAULT_MINIMUM_HEARTS) {
						context.getSource().sendFailure(Component.translatable("message.matcha.heart.minimum.maximum"));
						return 0;
					}
					int restored = Math.min(DEFAULT_MINIMUM_HEARTS, floor + 2);
					var scoreboard = player.level().getServer().getScoreboard();
					scoreboard.getOrCreatePlayerScore(player, scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE)).set(restored);
					context.getSource().sendSuccess(() -> Component.translatable("message.matcha.heart.minimum.restored", restored / 2), false);
					return 1;
				})));
	}

	static void initializeObjectives(MinecraftServer server) {
		var scoreboard = server.getScoreboard();
		if (scoreboard.getObjective(HEARTS_OBJECTIVE) == null) {
			scoreboard.addObjective(HEARTS_OBJECTIVE, ObjectiveCriteria.DUMMY,
					Component.literal("Hearts"), ObjectiveCriteria.RenderType.INTEGER, true,
					StyledFormat.NO_STYLE);
		}
		if (scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE) == null) {
			scoreboard.addObjective(MINIMUM_HEARTS_OBJECTIVE, ObjectiveCriteria.DUMMY,
					Component.literal(MINIMUM_HEARTS_OBJECTIVE), ObjectiveCriteria.RenderType.INTEGER, true,
					StyledFormat.NO_STYLE);
		}
		if (scoreboard.getObjective(AGE_PROGRESS_OBJECTIVE) == null) {
			scoreboard.addObjective(AGE_PROGRESS_OBJECTIVE, ObjectiveCriteria.DUMMY,
					Component.literal(AGE_PROGRESS_OBJECTIVE), ObjectiveCriteria.RenderType.INTEGER, true,
					StyledFormat.NO_STYLE);
		}
		if (scoreboard.getObjective(HEART_MIGRATION_OBJECTIVE) == null) {
			scoreboard.addObjective(HEART_MIGRATION_OBJECTIVE, ObjectiveCriteria.DUMMY,
					Component.literal(HEART_MIGRATION_OBJECTIVE), ObjectiveCriteria.RenderType.INTEGER, true,
					StyledFormat.NO_STYLE);
		}
	}

	/** Each player's progress lowers only that player's heart floor once per age. */
	static void manageAgeMilestones(ServerPlayer player) {
		if (player.tickCount % 20 != 0) {
			return;
		}
		var server = player.level().getServer();
		var scoreboard = server.getScoreboard();
		var minimumObjective = scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE);
		var ageObjective = scoreboard.getObjective(AGE_PROGRESS_OBJECTIVE);
		if (minimumObjective == null || ageObjective == null) {
			return;
		}
		Difficulty difficulty = WorldMechanics.cachedDifficulty(server);
		var ageScore = scoreboard.getOrCreatePlayerScore(player, ageObjective);
		int completedAges = ageScore.get();
		for (int i = 0; i < AGE_ADVANCEMENTS.length; i++) {
			int ageMask = 1 << i;
			if ((completedAges & ageMask) != 0
					|| !WorldMechanics.advancementDone(player, Identifier.parse(AGE_ADVANCEMENTS[i]))) {
				continue;
			}
			completedAges |= ageMask;
			ageScore.set(completedAges);
			int floor = getStoredMinimumHearts(player);
			if (floor <= ABSOLUTE_MINIMUM_HEARTS) {
				break;
			}
			floor -= 2;
			scoreboard.getOrCreatePlayerScore(player, minimumObjective).set(floor);
			announceMinimum(player, floor, difficulty != Difficulty.EASY && difficulty != Difficulty.PEACEFUL);
			if (difficulty == Difficulty.NORMAL && floor < 12) {
				WorldMechanics.raiseDifficulty(server);
			}
			break;
		}
	}

	private static void announceMinimum(ServerPlayer player, int floor, boolean mechanicMessage) {
		int index = (20 - floor) / 2;
		player.sendSystemMessage(
				Component.translatable("message.matcha.heart.minimum.warning." + index)
						.withStyle(style -> style.withColor(ChatFormatting.RED)), false);
		if (!mechanicMessage) {
			return;
		}
		player.sendSystemMessage(
				Component.translatable("message.matcha.heart.minimum.decreased", floor / 2)
						.withStyle(ChatFormatting.GRAY), false);
	}

	static void manageHearts(ServerPlayer player) {
		int current = getHearts(player);
		int hearts = Math.max(getMinimumHearts(player), current);
		if (hearts != current) {
			setHearts(player, hearts);
		}
		applyMaxHealth(player, hearts);
	}

	/** Called while a Crystal Heart is actively being consumed. */
	public static void useCrystalHeart(ServerPlayer player, ItemStack stack) {
		if (player.isCreative() || player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
			return;
		}
		ItemStack held = player.getItemInHand(player.getUsedItemHand());
		if (stack.isEmpty() || held.isEmpty() || !ItemStack.isSameItem(held, stack)
				|| held.get(DataComponents.DEATH_PROTECTION) == null) {
			return;
		}
		int hearts = getHearts(player);
		if (hearts >= MAX_HEARTS) {
			return;
		}
		if (player.getCooldowns().isOnCooldown(stack)) {
			return;
		}
		ItemStack cooldownStack = stack.copy();
		int countBefore = held.getCount();
		if (!EnderscapeCompat.hurtForCrystalHeart(player)) {
			return;
		}
		ItemStack heldAfter = player.getItemInHand(player.getUsedItemHand());
		if (player.isDeadOrDying() || heldAfter.getCount() >= countBefore) {
			return;
		}
		hearts = Math.min(MAX_HEARTS, hearts + 2);
		setHearts(player, hearts);
		applyMaxHealth(player, hearts);
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 10, false, false));
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20, 4, false, false));
		player.getCooldowns().addCooldown(cooldownStack, CRYSTAL_HEART_COOLDOWN_TICKS);
	}

	/** Removes one or two heart containers while respecting the current difficulty floor. */
	public static void loseHeart(ServerPlayer player) {
		int loss = WorldMechanics.cachedDifficulty(player.level().getServer()) == Difficulty.HARD ? 4 : 2;
		int hearts = Math.max(getMinimumHearts(player), getHearts(player) - loss);
		setHearts(player, hearts);
		applyMaxHealth(player, hearts);
	}

	private static int getMinimumHearts(ServerPlayer player) {
		Difficulty difficulty = WorldMechanics.cachedDifficulty(player.level().getServer());
		if (difficulty == Difficulty.EASY || difficulty == Difficulty.PEACEFUL) {
			return DEFAULT_MINIMUM_HEARTS;
		}
		return getStoredMinimumHearts(player);
	}

	private static int getStoredMinimumHearts(ServerPlayer player) {
		var scoreboard = player.level().getServer().getScoreboard();
		var objective = scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE);
		if (objective == null) {
			return DEFAULT_MINIMUM_HEARTS;
		}
		var score = scoreboard.getOrCreatePlayerScore(player, objective);
		int minimum = score.get();
		if (minimum < ABSOLUTE_MINIMUM_HEARTS || minimum > DEFAULT_MINIMUM_HEARTS) {
			minimum = DEFAULT_MINIMUM_HEARTS;
			score.set(minimum);
		}
		return minimum;
	}

	static void initializePlayerState(ServerPlayer player) {
		var scoreboard = player.level().getServer().getScoreboard();
		var heartsObjective = scoreboard.getObjective(HEARTS_OBJECTIVE);
		if (heartsObjective != null && scoreboard.getPlayerScoreInfo(player, heartsObjective) == null) {
			scoreboard.getOrCreatePlayerScore(player, heartsObjective).set(DEFAULT_MINIMUM_HEARTS);
		}
		var minimumObjective = scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE);
		if (minimumObjective != null && scoreboard.getPlayerScoreInfo(player, minimumObjective) == null) {
			scoreboard.getOrCreatePlayerScore(player, minimumObjective).set(DEFAULT_MINIMUM_HEARTS);
		}
		var ageObjective = scoreboard.getObjective(AGE_PROGRESS_OBJECTIVE);
		if (ageObjective != null && scoreboard.getPlayerScoreInfo(player, ageObjective) == null) {
			scoreboard.getOrCreatePlayerScore(player, ageObjective).set(completedAgeMask(player));
		}
		migrateLegacyHeartFloor(player);
	}

	/** Initializes legacy floors and repairs milestones already recorded without a floor decrease. */
	private static void migrateLegacyHeartFloor(ServerPlayer player) {
		var scoreboard = player.level().getServer().getScoreboard();
		var minimumObjective = scoreboard.getObjective(MINIMUM_HEARTS_OBJECTIVE);
		var ageObjective = scoreboard.getObjective(AGE_PROGRESS_OBJECTIVE);
		var migrationObjective = scoreboard.getObjective(HEART_MIGRATION_OBJECTIVE);
		if (minimumObjective == null || ageObjective == null || migrationObjective == null) {
			return;
		}
		var migration = scoreboard.getOrCreatePlayerScore(player, migrationObjective);
		int previousVersion = migration.get();
		if (previousVersion >= HEART_MIGRATION_VERSION) {
			return;
		}
		var ageScore = scoreboard.getOrCreatePlayerScore(player, ageObjective);
		var minimumScore = scoreboard.getOrCreatePlayerScore(player, minimumObjective);
		int completedAges;
		if (previousVersion < 1) {
			completedAges = completedAgeMask(player);
			ageScore.set(completedAges);
		} else {
			completedAges = ageScore.get();
		}
		minimumScore.set(minimumHeartsForAgeMask(completedAges));
		migration.set(HEART_MIGRATION_VERSION);
	}

	private static int minimumHeartsForAgeMask(int ageMask) {
		return Math.max(ABSOLUTE_MINIMUM_HEARTS, DEFAULT_MINIMUM_HEARTS - Integer.bitCount(ageMask) * 2);
	}

	private static int completedAgeMask(ServerPlayer player) {
		int mask = 0;
		for (int i = 0; i < AGE_ADVANCEMENTS.length; i++) {
			if (WorldMechanics.advancementDone(player, Identifier.parse(AGE_ADVANCEMENTS[i]))) {
				mask |= 1 << i;
			}
		}
		return mask;
	}

	private static void applyMaxHealth(Player player, int hearts) {
		AttributeInstance attribute = player.getAttribute(Attributes.MAX_HEALTH);
		if (attribute != null && (int) attribute.getBaseValue() != hearts) {
			attribute.setBaseValue(hearts);
		}
	}

	/** Hearts live in the per-world scoreboard so a new world starts fresh at 20. */
	private static int getHearts(ServerPlayer player) {
		var scoreboard = player.level().getServer().getScoreboard();
		var objective = scoreboard.getObjective(HEARTS_OBJECTIVE);
		if (objective == null) {
			return 20;
		}
		int hearts = scoreboard.getOrCreatePlayerScore(player, objective).get();
		// A zero score marks a brand-new player who has not died yet.
		return hearts <= 0 ? 20 : Math.clamp(hearts, ABSOLUTE_MINIMUM_HEARTS, MAX_HEARTS);
	}

	private static void setHearts(ServerPlayer player, int hearts) {
		var scoreboard = player.level().getServer().getScoreboard();
		var objective = scoreboard.getObjective(HEARTS_OBJECTIVE);
		if (objective != null) {
			scoreboard.getOrCreatePlayerScore(player, objective).set(
					Math.clamp(hearts, ABSOLUTE_MINIMUM_HEARTS, MAX_HEARTS));
		}
	}

}
