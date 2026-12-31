package dev.matchpoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Everyone builds the same thing. Then you visit every plot together and give it stars. */
final class Build extends Play {
	/** Blocks from the middle of a plot to its edge, and from one plot to the next. */
	static final int HALF = 8, SPACING = 26;
	/** How long everyone looks at one plot, and at how it did. */
	private static final int LOOK = 240, SHOW = 60;
	/** How long an idea can be, and how long everyone has to vote on them. */
	private static final int LONGEST = 40, VOTE = 300;
	private static final Item[] STARS = {item("red_dye"), item("orange_dye"), item("yellow_dye"), item("lime_dye"), Items.NETHER_STAR};
	private static final String[] WORDS = {"Bad", "Okay", "Good", "Great", "Amazing"};

	private final List<Object> sides = new ArrayList<>();
	private final Map<Object, Map<UUID, Integer>> stars = new LinkedHashMap<>();
	/** What everyone is holding up for the plot they're looking at. */
	private final Map<UUID, Integer> choosing = new HashMap<>();
	/** What everyone suggested, and what they vote on. Nobody hears whose idea it was. */
	private final Map<UUID, String> ideas = new LinkedHashMap<>();
	private List<String> ballot = List.of();
	private final Map<UUID, Integer> votes = new HashMap<>();
	private enum Step {IDEAS, VOTE, BUILD}
	private Step step = Step.IDEAS;
	/** When the time for ideas or for the vote is over. */
	private int until;
	/** What everyone builds, or nothing when everyone builds what they like. */
	private String theme = "";
	/** How long they have to build, and when that's over. */
	private int length, ends;
	/** The plot everyone is looking at, or -1 while they build. */
	private int visiting = -1;
	private boolean shown;
	private int next;
	private Object best;

	Build(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		// The time limit is the time to build. After that it takes as long as there are plots.
		length = Math.max(1, s.fightMinutes) * 1200;
		s.fightMinutes = 0;
		s.pvp = false;
		s.hunger = false;
		s.fallDamage = false;
		s.fireSpread = false;
		s.tntExplodes = false;
		s.hostileMobs = false;
		s.passiveMobs = false;
		s.mobGriefing = false;
		s.borderMinutes = 0;
		s.supplyMinutes = 0;
		s.graceSeconds = 0;
		s.twistMinutes = 0;
		s.randomTwists = 0;
		s.twists.clear();
		s.pointTheWay = false;
		s.time = Settings.Time.DAY;
		s.weather = Settings.Weather.CLEAR;
	}

	/** Columns of plots, so they make a square. */
	static int columns(int players) {
		return (int) Math.ceil(Math.sqrt(Math.max(1, players)));
	}

	/** The middle of a plot, on top of its floor. */
	static BlockPos plot(BlockPos center, int i, int players) {
		int columns = columns(players), rows = (players + columns - 1) / columns;
		return center.offset((int) Math.round((i % columns - (columns - 1) / 2.0) * SPACING), 0, (int) Math.round((i / columns - (rows - 1) / 2.0) * SPACING));
	}

	@Override
	int radius(int players) {
		return (int) Math.ceil(((columns(players) - 1) * SPACING / 2.0 + HALF + 2) * 1.42) + 2;
	}

	private BlockPos plot(int i) {
		return plot(game.center, i, game.starts == null ? sides.size() : game.starts.size());
	}

	@Override
	GameType mode() {
		return visiting < 0 ? GameType.CREATIVE : GameType.ADVENTURE;
	}

	@Override
	String subtitle() {
		return "Build!";
	}

	@Override
	void start() {
		for (Contestant c : game.contestants.values()) if (!sides.contains(c.side())) sides.add(c.side());
		game.eachFighter((c, p) -> {
			if (game.contestants.values().stream().filter(o -> o.side().equals(c.side())).count() > 1) game.moveTo(p, backAt(c), 0);
		});
		until = game.clock + settings().ideaSeconds * 20;
		if (people().isEmpty()) build("");
		else for (ServerPlayer p : people()) Menus.show(p, "What should everyone build?", List.of(), List.of(new Input("idea", new TextInput(Menus.WIDTH, Component.literal("Your idea"), true, "", LONGEST, Optional.empty()))),
			List.of(Menus.action("Suggest it", null, "idea:say")), Menus.action("No idea", null, "idea:skip"), false);
	}

