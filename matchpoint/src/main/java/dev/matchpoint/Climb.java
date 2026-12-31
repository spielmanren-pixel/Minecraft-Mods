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
		int from, step;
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

	/** The one they stand on, or -1. */
	private int under(ServerPlayer p) {
		Vec3 at = lobby.from(p);
		if (!p.onGround() || at.y < -1) return -1;
		for (int i = course.steps.size() - 1; i >= 0; i--) {
			Course.Step s = course.steps.get(i);
			double out = s.wide() / 2.0 + 0.3;
			if (Math.abs(at.y - s.y()) < 0.6 && Math.abs(at.x - s.midX()) < out && Math.abs(at.z - s.midZ()) < out) return i;
		}
		return -1;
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
			r.step = 0;
			r.from = now;
		}
		if (at > r.step && course.steps.get(at).rest()) {
			r.step = at;
			if (at == course.steps.size() - 1) {
				lobby.done(p, course.key, course.title, now - r.from, true);
				leave(p);
				show();
				return;
			}
			Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f);
		}
		double y = lobby.from(p).y, from = course.steps.get(r.step).y();
		boolean landed = p.isInWater() || p.onGround() && at < r.step;
		if (r.step == 0 && landed && !p.isInWater()) {
			if (at < 0 && on(0).distanceTo(p.position()) > 3.5) leave(p);
		} else if (landed || y < from - 6) back(p, r.step);
		if (runs.containsKey(p.getUUID())) game.steady(p, Hud.Line.GOAL, Component.literal(Lobby.time(now - r.from)).withStyle(ChatFormatting.WHITE));
	}

	/** On this checkpoint, looking at the next jump. */
	private void back(ServerPlayer p, int step) {
		lobby.put(p, on(step), on(step + 1));
		Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.4f);
	}

	@Override
	boolean uses(ServerPlayer p, ItemStack held) {
		if (!Goals.marked(held, "over")) return false;
		back(p, 0);
		return true;
	}

	@Override
	void leave(ServerPlayer p) {
		if (runs.remove(p.getUUID()) == null) return;
		game.hud.gone(p, Hud.Line.GOAL);
		lobby.carry(p);
	}
}
