package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Pointing something out for your team: a mark that only they see, also through walls, with how far it is. On someone
 * from another team it says who's there. The mark stays where it was put, so nobody is followed.
 */
final class Pings {
	/** How far away something can be, how long a mark stays, and the least time between two from the same person. */
	private static final int REACH = 96, STAYS = 120, APART = 12;

	private record Mark(UUID by, ServerPlayer to, Entity words, Vec3 at, String text, ChatFormatting color, int until) {
	}

	private final Game game;
	private final List<Mark> marks = new ArrayList<>();
	private final Map<UUID, Integer> last = new HashMap<>();

	Pings(Game game) {
		this.game = game;
	}

	/** Marks whatever someone looks at. Gives back what went wrong, or null. */
	String point(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		if (game.phase() != Phase.FIGHT || c == null || c.lives <= 0 || p.isSpectator() || !p.isAlive()) return "You can point things out for your team during a fight.";
		if (c.team < 0 && c.camp == null || game.secret()) return "You can point things out once you're on a team.";
		if (game.refuses(p, Limit.CHAT)) return null;
		int now = game.server.getTickCount();
		if (now - last.getOrDefault(c.id, -100) < APART) return null;
		ServerPlayer foe = foe(c, p);
		HitResult hit = p.pick(REACH, 1, false);
		if (foe == null && hit.getType() == HitResult.Type.MISS) return "That's too far away to point at.";
		last.put(c.id, now);
		Vec3 at = foe != null ? foe.position().add(0, foe.getBbHeight() + 0.4, 0) : hit.getLocation().add(0, 0.7, 0);
		take(c.id);
		String text = foe != null ? "! " + foe.getPlainTextName() + " !" : "\u25BC " + c.name;
		ChatFormatting color = foe != null ? ChatFormatting.RED : ChatFormatting.YELLOW;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer mate = game.player(o);
			if (mate == null || !o.side().equals(c.side()) || mate.level() != p.level()) continue;
			mark(new Mark(c.id, mate, null, at, text, color, now + STAYS));
			if (mate != p) game.flash(mate, Component.literal(foe != null ? c.name + " sees " + foe.getPlainTextName() + "!" : c.name + " points something out").withStyle(color));
			Game.soundFor(mate, foe != null ? SoundEvents.NOTE_BLOCK_BIT.value() : SoundEvents.NOTE_BLOCK_PLING.value(), foe != null ? 0.8f : 1.6f);
		}
		return null;
	}

	/** Whoever of the others they look right at, as long as they can really see them. */
	private ServerPlayer foe(Contestant c, ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		ServerPlayer best = null;
		double nearest = REACH;
		for (Contestant o : game.contestants.values()) {
			ServerPlayer e = game.player(o);
			if (e == null || !o.against(c) || e.level() != p.level() || !e.isAlive() || e.isSpectator() || e.isInvisible()) continue;
			Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
			double far = to.length();
			// Close by it's a wide target, far away one still has to look at them.
			if (far >= nearest || to.normalize().dot(look) < Math.cos(Math.max(0.035, Math.atan2(0.9, far))) || !p.hasLineOfSight(e)) continue;
			nearest = far;
			best = e;
		}
		return best;
	}

	private static Component words(Mark mark) {
		return Component.literal(mark.text).withStyle(mark.color, ChatFormatting.BOLD)
			.append(Component.literal("\n" + Math.round(mark.to.position().distanceTo(mark.at)) + " blocks").withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false)));
	}

	private void mark(Mark mark) {
		// Further away it's bigger, so it can be read from anywhere.
		float size = (float) Math.clamp(mark.to.position().distanceTo(mark.at) * 0.05, 0.7, 4);
		CompoundTag tag = Displays.words(mark.at, words(mark), size);
		tag.putBoolean("see_through", true);
		Entity words = Numbers.send(mark.to, tag);
		if (words != null) marks.add(new Mark(mark.by, mark.to, words, mark.at, mark.text, mark.color, mark.until));
	}

	void tick() {
		if (marks.isEmpty()) return;
		int now = game.server.getTickCount();
		marks.removeIf(m -> {
			if (now >= m.until || m.to.hasDisconnected()) {
				Numbers.take(m.to, m.words);
				return true;
			}
			if (now % 5 == 0) {
				Displays.say(m.words, words(m));
				Numbers.changed(m.to, m.words);
			}
			return false;
		});
	}

	/** The marks of one person go, for example for a new one. */
	private void take(UUID by) {
		marks.removeIf(m -> {
			if (!m.by.equals(by)) return false;
			Numbers.take(m.to, m.words);
			return true;
		});
	}

	void end() {
		marks.forEach(m -> Numbers.take(m.to, m.words));
		marks.clear();
		last.clear();
	}

	/** What someone's team pointed out to them, for the tests. */
	List<String> seenBy(UUID id) {
		return marks.stream().filter(m -> m.to.getUUID().equals(id)).map(Mark::text).toList();
	}
}
