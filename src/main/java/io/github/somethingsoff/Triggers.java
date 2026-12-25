package io.github.somethingsoff;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Lets a prank wait for the victim to do something. */
public final class Triggers {
	public enum On {
		JUMP("jump"), LAND("land"), SNEAK("sneak"), STAND("stop sneaking"), SPRINT("start sprinting"), STOP("stop walking"), OPEN("open something"),
		CLOSE("close a menu"), SLOT("switch slots"), BREAK("break a block"), HIT("hit something"), USE("use an item"), TOUCH("click a block"),
		HURT("get hurt"), LOOK_UP("look straight up"), LOOK_DOWN("look at their feet"), IDLE("stand still for 15 seconds"),
		WATER("get in water"), EAT("finish eating"), CLOSE_FRIEND("stand next to a friend");

		public final String text;

		On(String text) {
			this.text = text;
		}
	}

	private static final class Armed {
		final On on;
		final long until;
		final Consumer<Ctx> run;
		int left;

		Armed(On on, int left, long until, Consumer<Ctx> run) {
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
		int slot, food, still;
		double x, y, z;
	}

	private static final Map<UUID, List<Armed>> ARMED = new HashMap<>();
	private static final Map<UUID, List<Heard>> HEARD = new HashMap<>();
	private static final Map<UUID, Was> WAS = new HashMap<>();
	private static long now;

	private Triggers() {
	}

	/** Runs the next {@code times} times they do this, forgetting about it after {@code minutes}. */
	public static void arm(Ctx c, On on, int times, int minutes, Consumer<Ctx> run) {
		ARMED.computeIfAbsent(c.id(), u -> new ArrayList<>()).add(new Armed(on, times, now + minutes * 1200L, run));
	}

	/** Runs once when they type this word in chat. */
	public static void hear(Ctx c, String word, int minutes, Consumer<Ctx> run) {
		HEARD.computeIfAbsent(c.id(), u -> new ArrayList<>()).add(new Heard(word, now + minutes * 1200L, run));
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
	}

	public static void fire(Player player, On on) {
		List<Armed> list = player instanceof ServerPlayer ? ARMED.get(player.getUUID()) : null;
		if (list == null || list.isEmpty()) {
			return;
		}
		for (Armed a : List.copyOf(list)) {
			if (a.on == on && a.left-- > 0) {
				// Next tick, so we never meddle in the middle of the game handling the action.
				Ctx c = new Ctx((ServerPlayer) player);
				c.later(1, a.run);
			}
		}
		list.removeIf(a -> a.left <= 0 || a.until < now);
	}

	static void heard(ServerPlayer p, String message) {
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
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> fire(player, On.BREAK));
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
			return InteractionResult.PASS;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer p) {
				fire(p, On.HURT);
			}
		});
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, type) -> heard(sender, message.signedContent()));
	}

	static void tick(ServerPlayer p) {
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
		if (now % 10 == 0) {
			boolean friend = p.level().players().stream().anyMatch(o -> o != p && !o.isSpectator() && o.distanceToSqr(p) < 6);
			if (friend && !w.friend) {
				did.add(On.CLOSE_FRIEND);
			}
			w.friend = friend;
		}
		did.forEach(on -> fire(p, on));
	}
}
