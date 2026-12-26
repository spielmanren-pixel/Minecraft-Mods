package io.github.somethingsoff;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Lets a prank wait for the victim to do something. */
public final class Triggers {
	public enum On {
		JUMP("jump"), LAND("land"), SNEAK("sneak"), STAND("stop sneaking"), SPRINT("start sprinting"), STOP("stop walking"), OPEN("open something"),
		CLOSE("close a menu"), SLOT("switch slots"), BREAK("break a block"), HIT("hit something"), USE("use an item"), TOUCH("click a block"),
		HURT("get hurt"), LOOK_UP("look straight up"), LOOK_DOWN("look at their feet"), IDLE("stand still for 15 seconds"),
		WATER("get in water"), EAT("finish eating"), CLOSE_FRIEND("stand next to a friend"),
		SLEEP("get into bed"), WAKE("get out of bed"), MOUNT("ride something"), DISMOUNT("stop riding"), LEVEL_UP("gain a level"),
		LOW("drop to three hearts"), DROP("throw an item"), KILL("defeat a mob"), DIVE("put their head underwater"), SURFACE("come up for air"),
		NIGHT("see night fall"), DAWN("see the sun come up"), RAIN("get rained on"), TRAVEL("change dimension"), CAVE("go deep underground"),
		CRAFT("open a crafting table"), FURNACE("open a furnace"), TRADE("trade with a villager"), ORE("mine an ore"), LOG("chop a log");

		public final String text;

		On(String text) {
			this.text = text;
		}
	}

	private static final class Armed {
		final On on;
		final long until;
		final Predicate<Ctx> run;
		int left;

		Armed(On on, int left, long until, Predicate<Ctx> run) {
			this.on = on;
			this.left = left;
			this.until = until;
			this.run = run;
		}
	}

	private record Heard(String word, long until, Consumer<Ctx> run) {
	}

	private static final class Was {
		boolean ground = true, sneak, sprint, menu, up, down, water, friend, moving;
		boolean fresh = true, sleep, ride, low, dive, dark, rain, cave;
		int slot, food, still, level, drops, kills;
		double x, y, z;
		Object world;
	}

	private static final Map<UUID, List<Armed>> ARMED = new HashMap<>();
	private static final Map<UUID, List<Heard>> HEARD = new HashMap<>();
	private static final Map<UUID, Was> WAS = new HashMap<>();
	private static final Map<UUID, ArrayDeque<Spot>> TRAILS = new HashMap<>();
	private static final Map<UUID, ArrayDeque<String>> SAID = new HashMap<>();
	private static long now;

	/** Where someone was, four times a second, for the last ten minutes or so. */
	public record Spot(Level world, Vec3 at) {
	}

	/** Something they did, and where and when. */
	public record Did(On on, Level world, Vec3 at, long when) {
	}

	/** A block they broke, and when. */
	public record Dug(Level world, BlockPos pos, BlockState was, long when) {
	}

	private static final Map<UUID, ArrayDeque<Did>> JOURNAL = new HashMap<>();
	private static final Map<UUID, ArrayDeque<Dug>> DUG = new HashMap<>();

	/** What they've done lately, oldest first. */
	public static List<Did> journal(UUID who) {
		return List.copyOf(JOURNAL.getOrDefault(who, new ArrayDeque<>()));
	}

	/** The blocks they've broken lately, oldest first. */
	public static List<Dug> dug(UUID who) {
		return List.copyOf(DUG.getOrDefault(who, new ArrayDeque<>()));
	}

	public static long now() {
		return now;
	}

	public static void dig(Player player, Level level, BlockPos pos, BlockState was) {
		var all = DUG.computeIfAbsent(player.getUUID(), u -> new ArrayDeque<>());
		all.addLast(new Dug(level, pos.immutable(), was, now));
		if (all.size() > 120) {
			all.removeFirst();
		}
	}

	private static void note(Player player, On on) {
		var all = JOURNAL.computeIfAbsent(player.getUUID(), u -> new ArrayDeque<>());
		all.addLast(new Did(on, player.level(), player.position(), now));
		if (all.size() > 200) {
			all.removeFirst();
		}
	}

	public static List<Spot> trail(UUID who) {
		return List.copyOf(TRAILS.getOrDefault(who, new ArrayDeque<>()));
	}

	/** The last few things they typed, oldest first. */
	public static List<String> said(UUID who) {
		return List.copyOf(SAID.getOrDefault(who, new ArrayDeque<>()));
	}

	private Triggers() {
	}

	/** Runs the next {@code times} times they do this, forgetting about it after {@code minutes}. */
	public static void arm(Ctx c, On on, int times, int minutes, Consumer<Ctx> run) {
		attempt(c, on, times, minutes, n -> {
			run.accept(n);
			return true;
		});
	}

