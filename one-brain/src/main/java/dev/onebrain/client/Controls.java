package dev.onebrain.client;

import dev.onebrain.Net;
import dev.onebrain.Part;
import dev.onebrain.mixin.client.MinecraftAccess;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Joins up this player's keys with everyone else's. On the body's own game, friends' presses are played through the same
 * code as a real keyboard and mouse, so anything a normal player can do, the body can do.
 */
public final class Controls {
	private static final int OPPOSITE = 1;
	private static final int HICCUP = 2;
	private static final int WANDERING = 4;

	private static Net.State state = Net.State.OFF;
	private static Net.Drive drive = Net.Drive.NONE;
	private static Net.@Nullable Look look;
	private static Net.Held told = new Net.Held(false, false);
	private static final Map<KeyMapping, Part> KEYS = new IdentityHashMap<>();
	private static int attacks;
	private static int uses;
	/** True while the body does what a friend pressed, so it isn't mistaken for the keyboard being let go. */
	private static boolean driving;
	private static boolean raw;

	private Controls() {
	}

	static void state(Net.State next) {
		boolean off = !next.on();
		if (off || next.parts() != state.parts()) {
			attacks = 0;
			uses = 0;
			drive = Net.Drive.NONE;
			look = null;
			told = new Net.Held(false, false);
		}
		state = next;
		if (KEYS.isEmpty()) {
			Options o = Minecraft.getInstance().options;
			KEYS.put(o.keyAttack, Part.ATTACK);
			KEYS.put(o.keyUse, Part.USE);
			KEYS.put(o.keyInventory, Part.INVENTORY);
			KEYS.put(o.keyDrop, Part.INVENTORY);
			KEYS.put(o.keySwapOffhand, Part.HOTBAR);
			KEYS.put(o.keyPickItem, Part.HOTBAR);
			for (KeyMapping slot : o.keyHotbarSlots) {
				KEYS.put(slot, Part.HOTBAR);
			}
		}
	}

	static void drive(Net.Drive next) {
		if (state.on() && state.body()) {
			drive = next;
			attacks += next.attacks();
			uses += next.uses();
		}
	}

	static void look(Net.Look next) {
		look = next;
	}

	static void off() {
		state(Net.State.OFF);
	}

	public static Net.State state() {
		return state;
	}

	public static boolean mine(Part part) {
		return !state.on() || part.in(state.parts()) && !frozen();
	}

	private static boolean frozen() {
		return state.body() ? drive.frozen() || state.frozen() : state.frozen();
	}

	/** Whether a key counts as pressed: null leaves it to the keyboard. */
	public static @Nullable Boolean down(KeyMapping key) {
		if (!state.on() || raw) {
			return null;
		}
		Part part = KEYS.get(key);
		if (part == null || mine(part)) {
			return null;
		}
		return part == Part.USE && state.body() && drive.useHeld();
	}

	public static boolean blocked(KeyMapping key) {
		if (!state.on()) {
			return false;
		}
		Part part = KEYS.get(key);
		return part != null && !mine(part);
	}

	/** Merges walking keys. */
	public static Input keys(Input own) {
		if (!state.on() || !state.body()) {
			return own;
		}
		if (frozen()) {
			return Input.EMPTY;
		}
		Input other = drive.move();
		Input walk = mine(Part.WALK) ? own : other;
		boolean jump = mine(Part.JUMP) ? own.jump() : other.jump();
		if ((drive.flags() & WANDERING) != 0) {
			walk = drive.wander();
		} else if ((drive.flags() & OPPOSITE) != 0) {
			walk = new Input(walk.backward(), walk.forward(), walk.right(), walk.left(), false, false, false);
		}
		return new Input(walk.forward(), walk.backward(), walk.left(), walk.right(), jump || (drive.flags() & HICCUP) != 0,
				mine(Part.SNEAK) ? own.shift() : other.shift(), mine(Part.SPRINT) ? own.sprint() : other.sprint());
	}

	/** Stops the game giving up on a block because nobody is holding this mouse. */
	public static boolean keepMining() {
		return state.on() && state.body() && !mine(Part.ATTACK) && !driving;
	}

	/** Runs after the game has noted the old view and before the player moves, so views turn smoothly between ticks. */
	public static void turn() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!state.on() || player == null || mine(Part.LOOK) && !frozen()) {
			return;
		}
		float yaw;
		float pitch;
		if (state.body()) {
			if (!drive.looks()) {
				return;
			}
			yaw = drive.yaw();
			pitch = drive.pitch();
		} else if (look != null) {
			yaw = look.yaw();
			pitch = look.pitch();
		} else {
			return;
		}
		float now = player.getYRot();
		player.setYRot(now + Mth.wrapDegrees(yaw - now));
		player.setXRot(pitch);
	}

	static void after(Minecraft mc) {
		if (!state.on() || mc.player == null || mc.gameMode == null) {
			return;
		}
		if (state.body()) {
			act(mc);
		} else {
			tell(mc);
		}
	}

	/** Uses the body's hands for whoever has them. */
	private static void act(Minecraft mc) {
		LocalPlayer player = mc.player;
		MinecraftAccess game = (MinecraftAccess) mc;
		if (frozen() || !player.isAlive()) {
			attacks = 0;
			uses = 0;
			return;
		}
		driving = true;
		try {
			if (!mine(Part.USE)) {
				if (player.isUsingItem()) {
					uses = 0;
					if (!drive.useHeld()) {
						mc.gameMode.releaseUsingItem(player);
					}
				} else if (uses > 0) {
					uses--;
					game.onebrain$use();
				} else if (drive.useHeld() && game.onebrain$useDelay() == 0) {
					game.onebrain$use();
				}
			}
			if (!mine(Part.ATTACK)) {
				mc.missTime = 0;
				boolean instant = false;
				if (attacks > 0) {
					attacks--;
					instant = !player.isUsingItem() && game.onebrain$attack();
				}
				game.onebrain$mine(!instant && drive.attackHeld());
			}
		} finally {
			driving = false;
		}
	}

	/** Friends with the mod say exactly which buttons are down, instead of leaving the host to work it out. */
	private static void tell(Minecraft mc) {
		raw = true;
		Net.Held now;
		try {
			boolean playing = mc.gui.screen() == null;
			now = new Net.Held(playing && mc.options.keyAttack.isDown(), playing && mc.options.keyUse.isDown());
		} finally {
			raw = false;
		}
		if (!now.equals(told) && ClientPlayNetworking.canSend(Net.Held.TYPE)) {
			told = now;
			ClientPlayNetworking.send(now);
		}
	}
}
