package dev.matchpoint.client;

import dev.matchpoint.Flight;
import dev.matchpoint.Flyover;
import dev.matchpoint.Net;
import dev.matchpoint.Settings;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The camera on its way down to a map, moved with every picture. The server says which way it goes and when it has to
 * be there. In the end it's exactly where the player's own eyes are and looks where they look, so nothing jumps when
 * it's over, and whoever moves the mouse before that already turns with it.
 */
public final class Opening {
	/** How much wider everything looks while it's at its fastest. */
	private static final double WIDER = 0.13;
	/** How long the hearts and the items take to come up, in seconds. */
	private static final double RISES = 0.45;

	private static Flight flight;
	private static Vec3 middle;
	/** Ticks it has been waiting in the air, and how much of the time is over, now and a tick ago. */
	private static int age, left = -1;
	private static double time, was;
	/** From this close on they don't see themselves any more, because the camera would be in their head. */
	private static final double NEAR = 1.1;
	/** Their hands come up with what the game gives them, and not before. */
	private static final double HANDS = 0.15;

	/** When they were back behind their own eyes, and when it was over. */
	private static double near = -100, landed = -100;

	private Opening() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(Net.FlightMessage.TYPE, (message, context) -> Stage.safely(() -> receive(message.json())));
	}

	private static void receive(String json) {
		if (json.isEmpty()) {
			if (flight != null) land();
			return;
		}
		Flyover.Told told = Settings.GSON.fromJson(json, Flyover.Told.class);
		if (told.flight != null && told.flight.at.length > 1) {
			flight = told.flight;
			middle = new Vec3(told.middle[0], told.middle[1], told.middle[2]);
			age = 0;
			time = was = 0;
		}
		left = told.left;
	}

	static void forget() {
		flight = null;
		left = -1;
		near = landed = -100;
	}

	/** Once a tick, but not while the game is paused. */
	static void tick(Minecraft client) {
		if (flight == null || client.isPaused()) return;
		if (client.player == null || client.level == null) {
			forget();
			return;
		}
		age++;
		was = time;
		if (left > 0) time += (1 - time) / left--;
		double[] at = camera(1);
		if (flight != null && left >= 0 && new Vec3(at[0], at[1], at[2]).distanceTo(client.player.getEyePosition()) < NEAR) mine(client);
	}

	/** Their own eyes again, with everything that belongs to that. */
	private static void mine(Minecraft client) {
		if (client.player == null || client.getCameraEntity() == client.player) return;
		client.setCameraEntity(client.player);
		near = Motion.now();
	}

	private static void land() {
		flight = null;
		left = -1;
		landed = Motion.now();
		mine(Minecraft.getInstance());
	}

	/** Whether the camera is on its way. */
	public static boolean on() {
		return flight != null;
	}

	private static double now(float partial) {
		return was + (time - was) * partial;
	}

	/** Where the camera is in this picture: x, y, z, yaw and pitch. Null when it's wherever the game puts it. */
	public static double[] camera(float partial) {
		LocalPlayer me = Minecraft.getInstance().player;
		if (flight == null || me == null) return null;
		double now = now(partial);
		if (now >= 1) {
			// The server says so too, but that takes a moment to get here.
			land();
			return own(me, partial);
		}
		double wait = Flyover.drift(age + (left < 0 ? partial : 0)), own = Flight.own(now);
		double[] at = flight.on(wait + (1 - wait) * Flight.way(now)), end = flight.at[flight.at.length - 1], eye = own(me, partial);
		return new double[] {middle.x + at[0] + (eye[0] - middle.x - end[0]) * own, middle.y + at[1] + (eye[1] - middle.y - end[1]) * own, middle.z + at[2] + (eye[2] - middle.z - end[2]) * own,
			at[3] + Math.IEEEremainder(eye[3] - end[3], 360) * own, Math.clamp(at[4] + (eye[4] - end[4]) * own, -90, 90)};
	}

	private static double[] own(LocalPlayer me, float partial) {
		Vec3 eye = me.getEyePosition(partial);
		return new double[] {eye.x, eye.y, eye.z, me.getViewYRot(partial), me.getViewXRot(partial)};
	}

	/** How much wider than always everything looks. */
	public static float wide(float partial) {
		return flight == null || Motion.calm ? 1 : (float) (1 + WIDER * Flight.speed(now(partial)));
	}

	/** How far below their place the hearts and the items are, from 1 to 0. */
	static float below() {
		return 1 - Motion.out(Motion.since(near, RISES));
	}

	/** Nobody has a hand in the picture yet. */
	public static boolean hands() {
		return flight == null && Motion.now() - landed > HANDS;
	}
}
