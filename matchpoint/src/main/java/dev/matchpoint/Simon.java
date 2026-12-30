package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Do what Simon says. When it isn't Simon who says it, don't. Three mistakes and you're out. */
final class Simon extends Arcade {
	private static final int HEARTS = 3;
	private static final List<String> NOT_SIMON = List.of("Someone says", "Steve says", "Simone says", "Salmon says", "Your friends say", "Simon thinks");
	private static final List<Item> THINGS = List.of(Items.CARROT, Items.BONE, Items.FEATHER, Items.COOKIE, Items.BOOK, Items.CLOCK, Items.STICK, Items.BUCKET, Items.DIAMOND);
	private static final List<String> WORDS = List.of("banana", "chicken", "potato", "pickle", "waffle", "penguin", "noodle", "cheese");
	private static final String[] CORNERS = {"red", "blue", "yellow", "lime"};

	/** How someone was when it was said. */
	private static final class Was {
		Vec3 at;
		float yaw, turned, last;
		boolean low, up, down;
		int still, moved;
		boolean hit, swung, said, failed;
		int doneAt = -1;
	}

	private interface Check {
		boolean done(Contestant c, ServerPlayer p, Was was);
	}

	/**
	 * @param last whether it has to be so when time is up, instead of just once
	 * @param trap whether it can also be said by someone who isn't Simon
	 */
	private record Order(String words, boolean last, boolean trap, Check check) {
	}

	private final Map<UUID, Integer> hearts = new HashMap<>();
	private final Map<UUID, Was> was = new HashMap<>();
	private final List<UUID> finished = new ArrayList<>();
	private Order order;
	private boolean simon;
	private int round, saidAt, endsAt, next;
	private String word = "";
	private int corner;
	private Item thing = Items.CARROT;
	private UUID star;
	private String lastWords = "";

	Simon(Game game) {
		super(game);
	}

	@Override
	int radius(int players) {
		return Floors.Colors.TILE * Floors.Colors.ACROSS / 2 + 3;
	}

	@Override
	String subtitle() {
		return "Only do it when Simon says it";
	}

	@Override
	Vec3 startAt(Contestant c) {
		return null;
	}

	@Override
	void equip(Contestant c, ServerPlayer p) {
		empty(p);
		for (int i = 0; i < 9; i++) put(p, i, tool(THINGS.get(i), new ItemStack(THINGS.get(i)).getHoverName().getString(), ChatFormatting.WHITE));
		// Also for whoever comes back for another life.
		hearts.put(c.id, HEARTS);
	}

	@Override
	void start() {
		int half = Floors.Colors.TILE * Floors.Colors.ACROSS / 2;
		for (int x = -half; x < half; x++) for (int z = -half; z < half; z++) set(game.center.offset(x, -1, z), block(floor(x, z) + "_concrete"));
		next = 60;
		game.eachFighter((c, p) -> hearts.put(c.id, HEARTS));
	}

	/** A color in every corner, and a white cross between them. */
	private static String floor(int x, int z) {
		if (Math.abs(x + 0.5) < 3 || Math.abs(z + 0.5) < 3) return "white";
		return CORNERS[(x < 0 ? 0 : 1) + (z < 0 ? 0 : 2)];
	}

	private Vec3 cornerAt(int i) {
		return middle().add((i % 2 == 0 ? -1 : 1) * 9.5, 0, (i / 2 == 0 ? -1 : 1) * 9.5);
	}

	private boolean inCorner(ServerPlayer p, int i) {
		return floor((int) Math.floor(p.getX() - game.center.getX()), (int) Math.floor(p.getZ() - game.center.getZ())).equals(CORNERS[i]);
	}

	private double nearest(Contestant c, ServerPlayer p) {
		double near = 99;
		for (Contestant o : game.fighters()) if (o != c) near = Math.min(near, game.player(o).position().distanceTo(p.position()));
		return near;
	}

	private static boolean sees(ServerPlayer p, ServerPlayer who) {
		return p.getLookAngle().dot(who.getEyePosition().subtract(0, 0.4, 0).subtract(p.getEyePosition()).normalize()) > 0.96;
	}

