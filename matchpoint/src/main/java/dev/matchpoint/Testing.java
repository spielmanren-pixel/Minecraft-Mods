package dev.matchpoint;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What the owner has to try things out: any map, any corner of the lobby, bots that do what they're told, and what the game is busy with. */
final class Testing {
	private final Game game;
	private boolean ways, numbers;
	/** Whether this is only to try things out, and whether the owner said so. Without that it ends with the next normal game. */
	private boolean trying, said;
	private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
	/** What comes as soon as the lobby is there, and until when anyone still waits for it. */
	private Runnable then;
	private int until;
	private Phase was = Phase.IDLE;
	/** Everything there is, one thing after the other. */
	final Walkthrough walk;

	Testing(Game game) {
		this.game = game;
		walk = new Walkthrough(game);
	}

	boolean ways() {
		return ways;
	}

	/** Nothing counts for any stats, records or leaderboards while this is on. */
	boolean on() {
		return trying || walk.on() || ways || game.bots.still || game.bots.all != null;
	}

	/** Friends in the lobby still get what they're due while the owner tries things out. */
	boolean tries(ServerPlayer p) {
		return on() && game.mayControl(p);
	}

	/** They start a game to play it. */
	void plays() {
		if (!said && !walk.on()) trying = false;
	}

	boolean numbers() {
		return numbers;
	}

	private ServerPlayer owner() {
		return game.server.getPlayerList().getPlayers().stream().filter(game::mayControl).findFirst().orElse(null);
	}

	// In the lobby

	void go(ServerPlayer p, String spot) {
		Lobby lobby = game.lobby;
		if (spot.startsWith("dock")) {
			put(p, Lane.FROM - 1, 0, Lane.valueOf(spot.substring(4)).z, 1, 0);
			return;
		}
		if (spot.startsWith("home")) {
			// In front of the door.
			int[] at = LobbyMap.HOMES[spot.charAt(4) - '0'];
			int out = at[2] == 0 ? 1 : -1;
			put(p, at[0], 0, at[1] + out * 2, 0, -out);
			return;
		}
		switch (spot) {
			case "tree" -> lobby.climb.start(p);
			case "sky" -> lobby.high.start(p);
			case "treenext" -> (lobby.high.has(p.getUUID()) ? lobby.high : lobby.climb).skip(p);
			case "ring" -> put(p, LobbyMap.RING_X, -LobbyMap.DOWN, LobbyMap.RING_Z, 1, 0);
			case "dropper" -> {
				lobby.stop(p);
				lobby.dropper.back(p);
			}
			default -> put(p, LobbyMap.PITCH_X - 4, 0, LobbyMap.PITCH_Z, 1, 0);
		}
	}

	/** At a spot on the island, looking this way. */
	private void put(ServerPlayer p, double x, double y, double z, int dx, int dz) {
		Vec3 at = game.lobby.at(x, y, z);
		game.lobby.stop(p);
		game.lobby.put(p, at, at.add(dx, 0, dz));
	}

	/** Runs this in the lobby, which opens first when there is none. Gives back what's in the way, or null. */
	private String there(ServerPlayer owner, Runnable what) {
		if (game.phase() == Phase.LOBBY && game.lobby != null && game.lobby.middle != null) {
			what.run();
			return null;
		}
		if (game.phase() == Phase.IDLE) {
			String problem = game.toggleLobby(owner);
			if (problem != null && !problem.startsWith("The lobby is opening")) return problem;
		} else if (game.phase() != Phase.BUILDING || game.lobby == null) return "Not during a game";
		then = what;
		until = game.server.getTickCount() + 1200;
		return null;
	}

	// What the buttons do

