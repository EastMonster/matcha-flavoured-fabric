package monster.east.matchaff.mechanic;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import monster.east.matchaff.network.SleepFastForwardPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class SleepMechanics {
	private static int sleepRate;
	private static final Map<UUID, Integer> SLEEP_REMAINING = new HashMap<>();

	private SleepMechanics() {
	}

	static void onServerStarted() {
		sleepRate = 0;
		SLEEP_REMAINING.clear();
	}

	static void onServerStopped() {
		SLEEP_REMAINING.clear();
	}

	// The gamerule controls how many players must sleep; once that threshold is
	// met, the upstream-normalized sleep rate is always 300 ticks per tick.
	static void manageSleep(MinecraftServer server) {
		int active = 0;
		int sleeping = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.level().dimension() != Level.OVERWORLD || player.isSpectator()) {
				continue;
			}
			active++;
			if (player.isSleeping()) {
				sleeping++;
				SLEEP_REMAINING.computeIfAbsent(player.getUUID(), ignored -> calculateSleepDuration(server));
			} else {
				SLEEP_REMAINING.remove(player.getUUID());
			}
		}
		if (active == 0 || sleeping == 0) {
			setSleepRate(server, 0);
			return;
		}
		int percentage = server.getGameRules().get(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
		int needed = Math.max(1, (int) Math.ceil(active * percentage / 100.0));
		if (sleeping < needed) {
			setSleepRate(server, 0);
			return;
		}
		int rate = 300;
		setSleepRate(server, rate);
		var clock = server.registryAccess()
				.lookupOrThrow(Registries.WORLD_CLOCK)
				.getOrThrow(WorldClocks.OVERWORLD);
		server.clockManager().addTicks(clock, rate);
	}

	private static int calculateSleepDuration(MinecraftServer server) {
		long currentTime = Math.floorMod(server.overworld().getOverworldClockTime(), 72_000L);
		if (currentTime >= 36_000L && currentTime <= 69_000L) {
			return (int) (72_000L - currentTime);
		}
		return 36_000;
	}

	static void manageSleepDuration(ServerPlayer player) {
		UUID uuid = player.getUUID();
		if (!player.isSleeping()) {
			SLEEP_REMAINING.remove(uuid);
			return;
		}
		Integer remaining = SLEEP_REMAINING.get(uuid);
		if (remaining == null || sleepRate <= 0) {
			return;
		}
		remaining -= sleepRate;
		if (remaining <= 0) {
			player.stopSleepInBed(false, true);
			MinecraftServer server = player.level().getServer();
			server.setWeatherParameters(ServerLevel.RAIN_DELAY.sample(server.overworld().getRandom()), 0, false, false);
			SLEEP_REMAINING.remove(uuid);
		} else {
			SLEEP_REMAINING.put(uuid, remaining);
		}
	}

	static void setSleepRate(MinecraftServer server, int rate) {
		if (sleepRate == rate) {
			return;
		}
		sleepRate = rate;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendSleepRate(player);
		}
	}

	static void sendSleepRate(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, SleepFastForwardPayload.TYPE)) {
			ServerPlayNetworking.send(player, new SleepFastForwardPayload(sleepRate > 0));
		}
	}

}
