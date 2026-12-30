package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A whole evening of games in a row. Everyone meets on an island in the sky, runs to the game they want, plays it, and
 * comes back with stars. After the last one, whoever has the most is crowned.
 */
final class Night {
	/** How long there is to choose, how long a result stays on screen, and how long the ceremony takes. */
	private static final int CHOOSING = 600, AFTER = 140, CEREMONY = 500;
	/** The size of the island, how far the fair around it reaches, and how far it is from where the games are built. */
	static final int RADIUS = 17, AROUND = 22, AWAY = 144;
	/** Where the three games are, seen from the middle, and the podium's three steps. */
	private static final int[][] PADS = {{-9, 5}, {0, 11}, {9, 5}};
	static int[] pads(int i) {
		return PADS[i];
	}

	static final int[][] STEPS = {{0, -10, 3}, {-3, -10, 2}, {3, -10, 1}};
	static final int[] BELL = {0, 11, 0};
	private static final List<ChatFormatting> COLORS = List.of(ChatFormatting.RED, ChatFormatting.GREEN, ChatFormatting.AQUA);

	/** A game that can come up: what it's called, how many it takes, and what's different about it. */
	record Idea(String name, String about, int players, Consumer<Settings> how) {
	}

	private static Idea idea(String name, String about, int players, Settings.Goal goal, Consumer<Settings> how) {
		return new Idea(name, about, players, s -> {
			s.goal = goal;
			how.accept(s);
		});
	}