	/** Like {@link #arm}, but when {@code run} returns false nothing came of it, so it waits for the next time. */
	public static void attempt(Ctx c, On on, int times, int minutes, Predicate<Ctx> run) {
		Armed armed = new Armed(on, times, now + minutes * 1200L, run);
		Director.note(TRIED, armed);
		ARMED.computeIfAbsent(c.id(), u -> new ArrayList<>()).add(armed);
	}

	/** What the prank being tried is waiting for, in case it turns out not to be possible. */
	private static final List<Object> TRIED = new ArrayList<>();

	static void trying() {
		TRIED.clear();
	}

	static void takeBack() {
		ARMED.values().forEach(all -> all.removeAll(TRIED));
		HEARD.values().forEach(all -> all.removeAll(TRIED));
		TRIED.clear();
	}

	/** Runs once when they type this word in chat. */
	public static void hear(Ctx c, String word, int minutes, Consumer<Ctx> run) {
		Heard heard = new Heard(word, now + minutes * 1200L, run);
		Director.note(TRIED, heard);
		HEARD.computeIfAbsent(c.id(), u -> new ArrayList<>()).add(heard);
	}

	/** How many things are waiting for this person to do something. */
	public static int waiting(UUID who) {
		return ARMED.getOrDefault(who, List.of()).size() + HEARD.getOrDefault(who, List.of()).size();
	}

	public static void clear(UUID who) {
		if (who == null) {
			ARMED.clear();
			HEARD.clear();
		} else {
			ARMED.remove(who);
			HEARD.remove(who);
		}
	}

	static void reset() {
		clear(null);
		WAS.clear();
		TRAILS.clear();
		JOURNAL.clear();
		DUG.clear();
		SAID.clear();
	}

	public static void fire(Player player, On on) {
		if (player instanceof ServerPlayer) {
			note(player, on);
		}
		List<Armed> list = player instanceof ServerPlayer ? ARMED.get(player.getUUID()) : null;
		if (list == null || list.isEmpty()) {
			return;
		}
		for (Armed a : List.copyOf(list)) {
			if (a.on == on && a.left-- > 0) {
				// Next tick, so we never meddle in the middle of the game handling the action.
				Ctx c = new Ctx((ServerPlayer) player);
				c.later(1, n -> {
					if (!a.run.test(n) && a.until > now) {
						a.left++;
						var waiting = ARMED.computeIfAbsent(n.id(), u -> new ArrayList<>());
						if (!waiting.contains(a)) {
							waiting.add(a);
						}
					}
				});
			}
		}
		list.removeIf(a -> a.left <= 0 || a.until < now);
	}

	public static void heard(ServerPlayer p, String message) {
		var said = SAID.computeIfAbsent(p.getUUID(), u -> new ArrayDeque<>());
		if (!message.isBlank() && message.length() <= 60) {
			said.addLast(message);
			if (said.size() > 8) {
				said.removeFirst();
			}
		}
		List<Heard> list = HEARD.get(p.getUUID());
		if (list != null) {
			String text = message.toLowerCase(Locale.ROOT);
			for (Heard h : List.copyOf(list)) {
				if (h.until < now) {
					list.remove(h);
				} else if (text.contains(h.word)) {
					list.remove(h);
					new Ctx(p).later(12, h.run);
				}
			}
		}
	}