	/** Everyone playing who can type. */
	private List<ServerPlayer> people() {
		List<ServerPlayer> all = new ArrayList<>();
		game.eachFighter((c, p) -> {
			if (!Bots.is(p)) all.add(p);
		});
		return all;
	}

	/** What someone typed or voted for. Gives back what's wrong with it, or null. */
	String heard(ServerPlayer p, String what, String text) {
		if (!game.contestants.containsKey(p.getUUID())) return "You aren't playing.";
		if (step == Step.BUILD) return "Everyone is building already.";
		if (what.equals("vote")) {
			int i = text.matches("[0-9]{1,3}") ? Integer.parseInt(text) : -1;
			if (step != Step.VOTE || i >= ballot.size()) return "That vote is over.";
			votes.put(p.getUUID(), i);
		} else if (step == Step.VOTE) return "Everyone is voting already.";
		else ideas.put(p.getUUID(), what.equals("skip") ? "" : clean(text));
		Menus.close(p);
		return null;
	}

	/** In one line, without colors, and with a capital letter like all the others. */
	private static String clean(String text) {
		String line = text.replaceAll("\\u00a7.", "").replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
		if (line.length() > LONGEST) line = line.substring(0, LONGEST).strip();
		return line.isEmpty() ? "" : line.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + line.substring(1);
	}

	private void choose() {
		List<ServerPlayer> people = people();
		boolean ideas = step == Step.IDEAS;
		long left = people.stream().filter(p -> !(ideas ? this.ideas : votes).containsKey(p.getUUID())).count();
		if (every(20)) for (ServerPlayer p : people) {
			boolean done = (ideas ? this.ideas : votes).containsKey(p.getUUID());
			game.steady(p, Component.literal(done ? "Waiting for " + left + " more" : ideas ? "Suggest something to build" : "Vote for what everyone builds").withStyle(done ? ChatFormatting.GRAY : ChatFormatting.YELLOW)
				.append(Component.literal(", " + Math.max(0, (until - game.clock) / 20) + "s").withStyle(ChatFormatting.GRAY)));
		}
		if (left > 0 && game.clock < until) return;
		for (ServerPlayer p : people) Menus.close(p);
		if (!ideas) {
			int[] count = new int[ballot.size()];
			votes.values().forEach(i -> count[i]++);
			int most = java.util.Arrays.stream(count).max().orElse(0);
			List<String> best = java.util.stream.IntStream.range(0, count.length).filter(i -> count[i] == most).mapToObj(ballot::get).toList();
			build(best.get(game.random().nextInt(best.size())));
			return;
		}
		Map<String, String> all = new LinkedHashMap<>();
		for (String idea : this.ideas.values()) if (!idea.isEmpty()) all.putIfAbsent(idea.toLowerCase(java.util.Locale.ROOT), idea);
		ballot = new ArrayList<>(all.values());
		Collections.shuffle(ballot);
		if (ballot.size() < 2) {
			build(ballot.isEmpty() ? "" : ballot.getFirst());
			return;
		}
		step = Step.VOTE;
		until = game.clock + VOTE;
		List<ActionButton> choices = new ArrayList<>();
		for (int i = 0; i < ballot.size(); i++) choices.add(Menus.action(ballot.get(i), null, "idea:vote:" + i));
		for (ServerPlayer p : people) Menus.show(p, "Vote for what everyone builds", List.of(), List.of(), choices, null, false, ballot.size() > 6 ? 2 : 1);
	}