	/** Gives back what happened, or null when there's nothing to say about it. */
	String act(ServerPlayer owner, String what, String text) {
		UUID id = owner.getUUID();
		if (!List.of("testing", "numbers", "walkoff").contains(what)) trying = true;
		switch (what) {
			case "testing" -> {
				boolean off = on();
				if (off) {
					off();
					game.bots.sort(game.phase().running() ? game.settings : game.menus.startSettings());
				} else trying = said = true;
			}
			case "visit" -> {
				return there(owner, () -> with(id, p -> say(p, game.lobby.visit.go(p, text))));
			}
			case "spot" -> {
				return Spot.all().stream().noneMatch(s -> s.key().equals(text)) ? null : there(owner, () -> with(id, p -> go(p, text)));
			}
			case "walk" -> {
				return walk.start(owner, text);
			}
			case "walkon" -> {
				return walk.next(owner);
			}
			case "walkoff" -> walk.stop();
			case "still" -> game.bots.still = !game.bots.still;
			case "skill" -> {
				game.bots.all = java.util.Arrays.stream(Settings.BotSkill.values()).filter(s -> s.name().equals(text)).findFirst().orElse(null);
				game.bots.sort(game.phase().running() ? game.settings : game.menus.startSettings());
			}
			case "ways" -> ways = !ways;
			case "numbers" -> numbers = !numbers;
			case "winnow" -> {
				Contestant c = game.contestants.get(id);
				if (game.phase() != Phase.FIGHT || c == null || !c.in()) return "You're not in a round";
				game.finish(Optional.of(Game.side(c)));
			}
			case "coins", "hurry", "beds" -> {
				if (game.phase() != Phase.FIGHT || !(game.play instanceof BedWars bed)) return "Only in Bed Wars";
				Contestant c = game.contestants.get(id);
				if (what.equals("coins")) {
					for (BedWars.Coin coin : BedWars.Coin.values()) Game.hand(owner, new ItemStack(coin.item(), 64));
				} else if (what.equals("hurry")) bed.hurry();
				else bed.breakBeds(c == null ? -1 : c.team);
			}
			default -> {
			}
		}
		return null;
	}

	private void with(UUID id, Consumer<ServerPlayer> what) {
		ServerPlayer p = game.server.getPlayerList().getPlayer(id);
		if (p != null) what.accept(p);
	}

	private static void say(ServerPlayer p, String problem) {
		if (problem != null) Mark.tell(p, Component.literal(problem).withStyle(net.minecraft.ChatFormatting.YELLOW));
	}

	/** Everything the way it is without this. */
	void off() {
		ways = numbers = trying = said = game.bots.still = false;
		game.bots.all = null;
		then = null;
		walk.stop();
		bar.removeAllPlayers();
	}

	void tick() {
		int now = game.server.getTickCount();
		walk.tick();
		// Nobody wonders in the next game why the bots do nothing.
		if (game.phase() != was && (was = game.phase()) == Phase.IDLE) {
			game.bots.still = false;
			game.bots.all = null;
			if (!said) trying = false;
		}
		if (then != null) {
			if (game.phase() == Phase.LOBBY && game.lobby != null && game.lobby.middle != null) {
				Runnable go = then;
				then = null;
				go.run();
			} else if (now > until) then = null;
		}
		if (!ways && !numbers) {
			if (!bar.getPlayers().isEmpty()) bar.removeAllPlayers();
			return;
		}
		ServerPlayer owner = owner();
		if (owner == null) return;
		if (!numbers) bar.removeAllPlayers();
		else if (now % 10 == 0) {
			if (!bar.getPlayers().contains(owner)) {
				bar.removeAllPlayers();
				bar.addPlayer(owner);
			}
			int things = 0;
			for (Entity e : owner.level().getAllEntities()) things++;
			double ms = game.server.getAverageTickTimeNanos() / 1e6;
			Runtime run = Runtime.getRuntime();
			bar.setName(Component.literal(String.format(java.util.Locale.ROOT, "Tick %.1f ms   Bots %.1f ms   Entities %d   Memory %.1f GB", ms, game.bots.took(), things, (run.totalMemory() - run.freeMemory()) / 1e9)));
			bar.setProgress((float) Math.clamp(ms / 50, 0, 1));
			bar.setColor(ms > 50 ? BossEvent.BossBarColor.RED : ms > 25 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
		}
		if (ways && now % 5 == 0) for (Brain b : game.bots.all()) {
			if (b.me == null || b.me.level() != owner.level() || b.me.distanceTo(owner) > 64) continue;
			Vec3 from = b.me.position();
			for (Vec3 to : b.ahead(24)) {
				int parts = (int) Math.clamp(from.distanceTo(to) * 2, 1, 12);
				for (int i = 1; i <= parts; i++) {
					Vec3 at = from.lerp(to, (double) i / parts);
					owner.level().sendParticles(owner, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, true, false, at.x, at.y + 0.2, at.z, 1, 0, 0, 0, 0);
				}
				from = to;
			}
		}
	}
}