	private Order pick() {
		var random = game.random();
		List<Contestant> here = game.fighters();
		List<Order> all = new ArrayList<>();
		all.add(new Order("Jump!", false, true, (c, p, w) -> p.getY() > w.at.y + 0.4));
		all.add(new Order("Crouch!", false, true, (c, p, w) -> p.isShiftKeyDown() && !w.low));
		all.add(new Order("Look up!", false, true, (c, p, w) -> p.getXRot() < -60 && !w.up));
		all.add(new Order("Look at your feet!", false, true, (c, p, w) -> p.getXRot() > 60 && !w.down));
		all.add(new Order("Turn around!", false, true, (c, p, w) -> Math.abs(Mth.wrapDegrees(p.getYRot() - w.yaw)) > 135));
		all.add(new Order("Spin all the way round!", false, true, (c, p, w) -> Math.abs(w.turned) > 330));
		all.add(new Order("Swing your arm!", false, true, (c, p, w) -> w.swung));
		word = WORDS.get(random.nextInt(WORDS.size()));
		String now = word;
		all.add(new Order("Type " + word + "!", false, true, (c, p, w) -> w.said));
		all.add(new Order("Don't move!", true, false, (c, p, w) -> w.moved == 0));
		all.add(new Order("Don't stop moving!", true, false, (c, p, w) -> w.still == 0));
		corner = random.nextInt(4);
		String color = List.of("red", "blue", "yellow", "green").get(corner);
		int where = corner;
		all.add(new Order("Stand on " + color + "!", true, false, (c, p, w) -> inCorner(p, where)));
		all.add(new Order("Stand on white!", true, false, (c, p, w) -> floor((int) Math.floor(p.getX() - game.center.getX()), (int) Math.floor(p.getZ() - game.center.getZ())).equals("white")));
		thing = THINGS.get(random.nextInt(THINGS.size()));
		Item what = thing;
		all.add(new Order("Hold the " + new ItemStack(thing).getHoverName().getString().toLowerCase(Locale.ROOT) + "!", true, false, (c, p, w) -> p.getMainHandItem().is(what)));
		if (here.size() > 1) {
			all.add(new Order("Hit someone!", false, true, (c, p, w) -> w.hit));
			all.add(new Order("Get close to someone!", true, false, (c, p, w) -> nearest(c, p) < 2.2));
			all.add(new Order("Keep away from everyone!", true, false, (c, p, w) -> nearest(c, p) > Math.max(2.5, 6 - here.size() * 0.3)));
			Contestant who = here.get(random.nextInt(here.size()));
			star = who.id;
			all.add(new Order("Look at " + who.name + "!", true, false, (c, p, w) -> c == who || game.player(who) == null || sees(p, game.player(who))));
		}
		all.removeIf(o -> o.words.equals(lastWords));
		// What isn't Simon's only works for things nobody does by accident.
		simon = round < 3 || random.nextInt(100) < 68;
		if (!simon) all.removeIf(o -> !o.trap);
		Order chosen = all.get(random.nextInt(all.size()));
		if (!chosen.words.startsWith("Type")) word = "";
		else word = now;
		return chosen;
	}

	/** How long there is for this one. Typing takes longer. */
	private int ticks() {
		return (int) Math.max(38, 100 * Math.pow(0.95, round)) + (word.isEmpty() ? 0 : 50) + (order != null && order.words.startsWith("Stand") ? 20 : 0);
	}