	private void build(String theme) {
		this.theme = theme;
		step = Step.BUILD;
		ends = game.clock + length;
		game.note(Component.literal(theme.isEmpty() ? "Build whatever you like" : theme).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("You have " + Settings.duration(length / 20)).withStyle(ChatFormatting.GRAY));
		game.broadcast(theme.isEmpty() ? Component.literal("Build whatever you like.").withStyle(ChatFormatting.AQUA) : Component.literal("Build this: ").withStyle(ChatFormatting.AQUA).append(Component.literal(theme).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
		game.showBoard();
	}

	private String named() {
		return theme.isEmpty() ? "Build whatever you like" : theme;
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
	}

	@Override
	Vec3 backAt(Contestant c) {
		return Vec3.atBottomCenterOf(plot(Math.max(0, sides.indexOf(c.side()))));
	}

	@Override
	void joined(Contestant c, ServerPlayer p) {
		if (!sides.contains(c.side())) sides.add(c.side());
		if (visiting >= 0) look(p);
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return false;
	}

	/** Whether this is on, or right next to, someone's own plot. */
	private boolean own(Contestant c, BlockPos pos) {
		BlockPos middle = plot(sides.indexOf(c.side()));
		return Math.abs(pos.getX() - middle.getX()) <= HALF + 5 && Math.abs(pos.getZ() - middle.getZ()) <= HALF + 5 && pos.getY() >= middle.getY() - 1;
	}

	@Override
	boolean breaks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		return step == Step.BUILD && visiting < 0 && own(c, pos);
	}

	@Override
	boolean clicks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		return step != Step.BUILD || visiting >= 0 || !own(c, pos);
	}

