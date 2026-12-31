package dev.matchpoint;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** A parkour. The time runs from the first jump, and whoever falls goes on from their last checkpoint. */
final class Climb extends Lobby.Fun {
	private static final class Run {
		/** When it began, their last checkpoint, the last thing they stood on, and for how long they've been off it. */
		int from, step, last, off;
		/** They didn't get everywhere by jumping, so it doesn't count. */
		boolean helped;
	}

	private final Map<UUID, Run> runs = new HashMap<>();
	private final Course course;
	private Entity board;

	Climb(Lobby lobby, Course course) {
		super(lobby);
		this.course = course;
	}

	@Override
	boolean has(UUID id) {
		return runs.containsKey(id);
	}

	@Override
	void open() {
		runs.clear();
		board = null;
		show();
	}

	private void show() {
		board = lobby.words(board, lobby.at(course.start().midX() - 2.6, 2.7, course.start().midZ() - 1.6), lobby.board(course.label, course.key, true, 5), 1);
	}

	private Vec3 on(int i) {
		Course.Step s = course.steps.get(i);
		return lobby.at(s.midX(), s.y(), s.midZ());
	}

	/** The one they stand on, or -1. A checkpoint has a wide edge, and the end is everything up there. */
	private int under(ServerPlayer p) {
		Vec3 at = lobby.from(p);
		if (!p.onGround() || at.y < -1) return -1;
		for (int i = course.steps.size() - 1; i >= 0; i--) {
			Course.Step s = course.steps.get(i);
			double out = s.wide() / 2.0 + (i > 0 && s.rest() ? 1.35 : 0.35);
			if (Math.abs(at.y - s.y()) < 0.6 && Math.abs(at.x - s.midX()) < out && Math.abs(at.z - s.midZ()) < out) return i;
		}
		Course.Step end = course.end();
		return Math.abs(at.y - end.y()) < 1.6 && Math.hypot(at.x - end.midX(), at.z - end.midZ()) < course.top ? course.steps.size() - 1 : -1;
	}

	/** On a branch or something else right next to where they are anyway, so nobody has to bring them back. */
	private boolean beside(Run r, Vec3 at) {
		for (int i = r.last; i <= Math.min(r.last + 1, course.steps.size() - 1); i++) {
			Course.Step s = course.steps.get(i);
			if (at.y > s.y() - 1.7 && Math.hypot(at.x - s.midX(), at.z - s.midZ()) < s.wide() / 2.0 + 2.5) return true;
		}
		return false;
	}

	@Override
	void tick(ServerPlayer p, int now) {
		if (Bots.is(p)) return;
		Run r = runs.get(p.getUUID());
		int at = under(p);
		if (r == null) {
			if (at != 0) return;
			r = new Run();
			runs.put(p.getUUID(), r);
			p.getInventory().clearContent();
			Play.put(p, 7, Goals.mark(Play.tool(Items.CLOCK, "Start over", ChatFormatting.YELLOW), "over"));
			Play.put(p, 8, Lobby.door());
		}
		if (at == 0) {
			r.step = r.last = 0;
			r.from = now;
			r.helped = false;
		}
		if (p.getAbilities().flying) r.helped = true;
		if (at > r.step && course.steps.get(at).rest()) {
			r.step = at;
			if (at == course.steps.size() - 1) {
				if (r.helped) game.flash(p, Component.literal("Not counted").withStyle(ChatFormatting.GRAY));
				else lobby.done(p, course.key, course.title, now - r.from, true);
				leave(p);
				show();
				return;
			}
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f);
		}
		if (at >= r.step) r.last = at;
		Vec3 here = lobby.from(p);
		// Only when they really landed somewhere else. The moment they touch the edge of something doesn't count.
		boolean off = p.isInWater() || p.onGround() && (at < 0 ? !beside(r, here) : at < r.step);
		r.off = off ? r.off + 1 : 0;
		if (r.last == 0) {
			// Nobody jumped yet. They just walk on.
			if (r.off > 1) leave(p);
		} else if (r.off > 1 || here.y < Math.min(course.steps.get(r.last).y(), course.steps.get(Math.min(r.last + 1, course.steps.size() - 1)).y()) - 4) back(p, r, r.step);
		if (runs.containsKey(p.getUUID())) game.steady(p, Hud.Line.GOAL, Component.literal(Lobby.time(now - r.from)).withStyle(ChatFormatting.WHITE));
	}

	/** On this checkpoint, with a bit of room to run, looking at the next jump. */
	private void back(ServerPlayer p, Run r, int step) {
		r.step = r.last = step;
		r.off = 0;
		Vec3 to = on(step), next = on(step + 1), way = next.subtract(to).multiply(1, 0, 1).normalize();
		lobby.put(p, to.subtract(way.scale(0.8)), next);
		Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.4f);
	}

	/** For the owner: at the beginning, whatever they were doing. */
	void start(ServerPlayer p) {
		lobby.stop(p);
		Vec3 to = on(0);
		lobby.put(p, to, on(1));
	}

	/** For the owner: straight to the next checkpoint. */
	void skip(ServerPlayer p) {
		Run r = runs.get(p.getUUID());
		if (r == null) {
			start(p);
			return;
		}
		int next = r.step + 1;
		while (next < course.steps.size() - 1 && !course.steps.get(next).rest()) next++;
		// The end would be over right away, so that's the last one before it.
		if (next < course.steps.size() - 1) back(p, r, next);
		r.helped = true;
	}

	@Override
	boolean uses(ServerPlayer p, ItemStack held) {
		if (!Goals.marked(held, "over")) return false;
		Run r = runs.get(p.getUUID());
		if (r != null) back(p, r, 0);
		return true;
	}

	@Override
	void leave(ServerPlayer p) {
		if (runs.remove(p.getUUID()) == null) return;
		game.hud.gone(p, Hud.Line.GOAL);
		lobby.carry(p);
	}
}