	@Override
	void tick() {
		super.tick();
		if (order == null) {
			if (game.clock < next) return;
			round++;
			order = pick();
			lastWords = order.words;
			saidAt = game.clock;
			endsAt = game.clock + ticks();
			was.clear();
			finished.clear();
			game.eachFighter((c, p) -> {
				Was w = new Was();
				w.at = p.position();
				w.yaw = w.last = p.getYRot();
				w.low = p.isShiftKeyDown();
				w.up = p.getXRot() < -60;
				w.down = p.getXRot() > 60;
				was.put(c.id, w);
			});
			String says = simon ? "Simon says" : NOT_SIMON.get(game.random().nextInt(NOT_SIMON.size()));
			game.title(Component.literal(order.words).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), Component.literal(says).withStyle(ChatFormatting.AQUA), Math.min(60, endsAt - game.clock));
			game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), simon ? 1.2f : 1.15f);
			return;
		}
		for (Contestant c : game.fighters()) follow(c, game.player(c));
		if (game.clock >= endsAt) judge();
	}

	private void follow(Contestant c, ServerPlayer p) {
		Was w = was.get(c.id);
		if (w == null) return;
		w.turned += Mth.wrapDegrees(p.getYRot() - w.last);
		w.last = p.getYRot();
		int since = game.clock - saidAt;
		// A moment to stop, or to start.
		if (since == 16) w.at = p.position();
		else if (since > 16) {
			if (since % 8 == 0) {
				double far = p.position().distanceTo(w.at);
				if (order.words.startsWith("Don't stop") && far < 0.25) w.still++;
				if (order.words.equals("Don't move!") && far > 0.3) w.moved++;
				if (order.words.startsWith("Don't stop")) w.at = p.position();
			}
		}
		// Those are wrong the moment they're wrong.
		if (order.words.startsWith("Don't") && (w.still > 0 || w.moved > 0) && !w.failed) {
			w.failed = true;
			oops(p);
			return;
		}
		boolean does = order.check.done(c, p, w);
		if (!order.last && does && w.doneAt < 0) {
			w.doneAt = game.clock;
			if (simon) {
				finished.add(c.id);
				Game.soundFor(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f);
				game.titleFor(p, Component.empty(), Component.literal("Good!").withStyle(ChatFormatting.GREEN), 15);
			} else {
				w.failed = true;
				oops(p);
			}
		}
		if (every(5)) {
			boolean fine = w.failed ? false : order.last ? does : simon == (w.doneAt >= 0);
			game.steady(p, Component.literal(heart(c)).withStyle(ChatFormatting.RED).append(Component.literal("   " + (w.failed ? "Wrong" : fine && (order.last || simon) ? "Good" : "")).withStyle(w.failed ? ChatFormatting.RED : ChatFormatting.GREEN)));
		}
	}

	private void oops(ServerPlayer p) {
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f);
		game.titleFor(p, Component.literal("Oops").withStyle(ChatFormatting.RED), Component.literal(simon ? "" : "Simon didn't say it").withStyle(ChatFormatting.GRAY), 25);
	}

	private String heart(Contestant c) {
		return "\u2764".repeat(Math.max(0, hearts.getOrDefault(c.id, HEARTS)));
	}

	/** Time is up. Whoever got it wrong loses a heart. */
	private void judge() {
		List<Contestant> wrong = new ArrayList<>(), here = game.fighters();
		for (Contestant c : here) {
			ServerPlayer p = game.player(c);
			Was w = was.get(c.id);
			if (w == null) continue;
			boolean fine = !w.failed && (order.last ? order.check.done(c, p, w) : simon == (w.doneAt >= 0));
			if (!fine) wrong.add(c);
		}
		// When everyone gets everything right, being the last one is wrong, too.
		if (wrong.isEmpty() && round > 7 && simon && !order.last && finished.size() == here.size() && here.size() > 1) {
			Contestant slow = game.contestants.get(finished.getLast());
			wrong.add(slow);
			game.broadcast(Component.empty().append(named(slow)).append(Component.literal(" was the slowest.").withStyle(ChatFormatting.GRAY)));
		}
		// Nobody wins a round that everyone loses.
		if (!wrong.isEmpty() && wrong.size() == here.size() && here.stream().allMatch(c -> hearts.getOrDefault(c.id, HEARTS) <= 1)) {
			game.headsUp("Everyone got it wrong. That one doesn't count!");
			wrong.clear();
		}
		Set<UUID> said = new HashSet<>();
		for (Contestant c : wrong) {
			if (!said.add(c.id)) continue;
			ServerPlayer p = game.player(c);
			int left = hearts.merge(c.id, -1, Integer::sum);
			p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER, p.getX(), p.getY() + 1.6, p.getZ(), 6, 0.4, 0.3, 0.4, 0);
			if (left <= 0) {
				game.flash(p.level(), p.position());
				strike(null, c);
			} else game.titleFor(p, Component.literal(heart(c)).withStyle(ChatFormatting.RED), Component.literal(left == 1 ? "Your last heart" : left + " hearts left").withStyle(ChatFormatting.GRAY), 30);
		}
		if (wrong.isEmpty()) game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
		else if (wrong.size() <= 4) game.broadcast(Component.literal(String.join(", ", wrong.stream().map(c -> c.name).toList())).withStyle(ChatFormatting.RED).append(Component.literal(wrong.size() == 1 ? " loses a heart." : " lose a heart.").withStyle(ChatFormatting.GRAY)));
		order = null;
		next = game.clock + Math.max(20, 46 - round * 2);
		game.showBoard();
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		if (by != null && by != c && was.get(by.id) != null) was.get(by.id).hit = true;
		return shoves(c, by, source);
	}

	@Override
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		victim.setHealth(victim.getMaxHealth());
	}

	@Override
	void swings(Contestant c, ServerPlayer p) {
		if (was.get(c.id) != null) was.get(c.id).swung = true;
	}

	@Override
	boolean says(Contestant c, ServerPlayer p, String text) {
		Was w = was.get(c.id);
		if (order == null || word.isEmpty() || w == null || !text.toLowerCase(Locale.ROOT).contains(word)) return false;
		w.said = true;
		// Not a wall of the same word for everyone.
		return true;
	}

	/** Listens, sometimes to the wrong one, and does it. */
	@Override
	boolean bot(Brain b) {
		Was w = was.get(b.id);
		if (order == null || w == null) {
			if (b.step != -1) b.step = -1;
			b.roam(middle(), 8);
			return true;
		}
		if (b.step != round) {
			b.step = round;
			b.actAt = b.now + 8 + (3 - b.level) * 6 + b.random.nextInt(16);
			int slip = List.of(30, 16, 8, 3).get(b.level);
			b.mark = b.random.nextInt(100) < slip ? b.id : null;
			b.spot = null;
		}
		boolean wrong = b.mark != null, acts = simon != wrong;
		if (b.now < b.actAt) return true;
		String words = order.words;
		if (words.equals("Don't move!")) {
			if (wrong) b.move(new Vec3(1, 0, 0), false);
			return true;
		}
		if (words.startsWith("Don't stop")) {
			if (!wrong) b.move(new Vec3(Math.cos(b.now * 0.12), 0, Math.sin(b.now * 0.12)), false);
			return true;
		}
		if (!acts) return true;
		ServerPlayer near = game.fighters().stream().filter(o -> !o.id.equals(b.id)).map(game::player).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
		if (words.equals("Jump!")) b.jump();
		else if (words.equals("Crouch!")) b.sneak();
		else if (words.equals("Look up!")) b.look(b.me.getEyePosition().add(0.1, 9, 0));
		else if (words.startsWith("Look at your")) b.look(b.me.getEyePosition().add(0.1, -9, 0));
		else if (words.startsWith("Turn") || words.startsWith("Spin")) {
			double turn = Math.toRadians(b.me.getYRot() + 80);
			b.look(b.me.getEyePosition().add(-Math.sin(turn) * 5, 0, Math.cos(turn) * 5));
		} else if (words.startsWith("Swing")) {
			b.swing();
			w.swung = true;
		} else if (words.startsWith("Type")) w.said = true;
		else if (words.equals("Stand on white!")) b.steer(middle().add(0, 0, b.me.getZ() > middle().z ? 1 : -1), true);
		else if (words.startsWith("Stand on")) b.steer(cornerAt(corner), true);
		else if (words.startsWith("Hold")) b.hold(b.find(s -> s.is(thing)));
		else if (near != null && words.startsWith("Hit")) {
			b.look(Brain.middle(near));
			if (b.far(near) > 2.4) b.steer(near.position(), true);
			else b.hit(near);
		} else if (near != null && words.startsWith("Get close")) {
			if (b.far(near) > 1.5) b.steer(near.position(), true);
		} else if (near != null && words.startsWith("Keep away")) {
			Vec3 to = b.me.position().scale(2).subtract(near.position());
			if (b.far(near) < 7) b.steer(new Vec3(Math.clamp(to.x, middle().x - 14, middle().x + 14), to.y, Math.clamp(to.z, middle().z - 14, middle().z + 14)), true);
		} else if (words.startsWith("Look at") && star != null && game.contestants.get(star) != null && game.player(game.contestants.get(star)) != null) b.look(game.player(game.contestants.get(star)).getEyePosition());
		return true;
	}

	@Override
	String barText() {
		return order == null ? round == 0 ? "Listen closely" : "Round " + round : order.words;
	}

	@Override
	float progress() {
		return order == null ? 1 : Math.clamp((float) (endsAt - game.clock) / Math.max(1, endsAt - saidAt), 0f, 1f);
	}

	@Override
	String mark(Contestant c) {
		return c.lives > 0 ? heart(c) : "";
	}

	/** Gives this order now, for the tests. */
	void order(String words, boolean bySimon) {
		for (int i = 0; i < 400; i++) {
			order = pick();
			if (order.words.startsWith(words)) break;
		}
		simon = bySimon;
		round++;
		saidAt = game.clock;
		endsAt = game.clock + 60;
		was.clear();
		finished.clear();
		game.eachFighter((c, p) -> {
			Was w = new Was();
			w.at = p.position();
			w.yaw = w.last = p.getYRot();
			was.put(c.id, w);
		});
	}

	int hearts(UUID id) {
		return hearts.getOrDefault(id, HEARTS);
	}
}