	static final List<Idea> IDEAS = List.of(
		idea("Knock-off", "Every hit throws you further.", 2, Settings.Goal.SMASH, s -> s.lives = 3),
		idea("Sumo", "Push everyone off a shrinking ring.", 2, Settings.Goal.SUMO, s -> s.lives = 2),
		idea("Spleef", "Dig away the floor under the others.", 2, Settings.Goal.SPLEEF, s -> {
		}),
		idea("Crumbling floor", "The floor falls away. Keep running!", 1, Settings.Goal.CRUMBLE, s -> {
		}),
		idea("Color call", "Get to the right color in time.", 1, Settings.Goal.COLORS, s -> {
		}),
		idea("Paint war", "Paint the most floor to win.", 2, Settings.Goal.PAINT, s -> s.fightMinutes = 2),
		idea("Slime soccer", "First to 3 goals.", 2, Settings.Goal.SOCCER, s -> s.fightMinutes = 4),
		idea("Dodgeball", "One hit and you're out.", 2, Settings.Goal.DODGEBALL, s -> {
		}),
		idea("Boat race", "2 laps on ice, with nasty surprises.", 1, Settings.Goal.BOATS, s -> s.raceLaps = 2),
		idea("Laser tag", "Lasers bounce off mirrors.", 2, Settings.Goal.LASER, s -> {
			s.laserTarget = 10;
			s.fightMinutes = 3;
		}),
		idea("Anvil rain", "Stay off the red.", 1, Settings.Goal.ANVILS, s -> {
		}),
		idea("Simon says", "Only do it when Simon says it.", 2, Settings.Goal.SIMON, s -> {
		}),
		idea("Glass bridge", "One pane in each row breaks.", 1, Settings.Goal.GLASS, s -> s.fightMinutes = 3),
		idea("Bridge battle", "Jump into their hole. First to 3.", 2, Settings.Goal.BRIDGE, s -> {
			s.bridgeTarget = 3;
			s.fightMinutes = 5;
		}),
		idea("Sky wars", "Loot your island, then everyone else.", 2, Settings.Goal.SKYWARS, s -> {
		}),
		idea("Rising lava", "Climb faster than the lava.", 1, Settings.Goal.RISING, s -> {
		}),
		idea("One in the chamber", "One arrow, one kill.", 2, Settings.Goal.ONE_SHOT, s -> s.shotTarget = 8),
		idea("Prop hunt", "Hide as a block, or find the hiders.", 3, Settings.Goal.DISGUISE, s -> s.fightMinutes = 4),
		idea("Murder mystery", "Find out who the murderer is.", 4, Settings.Goal.MYSTERY, s -> s.fightMinutes = 4),
		idea("Freeze tag", "Get tagged and you freeze. Friends can free you.", 3, Settings.Goal.FREEZE, s -> s.fightMinutes = 3),
		idea("Infection", "If they catch you, you join them.", 4, Settings.Goal.INFECTION, s -> s.fightMinutes = 4),
		idea("Hot potato", "Pass it on before it explodes.", 3, Settings.Goal.HOT_POTATO, s -> {
		}),
		idea("Build battle", "3 minutes to build, then you vote.", 2, Settings.Goal.BUILD, s -> s.fightMinutes = 3),
		idea("Hero brawl", "Random heroes. Most kills wins.", 2, Settings.Goal.MOST_KILLS, s -> {
			s.heroes = Settings.Heroes.RANDOM;
			s.starterGear = Settings.StarterGear.IRON;
			s.killTarget = 8;
		}),
		idea("Hero showdown", "Pick a hero. 2 lives each.", 2, Settings.Goal.LAST_STANDING, s -> {
			s.heroes = Settings.Heroes.CHOOSE;
			s.starterGear = Settings.StarterGear.IRON;
			s.lives = 2;
		}),
		idea("Moon snipers", "Low gravity and endless arrows.", 2, Settings.Goal.MOST_KILLS, s -> {
			s.twists.add(Twist.MOON);
			s.twists.add(Twist.ENDLESS_ARROWS);
			s.killTarget = 8;
		}),
		idea("Tiny chaos", "Everyone's tiny, with a surprise every 20 seconds.", 2, Settings.Goal.LAST_STANDING, s -> {
			s.twists.add(Twist.TINY);
			s.starterGear = Settings.StarterGear.IRON;
			s.chaos = Settings.Chaos.RANDOM;
			s.chaosSeconds = 20;
			s.lives = 3;
		}),
		idea("Clash of giants", "Everyone is huge and hits hard.", 2, Settings.Goal.LAST_STANDING, s -> {
			s.twists.add(Twist.GIANT);
			s.twists.add(Twist.KNOCKBACK);
			s.starterGear = Settings.StarterGear.IRON;
			s.lives = 2;
		}),
		idea("Lucky brawl", "Open lucky blocks and use what's inside.", 2, Settings.Goal.MOST_KILLS, s -> {
			s.twists.add(Twist.BLOCKS);
			s.twistPower.put(Twist.BLOCKS, 10);
			s.starterGear = Settings.StarterGear.IRON;
			s.killTarget = 8;
		}),
		idea("Arms race", "Every kill gives you a worse weapon.", 2, Settings.Goal.ARMS_RACE, s -> s.weapons = 6),
		idea("Capture the flag", "Bring their flag to your base.", 4, Settings.Goal.FLAG, s -> {
			s.starterGear = Settings.StarterGear.IRON;
			s.flagTarget = 2;
		}),
		idea("Three zones", "Hold more zones than the other team.", 4, Settings.Goal.ZONES, s -> {
			s.teams = 2;
			s.starterGear = Settings.StarterGear.IRON;
			s.zoneTarget = 100;
			s.goalTarget = 3;
		}),
		idea("Boss battle", "All of you against one giant boss.", 1, Settings.Goal.BOSS, s -> {
			s.starterGear = Settings.StarterGear.DIAMOND;
			s.lives = 3;
		}),
		idea("Juggernaut", "Kill the giant to become the giant.", 3, Settings.Goal.JUGGERNAUT, s -> s.starterGear = Settings.StarterGear.IRON));

	private final Game game;
	final UUID host;
	private final Settings chosen;
	private final int games;
	/** Where the owner stood when it began. The games are built above it, the island next to that. */
	final BlockPos anchor;
	/** The middle of the island, once it's there. */
	BlockPos island;
	private List<Vec3> spots = List.of();