	@Override
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		return step != Step.BUILD || visiting >= 0;
	}

	/** More time to build, or less. */
	@Override
	boolean addTime(int minutes) {
		if (step != Step.BUILD) {
			if (length + minutes * 1200 < 200) return false;
			length += minutes * 1200;
			return true;
		}
		if (visiting >= 0 || ends + minutes * 1200 - game.clock < 200) return false;
		ends += minutes * 1200;
		return true;
	}

	@Override
	void tick() {
		if (visiting >= 0) {
			tour();
			return;
		}
		if (every(5)) game.eachFighter((c, p) -> {
			BlockPos middle = plot(sides.indexOf(c.side()));
			double dx = p.getX() - middle.getX(), dz = p.getZ() - middle.getZ();
			if (Math.abs(dx) <= HALF + 7 && Math.abs(dz) <= HALF + 7 && p.getY() > middle.getY() - 5 && p.getY() < middle.getY() + 50) return;
			game.moveTo(p, Vec3.atBottomCenterOf(middle).add(0, 1, 0), p.getYRot());
			game.flash(p, Component.literal("Stay on your own plot. No peeking!").withStyle(ChatFormatting.YELLOW));
		});
		if (step != Step.BUILD) {
			choose();
			return;
		}
		int left = ends - game.clock;
		if (every(20)) game.eachFighter((c, p) -> game.steady(p, Component.literal(named()).withStyle(ChatFormatting.GOLD).append(Component.literal(", " + Game.clockText(left) + " left").withStyle(left <= 600 ? ChatFormatting.RED : ChatFormatting.GRAY))));
		if (left == 1200 || left == 600) game.headsUp(left == 1200 ? "1 minute left to build" : "30 seconds left to build");
		if (left > 0 && left <= 200 && left % 20 == 0) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f - left / 400f);
		if (left <= 0) finishBuilding();
	}

	private void finishBuilding() {
		visiting = 0;
		if (sides.size() < 2) {
			game.finish(sides.isEmpty() ? Optional.empty() : Optional.of(sides.getFirst()));
			return;
		}
		// In a random order, so nobody always goes first.
		Collections.shuffle(order = new ArrayList<>(java.util.stream.IntStream.range(0, sides.size()).boxed().toList()));
		game.broadcast(Component.literal("Time's up! Hold the stars you want to give each plot.").withStyle(ChatFormatting.AQUA));
		visit();
	}

	private List<Integer> order = new ArrayList<>();

	private void visit() {
		choosing.clear();
		shown = false;
		next = game.clock + LOOK;
		game.eachFighter((c, p) -> look(p));
		game.note(Component.literal("Plot " + (visiting + 1) + " of " + sides.size()).withStyle(ChatFormatting.AQUA), Component.literal("Hold the stars you want to give").withStyle(ChatFormatting.GRAY));
	}

	/** In front of the plot everyone is looking at, flying, with the stars in hand. */
	private void look(ServerPlayer p) {
		if (visiting >= order.size()) return;
		int i = order.get(visiting);
		double turn = Math.toRadians(20 * (Math.floorMod(p.getUUID().hashCode(), 9) - 4));
		Vec3 middle = Vec3.atBottomCenterOf(plot(i));
		Vec3 at = middle.add(Math.sin(turn) * (HALF + 4), 5, Math.cos(turn) * (HALF + 4));
		p.setGameMode(GameType.ADVENTURE);
		p.getAbilities().mayfly = true;
		p.getAbilities().flying = true;
		p.onUpdateAbilities();
		game.moveTo(p, at, Game.yawTowards(at, middle));
		empty(p);
		Contestant c = game.contestants.get(p.getUUID());
		if (c != null && c.side().equals(sides.get(i))) return;
		for (int s = 0; s < STARS.length; s++) put(p, s + 2, tool(STARS[s], "\u2605".repeat(s + 1) + "  " + WORDS[s], s < 1 ? ChatFormatting.RED : s < 3 ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
		p.getInventory().setSelectedSlot(0);
		p.connection.send(new ClientboundSetHeldSlotPacket(0));
	}

	private void tour() {
		Object builder = visiting < order.size() ? sides.get(order.get(visiting)) : null;
		int left = next - game.clock;
		if (builder == null) {
			if (left > 0) return;
			long top = sides.stream().mapToInt(s -> game.held.getOrDefault(s, 0)).max().orElse(0);
			List<Object> winners = sides.stream().filter(s -> game.held.getOrDefault(s, 0) == top).toList();
			game.finish(winners.size() == 1 ? Optional.of(winners.getFirst()) : Optional.empty());
			return;
		}
		Vec3 middle = Vec3.atBottomCenterOf(plot(order.get(visiting)));
		if (every(5)) game.eachFighter((c, p) -> {
			if (p.position().distanceTo(middle) > 30) look(p);
			if (shown) return;
			if (c.side().equals(builder)) {
				game.steady(p, Component.literal("This one is yours. The others are rating it").withStyle(ChatFormatting.GRAY));
				return;
			}
			int slot = p.getInventory().getSelectedSlot() - 1;
			if (slot >= 1 && slot <= 5) {
				Integer before = choosing.put(c.id, slot);
				if (before == null || before != slot) Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f + slot * 0.2f);
			}
			Integer mine = choosing.get(c.id);
			game.steady(p, mine == null ? Component.literal("Hold 1 to 5 stars").withStyle(ChatFormatting.YELLOW) : Component.literal("\u2605".repeat(mine) + "\u2606".repeat(5 - mine)).withStyle(ChatFormatting.GOLD).append(Component.literal("  " + WORDS[mine - 1]).withStyle(ChatFormatting.GRAY)));
		});
		// Once everyone has chosen there's no need to wait, but nobody is rushed either.
		long voters = game.fighters().stream().filter(c -> !c.side().equals(builder)).count();
		if (!shown && left > 80 && choosing.size() >= voters && voters > 0) next = game.clock + 80;
		if (left > 0) return;
		if (!shown) {
			shown = true;
			next = game.clock + SHOW;
			stars.put(builder, Map.copyOf(choosing));
			double average = choosing.values().stream().mapToInt(i -> i).average().orElse(0);
			game.held.put(builder, (int) Math.round(average * 10));
			if (best == null || game.held.get(builder) > game.held.getOrDefault(best, 0)) best = builder;
			game.note(Component.literal(game.sideName(builder)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(text(average) + " from " + choosing.size() + (choosing.size() == 1 ? " vote" : " votes")).withStyle(ChatFormatting.YELLOW));
			game.showBoard();
			return;
		}
		visiting++;
		if (visiting < order.size()) {
			visit();
			return;
		}
		// Back to the best one for the end.
		order.add(sides.indexOf(best));
		game.eachFighter((c, p) -> look(p));
		game.eachFighter((c, p) -> empty(p));
		order.removeLast();
		next = game.clock + 30;
	}

	/** A few things a bot knows how to build: every block with where it goes, from the bottom up. */
	private static List<Piece> design(java.util.Random random) {
		List<Piece> all = new ArrayList<>();
		String[] woods = {"oak", "birch", "spruce", "cherry", "acacia"}, bright = {"red", "orange", "yellow", "lime", "light_blue", "purple", "magenta", "pink"};
		String wood = woods[random.nextInt(woods.length)], color = bright[random.nextInt(bright.length)];
		switch (random.nextInt(8)) {
			case 0 -> {
				// A little house.
				for (int y = 0; y < 3; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
					if (Math.abs(x) < 2 && Math.abs(z) < 2 || x == 0 && z == 2 && y < 2) continue;
					boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
					all.add(new Piece(x, y, z, corner ? wood + "_log" : y == 1 && (x == 0 || z == 0) ? "glass" : wood + "_planks"));
				}
				for (int y = 0; y < 3; y++) for (int x = -3 + y; x <= 3 - y; x++) for (int z = -3 + y; z <= 3 - y; z++) all.add(new Piece(x, 3 + y, z, color + "_terracotta"));
			}
			case 1 -> {
				// A tree.
				for (int y = 0; y < 5; y++) all.add(new Piece(0, y, 0, wood + "_log"));
				for (int y = 3; y < 8; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (x * x + z * z + (y - 5) * (y - 5) * 1.6 <= 9.5 && (x != 0 || z != 0 || y > 4)) all.add(new Piece(x, y, z, wood + "_leaves"));
			}
			case 2 -> {
				// A heart that stands up.
				String[] rows = {"   #   ", "  ###  ", " ##### ", "#######", "#######", "### ###", " #   # "};
				for (int y = 0; y < rows.length; y++) for (int x = 0; x < 7; x++) if (rows[y].charAt(x) == '#') all.add(new Piece(x - 3, y, 0, x == 1 && y == 5 ? "white_concrete" : "red_concrete"));
			}
			case 3 -> {
				// A tower with a light on top.
				for (int y = 0; y < 8; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if ((x != 0 || z != 0) && (y != 5 || x != 0 && z != 0)) all.add(new Piece(x, y, z, random.nextInt(4) == 0 ? "cracked_stone_bricks" : "stone_bricks"));
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) all.add(new Piece(x, 8, z, "stone_bricks"));
				for (int x = -2; x <= 2; x += 2) for (int z = -2; z <= 2; z += 2) if (x != 0 || z != 0) all.add(new Piece(x, 9, z, "stone_bricks"));
				all.add(new Piece(0, 9, 0, "sea_lantern"));
			}
			case 4 -> {
				// A snowman.
				for (int[] ball : new int[][] {{1, 2}, {4, 1}}) for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + y * y + z * z <= ball[1] * ball[1] + 1 && ball[0] + y >= 0) all.add(new Piece(x, ball[0] + y, z, "snow_block"));
				all.add(new Piece(0, 4, 2, "orange_concrete"));
				all.add(new Piece(-1, 5, 1, "coal_block"));
				all.add(new Piece(1, 5, 1, "coal_block"));
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) all.add(new Piece(x, 6, z, "black_concrete"));
				all.add(new Piece(0, 7, 0, "black_concrete"));
			}
			case 5 -> {
				// A rainbow.
				String[] bow = {"red", "orange", "yellow", "lime", "light_blue", "purple"};
				for (int x = -7; x <= 7; x++) for (int y = 0; y <= 7; y++) {
					int r = (int) Math.round(Math.sqrt(x * x + y * y));
					if (r >= 2 && r <= 7) all.add(new Piece(x, y, 0, bow[7 - r] + "_concrete"));
				}
			}
			case 6 -> {
				// A mushroom.
				for (int y = 0; y < 4; y++) all.add(new Piece(0, y, 0, "mushroom_stem"));
				for (int y = 4; y < 6; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (x * x + z * z <= (y == 4 ? 10 : 5)) all.add(new Piece(x, y, z, (x * 2 + z * 3 + y) % 5 == 0 ? "white_concrete" : "red_concrete"));
			}
			default -> {
				// A pyramid.
				for (int y = 0; y < 6; y++) for (int x = -5 + y; x <= 5 - y; x++) for (int z = -5 + y; z <= 5 - y; z++) if (Math.max(Math.abs(x), Math.abs(z)) == 5 - y) all.add(new Piece(x, y, z, y == 5 ? "gold_block" : random.nextInt(5) == 0 ? "chiseled_sandstone" : "sandstone"));
			}
		}
		return all;
	}

	private record Piece(int x, int y, int z, String block) {
	}

	private final java.util.Map<java.util.UUID, List<Piece>> plans = new java.util.HashMap<>();

	/** Builds something small, one block at a time, and gives everyone a fair number of stars. */
	@Override
	boolean bot(Brain b) {
		if (visiting >= 0) {
			if (visiting >= order.size() || shown) return true;
			if (b.step != visiting + 1) {
				b.step = visiting + 1;
				b.actAt = b.now + 20 + b.random.nextInt(60);
			}
			BlockPos middle = plot(order.get(visiting));
			b.look(Vec3.atCenterOf(middle).add(0, 1, 0));
			if (b.now != b.actAt) return true;
			int blocks = 0;
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-HALF, 0, -HALF), middle.offset(HALF, 12, HALF))) if (!game.arenaLevel().getBlockState(pos).isAir()) blocks++;
			int stars = Math.clamp((blocks < 5 ? 1 : blocks < 40 ? 2 : blocks < 110 ? 3 : 4) + b.random.nextInt(3) - 1, 1, 5);
			b.hold(stars + 1);
			return true;
		}
		BlockPos middle = plot(sides.indexOf(b.c.side()));
		if (step != Step.BUILD) {
			b.roam(Vec3.atBottomCenterOf(middle), 4);
			return true;
		}
		List<Piece> plan = plans.computeIfAbsent(b.id, id -> design(b.random));
		if (b.step >= plan.size()) {
			b.roam(Vec3.atBottomCenterOf(middle).add(0, 0, HALF - 3), 3);
			return true;
		}
		Piece next = plan.get(b.step);
		BlockPos at = middle.offset(next.x, next.y, next.z);
		b.look(Vec3.atCenterOf(at));
		// From a step back, so it isn't in its own way.
		if (!b.go(Vec3.atBottomCenterOf(middle).add(0, 0, 7.5), 1.5) || b.now < b.actAt) return true;
		b.look(Vec3.atCenterOf(at));
		// It takes most of the time there is, so there's always something going on next door.
		b.actAt = b.now + Math.clamp((ends - game.clock - 200) / Math.max(1, plan.size() - b.step), 2, 24);
		set(at, block(next.block));
		noise(Vec3.atCenterOf(at), "block.stone.place", 0.5f, 1);
		b.swing();
		b.step++;
		return true;
	}

	private static String text(double average) {
		return String.format(java.util.Locale.ROOT, "%.1f \u2605", average);
	}

	@Override
	boolean decides() {
		return true;
	}

	@Override
	Long rank(Contestant c) {
		return (long) game.held.getOrDefault(c.side(), 0);
	}

	@Override
	String barText() {
		if (step != Step.BUILD) return step == Step.IDEAS ? "Suggest something to build" : "Vote for what everyone builds";
		return visiting < 0 ? named() + ", " + Game.clockText(Math.max(0, ends - game.clock)) + " left" : visiting < order.size() ? named() + ", plot " + (visiting + 1) + " of " + sides.size() : named();
	}

	@Override
	float progress() {
		return visiting < 0 ? Math.clamp((float) (ends - game.clock) / Math.max(1, ends), 0f, 1f) : shown ? 1 : Math.clamp((float) (next - game.clock) / LOOK, 0f, 1f);
	}

	@Override
	String score(Contestant c) {
		return stars.containsKey(c.side()) ? text(game.held.getOrDefault(c.side(), 0) / 10.0) : "";
	}

	@Override
	String mark(Contestant c) {
		return score(c);
	}

	/** Whether this is the plot everyone is looking at, for the tests. */
	boolean shows(Contestant c) {
		return visiting >= 0 && visiting < order.size() && sides.get(order.get(visiting)).equals(c.side());
	}

	/** The theme, for the tests. */
	String theme() {
		return theme;
	}

	@Override
	void end() {
		game.eachContestant((c, p) -> {
			p.getAbilities().mayfly = false;
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
		});
	}
}