	static void register() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
			dig(player, level, pos, state);
			fire(player, On.BREAK);
			if (state.is(BlockTags.ORES)) {
				fire(player, On.ORE);
			} else if (state.is(BlockTags.LOGS)) {
				fire(player, On.LOG);
			}
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			fire(player, On.HIT);
			return InteractionResult.PASS;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			fire(player, On.USE);
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			fire(player, On.TOUCH);
			if (player instanceof ServerPlayer p && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
				Real.touched(p, hit.getBlockPos());
			}
			return InteractionResult.PASS;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer p) {
				fire(p, On.HURT);
			}
		});
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, type) -> heard(sender, message.signedContent()));
	}

	public static void tick(ServerPlayer p) {
		now = p.level().getServer().getTickCount();
		Was w = WAS.computeIfAbsent(p.getUUID(), u -> new Was());
		EnumSet<On> did = EnumSet.noneOf(On.class);
		boolean ground = p.onGround();
		if (w.ground && !ground && p.getY() > w.y) {
			did.add(On.JUMP);
		}
		if (!w.ground && ground) {
			did.add(On.LAND);
		}
		w.ground = ground;
		if (p.isShiftKeyDown() != w.sneak) {
			did.add(w.sneak ? On.STAND : On.SNEAK);
			w.sneak = !w.sneak;
		}
		if (p.isSprinting() && !w.sprint) {
			did.add(On.SPRINT);
		}
		w.sprint = p.isSprinting();
		boolean menu = p.containerMenu != p.inventoryMenu;
		if (menu != w.menu) {
			did.add(menu ? On.OPEN : On.CLOSE);
			if (p.containerMenu instanceof CraftingMenu) {
				did.add(On.CRAFT);
			} else if (p.containerMenu instanceof AbstractFurnaceMenu) {
				did.add(On.FURNACE);
			} else if (p.containerMenu instanceof MerchantMenu) {
				did.add(On.TRADE);
			}
			w.menu = menu;
		}
		int slot = p.getInventory().getSelectedSlot();
		if (slot != w.slot) {
			did.add(On.SLOT);
			w.slot = slot;
		}
		int food = p.getFoodData().getFoodLevel();
		if (food > w.food && w.food > 0) {
			did.add(On.EAT);
		}
		w.food = food;
		boolean up = p.getXRot() < -75;
		boolean down = p.getXRot() > 75;
		if (up && !w.up) {
			did.add(On.LOOK_UP);
		}
		if (down && !w.down) {
			did.add(On.LOOK_DOWN);
		}
		w.up = up;
		w.down = down;
		if (p.isInWater() && !w.water) {
			did.add(On.WATER);
		}
		w.water = p.isInWater();
		boolean moving = Math.abs(p.getX() - w.x) + Math.abs(p.getZ() - w.z) > 0.01;
		if (!moving && w.moving) {
			did.add(On.STOP);
		}
		w.still = moving ? 0 : w.still + 1;
		if (w.still == 300) {
			did.add(On.IDLE);
		}
		w.moving = moving;
		w.x = p.getX();
		w.y = p.getY();
		w.z = p.getZ();
		if (w.fresh || now % 10 == 0) {
			boolean friend = p.level().players().stream().anyMatch(o -> o != p && !o.isSpectator() && o.distanceToSqr(p) < 6);
			if (friend && !w.friend) {
				did.add(On.CLOSE_FRIEND);
			}
			w.friend = friend;
		}
		w.sleep = change(did, w.sleep, p.isSleeping(), On.SLEEP, On.WAKE);
		w.ride = change(did, w.ride, p.isPassenger(), On.MOUNT, On.DISMOUNT);
		w.low = change(did, w.low, p.getHealth() <= 6, On.LOW, null);
		w.dive = change(did, w.dive, p.isUnderWater(), On.DIVE, On.SURFACE);
		int drops = p.getStats().getValue(Stats.CUSTOM.get(Stats.DROP));
		int kills = p.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS));
		if (p.experienceLevel > w.level) {
			did.add(On.LEVEL_UP);
		}
		if (drops > w.drops) {
			did.add(On.DROP);
		}
		if (kills > w.kills) {
			did.add(On.KILL);
		}
		w.level = p.experienceLevel;
		w.drops = drops;
		w.kills = kills;
		if (p.level() != w.world) {
			did.add(On.TRAVEL);
			w.world = p.level();
			w.dark = p.level().isDarkOutside();
			w.rain = p.level().isRainingAt(p.blockPosition().above());
		}
		if (w.fresh || now % 10 == 0) {
			if (p.level().dimension() == Level.OVERWORLD) {
				w.dark = change(did, w.dark, p.level().isDarkOutside(), On.NIGHT, On.DAWN);
				// Nobody sees night fall from down a mine.
				if ((did.contains(On.NIGHT) || did.contains(On.DAWN)) && !new Ctx(p).openSky()) {
					did.remove(On.NIGHT);
					did.remove(On.DAWN);
				}
				w.rain = change(did, w.rain, p.level().isRainingAt(p.blockPosition().above()), On.RAIN, null);
			}
			w.cave = change(did, w.cave, deep(p), On.CAVE, null);
		}
		if (now % 5 == 0) {
			remember(p);
		}
		// The first look only finds out how things are. Nothing has happened yet.
		if (w.fresh) {
			w.fresh = false;
			return;
		}
		did.forEach(on -> fire(p, on));
	}

	public static void remember(ServerPlayer p) {
		var trail = TRAILS.computeIfAbsent(p.getUUID(), u -> new ArrayDeque<>());
		trail.addLast(new Spot(p.level(), p.position()));
		if (trail.size() > 2600) {
			trail.removeFirst();
		}
	}

	/** Well below the surface with no sky. */
	public static boolean deep(ServerPlayer p) {
		return p.level().dimension() == Level.OVERWORLD && p.getY() < 45 && !p.level().canSeeSky(p.blockPosition());
	}

	private static boolean change(EnumSet<On> did, boolean was, boolean is, On start, On stop) {
		if (is && !was) {
			did.add(start);
		} else if (was && !is && stop != null) {
			did.add(stop);
		}
		return is;
	}
}