	private int number;
	private final Map<UUID, Integer> stars = new HashMap<>();
	private final Map<UUID, Integer> wins = new HashMap<>();
	private final Map<UUID, String> names = new LinkedHashMap<>();
	private final Set<Idea> played = new HashSet<>();
	private List<Idea> offered = List.of();
	private int[] counts = {-1, -1, -1};
	private final List<Entity> labels = new ArrayList<>();
	private final List<Entity> shown = new ArrayList<>();
	private int closesAt;
	private boolean rang;
	/** Which circle keeps its game a secret, or -1. Whoever stands there anyway gets a star. */
	private int secret = -1;
	private Idea next;
	private int startsAt;
	/** Ticks since a game ended. */
	private int after;
	boolean finale;

	Night(Game game, UUID host, BlockPos anchor, Settings chosen, int games) {
		this.game = game;
		this.host = host;
		this.anchor = anchor;
		this.chosen = chosen;
		this.games = games;
	}

	/** Peace on the island. */
	static Settings quiet() {
		Settings s = new Settings();
		s.map = ArenaMap.LOBBY;
		s.showWatchers = false;
		s.mapSize = Settings.MapSize.CUSTOM;
		s.mapRadius = RADIUS;
		s.hunger = false;
		s.fallDamage = false;
		s.hostileMobs = false;
		s.passiveMobs = false;
		s.time = Settings.Time.DAY;
		s.weather = Settings.Weather.CLEAR;
		s.chaos = Settings.Chaos.OFF;
		s.autoReset = true;
		s.lives = 1;
		return s;
	}

	BlockPos beside() {
		return anchor.offset(AWAY, 0, 0);
	}

	boolean isIsland(BlockPos pos) {
		return Math.abs(pos.getX() - beside().getX()) <= RADIUS + AROUND && Math.abs(pos.getZ() - beside().getZ()) <= RADIUS + AROUND;
	}

	void built(BlockPos middle, List<Vec3> spots) {
		island = middle;
		this.spots = spots;
	}

	Vec3 spot(int i) {
		return spots.get(i % spots.size());
	}

	private Vec3 at(int[] from, double up) {
		return Vec3.atBottomCenterOf(island).add(from[0], up, from[1]);
	}

	// On the island

	/** Everyone just arrived. */
	void open() {
		clean();
		next = null;
		rang = false;
		after = 0;
		finale = finale || number >= games;
		for (ServerPlayer p : all()) names.put(p.getUUID(), p.getPlainTextName());
		counts = new int[] {-1, -1, -1};
		ServerLevel level = game.arenaLevel();
		if (finale) {
			crown(level);
			return;
		}
		podium(level);
		shown.add(Displays.text(level, Vec3.atBottomCenterOf(island).add(0, 6.5, 0), Component.literal("Game Night").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal("\nGame " + (number + 1) + " of " + games).withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false))), 2));
		int here = (int) all().stream().filter(game::plays).count();
		List<Idea> choices = new ArrayList<>(IDEAS.stream().filter(i -> i.players <= Math.max(1, here) && !played.contains(i)).toList());
		if (choices.size() < 3) choices = new ArrayList<>(IDEAS.stream().filter(i -> i.players <= Math.max(1, here)).toList());
		Collections.shuffle(choices);
		offered = List.copyOf(choices.subList(0, Math.min(3, choices.size())));
		secret = offered.size() == 3 && number > 0 && game.random().nextInt(3) == 0 ? game.random().nextInt(3) : -1;
		closesAt = CHOOSING;
		game.title(Component.literal(number == 0 ? "Game Night" : "Game " + (number + 1) + " of " + games).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), last() ? Component.literal("The last one counts double!").withStyle(ChatFormatting.YELLOW) : Component.literal("Stand on the game you want to play").withStyle(ChatFormatting.GRAY), 60);
		MutableComponent line = Component.literal("Pick the next game: ").withStyle(ChatFormatting.GOLD);
		for (int i = 0; i < offered.size(); i++) line.append(Component.literal(i > 0 ? "  or  " : "").withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal(name(i)).withStyle(COLORS.get(i)));
		game.broadcast(line);
		game.broadcast(Component.literal("Stand on its circle. The first to ring the bell up the stairs gets a star.").withStyle(ChatFormatting.GRAY));
		game.nightButtons();
	}

	/** The last game counts double, so nobody's out of it until the end. */
	private boolean last() {
		return games > 1 && number >= games - 1;
	}

	private String name(int i) {
		return i == secret ? "???" : offered.get(i).name;
	}

	private List<ServerPlayer> all() {
		return game.server.getPlayerList().getPlayers();
	}

	/** The best three as statues, with their stars. */
	private void podium(ServerLevel level) {
		List<UUID> best = best();
		for (int i = 0; i < Math.min(3, best.size()); i++) {
			Vec3 top = at(new int[] {STEPS[i][0], STEPS[i][1]}, STEPS[i][2]);
			ServerPlayer p = game.server.getPlayerList().getPlayer(best.get(i));
			if (p != null) shown.add(Displays.statue(level, top, 0, p, 1));
			shown.add(Displays.text(level, top.add(0, 2.5, 0), starred(best.get(i)), 1));
		}
	}

	private Component starred(UUID id) {
		return Component.literal(names.getOrDefault(id, "?")).withStyle(ChatFormatting.WHITE).append(Component.literal("\n" + stars.getOrDefault(id, 0) + " \u2605").withStyle(ChatFormatting.GOLD));
	}

	/** Whoever has stars, most first. The one who won more games is ahead when it's a tie. */
	List<UUID> best() {
		return stars.entrySet().stream().filter(e -> e.getValue() > 0).sorted(Comparator.comparingInt((Map.Entry<UUID, Integer> e) -> -e.getValue()).thenComparingInt(e -> -wins.getOrDefault(e.getKey(), 0))).map(Map.Entry::getKey).toList();
	}

	/** Nobody has to climb back up. */
	void catchFallers() {
		for (int i = 0; i < all().size(); i++) {
			ServerPlayer p = all().get(i);
			if (p.isSpectator() || p.getY() > island.getY() - 7 || p.getY() < island.getY() - 60 && !isIsland(p.blockPosition())) continue;
			game.moveTo(p, spot(i), Game.yawTowards(spot(i), Vec3.atBottomCenterOf(island)));
			p.resetFallDistance();
			Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.2f);
		}
	}

	void tick() {
		int now = game.clock;
		for (int i = 0; i < all().size(); i++) {
			ServerPlayer p = all().get(i);
			if (p.isDeadOrDying() || p.isSpectator() && (game.owner().watched() == null || !game.mayControl(p))) game.enterIsland(p, i);
		}
		catchFallers();
		if (finale) {
			tickCeremony(now);
			return;
		}
		if (next != null) {
			tickNext(now);
			return;
		}
		if (now % 4 == 0) tickPads();
		if (!rang) for (ServerPlayer p : game.bots.people()) if (p.blockPosition().equals(island.offset(BELL[0], BELL[1], BELL[2])) || p.position().distanceTo(Vec3.atBottomCenterOf(island).add(BELL[0], BELL[1], BELL[2])) < 1.1) {
			rang = true;
			give(p.getUUID(), 1);
			game.broadcast(Component.literal(p.getPlainTextName() + " rang the bell first and gets a star!").withStyle(ChatFormatting.YELLOW));
			game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1);
			Flair.burst(p.level(), p.position().add(0, 1, 0), "Confetti", 40);
			break;
		}
		long voters = game.bots.people().stream().filter(game::plays).count(), standing = java.util.Arrays.stream(counts).filter(c -> c > 0).sum();
		if (voters > 0 && standing >= voters && closesAt - now > 60) closesAt = now + 60;
		int left = closesAt - now;
		if (now % 10 == 0) {
			game.bar.setVisible(true);
			game.bar.setColor(BossEvent.BossBarColor.PURPLE);
			game.bar.setName(Component.literal("Stand on the game you want  -  " + Math.max(0, left + 19) / 20 + "s"));
			game.bar.setProgress(Math.clamp((float) left / CHOOSING, 0f, 1f));
		}
		if (left > 0 && left <= 60 && left % 20 == 0) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.3f);
		if (left <= 0) choose();
	}

	/** Who stands where, and the signs above the circles. */
	private void tickPads() {
		int[] seen = new int[3];
		for (ServerPlayer p : all()) {
			if (!game.plays(p) || Bots.is(p)) continue;
			int pad = padOf(p);
			if (pad >= 0) seen[pad]++;
		}
		ServerLevel level = game.arenaLevel();
		if (!java.util.Arrays.equals(seen, counts)) {
			boolean there = labels.size() == offered.size() && labels.stream().allMatch(e -> e != null && !e.isRemoved());
			if (!there) {
				for (Entity e : labels) Displays.remove(e);
				labels.clear();
			}
			for (int i = 0; i < offered.size(); i++) {
				Idea idea = offered.get(i);
				int on = seen[i];
				Component words = Component.literal(name(i)).withStyle(COLORS.get(i), ChatFormatting.BOLD)
					.append(Component.literal("\n" + (i == secret ? "A secret. Brave it for a star." : idea.about)).withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false)))
					.append(Component.literal("\n" + (on == 0 ? "Nobody yet" : on == 1 ? "1 player" : on + " players")).withStyle(s -> s.withColor(on == 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.GOLD).withBold(false)));
				if (there) Displays.say(labels.get(i), words);
				else labels.add(Displays.text(level, at(PADS[i], 3), words, 1));
			}
			if (counts[0] >= 0 && java.util.Arrays.stream(seen).sum() > java.util.Arrays.stream(counts).sum()) game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
			counts = seen;
		}
		if (game.clock % 12 == 0) for (int i = 0; i < offered.size(); i++) if (counts[i] > 0) Flair.ring(level, ParticleTypes.HAPPY_VILLAGER, at(PADS[i], 0.2), 2.6, 12);
	}

	private int padOf(ServerPlayer p) {
		for (int i = 0; i < offered.size(); i++) {
			Vec3 pad = at(PADS[i], 0);
			if (Math.hypot(p.getX() - pad.x, p.getZ() - pad.z) < 2.9 && Math.abs(p.getY() - pad.y) < 3) return i;
		}
		return -1;
	}

	private void choose() {
		tickPads();
		int most = java.util.Arrays.stream(counts).max().orElse(0);
		List<Idea> tied = new ArrayList<>();
		for (int i = 0; i < offered.size(); i++) if (counts[i] == most) tied.add(offered.get(i));
		Idea picked = tied.get(game.random().nextInt(tied.size()));
		if (secret >= 0 && picked == offered.get(secret)) for (ServerPlayer p : all()) if (game.plays(p) && padOf(p) == secret) {
			give(p.getUUID(), 1);
			p.sendSystemMessage(Component.literal("+1 \u2605").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal("  For being brave").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		}
		play(picked);
	}

	/** This is the next one. It starts as soon as the last one is cleaned up. */
	void play(Idea idea) {
		next = idea;
		startsAt = game.clock + 50;
		game.title(Component.literal(idea.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(idea.about).withStyle(ChatFormatting.WHITE), 60);
		game.broadcast(Component.literal("Game " + (number + 1) + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(idea.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
		game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1.2f);
	}

	private void tickNext(int now) {
		if (now < startsAt) return;
		if (game.journal().tidying()) {
			if (now % 10 == 0) game.bar.setName(Component.literal("Getting the island ready..."));
			return;
		}
		Idea idea = next;
		next = null;
		number++;
		played.add(idea);
		clean();
		game.playNight(settings(idea));
	}

	/** What a game is played with. Nobody has to gather anything, and nothing takes too long. */
	Settings settings(Idea idea) {
		Settings s = new Settings();
		s.map = ArenaMap.RANDOM;
		s.gatherMode = Settings.GatherMode.RANDOM;
		s.randomItems = 5;
		s.starterGear = Settings.StarterGear.NONE;
		s.fightMinutes = 4;
		s.countdown = 4;
		s.graceSeconds = 3;
		s.matchMode = Settings.MatchMode.SINGLE;
		s.rematch = false;
		s.respawnSeconds = 2;
		// What the owner set for people stays: who only watches, and who gets a head start.
		s.spectators.addAll(chosen.spectators);
		s.useHandicaps = chosen.useHandicaps;
		s.handicaps.putAll(chosen.handicaps);
		s.useDamageHandicaps = chosen.useDamageHandicaps;
		s.damageHandicaps.putAll(chosen.damageHandicaps);
		// So does how fights feel, and what's on everyone's screen.
		s.tasteFrom(chosen);
		idea.how.accept(s);
		s.teams = s.teamCount();
		return s;
	}

	private void clean() {
		for (Entity e : labels) Displays.remove(e);
		for (Entity e : shown) Displays.remove(e);
		labels.clear();
		shown.clear();
	}

	// Stars

	private void give(UUID id, int more) {
		stars.merge(id, more, Integer::sum);
	}

	/** A game is over: three stars for winning, two and one for whoever came closest. Twice that in the last one. */
	void finished(Map<UUID, Integer> places, boolean together, boolean sides) {
		List<String> lines = new ArrayList<>();
		int worth = games > 1 && number >= games ? 2 : 1;
		places.forEach((id, place) -> {
			int got = worth * (together ? place == 0 ? 2 : 0 : sides ? place == 0 ? 3 : place == 1 ? 1 : 0 : Math.max(0, 3 - place));
			Contestant c = game.contestants.get(id);
			if (c != null) names.put(id, c.name);
			if (got == 0) return;
			give(id, got);
			if (place == 0) wins.merge(id, 1, Integer::sum);
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null) p.sendSystemMessage(Component.literal("+" + got + " \u2605").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal("  You have " + stars.get(id) + " now").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		});
		for (UUID id : best()) lines.add(names.getOrDefault(id, "?") + " " + stars.get(id));
		if (!lines.isEmpty()) game.broadcast(Component.literal("Stars: ").withStyle(ChatFormatting.GOLD).append(Component.literal(String.join(",  ", lines)).withStyle(ChatFormatting.WHITE)));
	}

	/** The result is on screen. After a moment, everyone goes back to the island. */
	void tickAfter() {
		after++;
		if (after % 20 == 0) {
			game.bar.setVisible(true);
			game.bar.setColor(BossEvent.BossBarColor.PURPLE);
			game.bar.setName(Component.literal(number >= games ? "And the winner is..." : "Back to the island in " + Math.max(0, AFTER - after) / 20 + "s"));
			game.bar.setProgress(Math.clamp(1 - (float) after / AFTER, 0f, 1f));
		}
		if (after >= AFTER) game.enterLobby();
	}

	// The end

	private void crown(ServerLevel level) {
		List<UUID> best = best();
		String champion = best.isEmpty() ? null : names.getOrDefault(best.getFirst(), "?");
		game.recaps.night(champion);
		shown.add(Displays.text(level, Vec3.atBottomCenterOf(island).add(0, 6.5, 0), Component.literal(champion == null ? "Good night!" : champion).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal(champion == null ? "" : "\nwins the night").withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false))), 2.4f));
		for (int i = 0; i < Math.min(3, best.size()); i++) {
			Vec3 top = at(new int[] {STEPS[i][0], STEPS[i][1]}, STEPS[i][2]);
			shown.add(Displays.text(level, top.add(0, 2.9, 0), starred(best.get(i)), 1.2f));
			ServerPlayer p = game.server.getPlayerList().getPlayer(best.get(i));
			if (p == null) continue;
			game.moveTo(p, top, 0);
			p.setItemSlot(EquipmentSlot.HEAD, Play.tool(List.of(Items.GOLDEN_HELMET, Items.IRON_HELMET, Items.LEATHER_HELMET).get(i), i == 0 ? "The crown" : i == 1 ? "Second place" : "Third place", ChatFormatting.GOLD));
		}
		if (champion == null) {
			game.title(Component.literal("Good night!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty(), 80);
			return;
		}
		game.title(Component.literal(champion).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("wins the night with " + stars.get(best.getFirst()) + " stars!").withStyle(ChatFormatting.YELLOW), 100);
		game.broadcast(Component.empty());
		game.broadcast(Component.literal(champion + " wins the night!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		for (int i = 0; i < best.size(); i++) game.broadcast(Component.literal(" " + (i + 1) + ".  ").withStyle(ChatFormatting.GRAY).append(Component.literal(names.getOrDefault(best.get(i), "?")).withStyle(ChatFormatting.WHITE))
			.append(Component.literal("  " + stars.get(best.get(i)) + " \u2605").withStyle(ChatFormatting.GOLD)).append(Component.literal(wins.containsKey(best.get(i)) ? "  " + wins.get(best.get(i)) + (wins.get(best.get(i)) == 1 ? " game won" : " games won") : "").withStyle(ChatFormatting.DARK_GRAY)));
		game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
		game.tunes.playAll(Tunes.Tune.CROWN);
		game.records.wonNight(best.getFirst().toString(), champion);
		game.stats.night(game, best.getFirst().toString(), champion);
		game.wardrobe.crowned(best.getFirst());
	}

	private void tickCeremony(int now) {
		List<UUID> best = best();
		if (now % 25 == 10 && now < CEREMONY - 60) for (int i = 0; i < Math.min(3, Math.max(1, best.size())); i++) game.fireworks(game.arenaLevel(), at(new int[] {STEPS[i][0], STEPS[i][1]}, STEPS[i][2] + 3), 1);
		ServerPlayer champion = best.isEmpty() ? null : game.server.getPlayerList().getPlayer(best.getFirst());
		if (champion != null && now % 8 == 0) Flair.burst(champion.level(), champion.position().add(0, 1.5, 0), "Confetti", 8);
		if (now % 20 == 0) {
			game.bar.setVisible(true);
			game.bar.setColor(BossEvent.BossBarColor.YELLOW);
			game.bar.setName(Component.literal(best.isEmpty() ? "Good night!" : names.getOrDefault(best.getFirst(), "?") + " wins the night!"));
			game.bar.setProgress(Math.clamp(1 - (float) now / CEREMONY, 0f, 1f));
		}
		if (now >= CEREMONY) game.endNight();
	}

	// For the owner

	/** No more waiting: whatever has the most people on it starts now. */
	void skip() {
		if (!finale && next == null) closesAt = game.clock;
	}

	void more() {
		if (!finale && next == null) closesAt += 600;
	}

	boolean choosing() {
		return !finale && next == null;
	}

	/** Such as "Game 2 of 5, Alex leads with 5 stars". */
	String line() {
		List<UUID> best = best();
		return "Game Night, " + (finale ? "the end" : "game " + Math.min(games, Math.max(1, game.phase() == Phase.LOBBY ? number + 1 : number)) + " of " + games) + (best.isEmpty() ? "" : ", " + names.getOrDefault(best.getFirst(), "?") + " leads with " + stars.get(best.getFirst()) + (stars.get(best.getFirst()) == 1 ? " star" : " stars"));
	}

	/** What the owner had set before the night began. */
	Settings chosen() {
		return chosen;
	}

	/** Such as "Game 2 of 5". */
	String label() {
		return "Game " + Math.max(1, number) + " of " + games;
	}

	int stars(UUID id) {
		return stars.getOrDefault(id, 0);
	}

	/** For the tests. */
	List<Idea> offered() {
		return offered;
	}

	BlockPos pad(int i) {
		return BlockPos.containing(at(PADS[i], 0));
	}
}
