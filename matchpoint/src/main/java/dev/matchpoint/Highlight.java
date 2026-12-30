package dev.matchpoint;

import dev.matchpoint.Recording.Moment;
import dev.matchpoint.Recording.Round;
import dev.matchpoint.Recording.Track;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** The best moments, in slow motion and from the best side: one after a round, or the best three of a whole match. */
final class Highlight extends Playback {
	/** How long the name stands there before anything moves, and how long the last picture stays. */
	private static final int CARD = 26, LAST = 18;

	/** One show by one player, from a little before to a little after. */
	record Clip(int round, UUID star, List<Moment> moments, String what, int points, int from, int to, String by) {
	}

	private final List<Clip> clips;
	/** After a round, while the map still stands. */
	private final boolean fresh;
	private int index;
	private Lens lens;
	private double side;
	private int shownFor, over;
	private final Set<UUID> enough = new HashSet<>();

	Highlight(Game game, Recording rec, ServerLevel level, List<Clip> clips, boolean fresh) {
		super(game, rec, level);
		this.clips = clips;
		this.fresh = fresh;
	}

	// Finding them

	/** The best show of a round, or null. */
	static Clip best(Recording rec, int index) {
		Round round = rec.rounds.get(index);
		List<Moment> all = round.moments;
		int bestPoints = 0;
		List<Moment> best = List.of();
		for (int i = 0; i < all.size(); i++) {
			// Everything the same player did within a few seconds is one show.
			List<Moment> run = new ArrayList<>();
			Moment first = all.get(i);
			int points = 0;
			for (int k = i; k < all.size(); k++) {
				Moment m = all.get(k);
				if (!m.by().equals(first.by()) || m.tick() - (run.isEmpty() ? first.tick() : run.getLast().tick()) > 120 || m.tick() - first.tick() > 260) continue;
				run.add(m);
				points += m.points() + (run.size() > 1 ? 12 : 0);
			}
			// The one that ended it all.
			if (run.getLast().tick() >= round.end - 40) points += 9;
			if (points < bestPoints) continue;
			bestPoints = points;
			best = run;
		}
		if (best.isEmpty()) return null;
		Track track = round.tracks.get(best.getFirst().by());
		if (track == null) return null;
		int kills = best.size();
		String what = kills == 2 ? "Double kill" : kills == 3 ? "Triple kill" : kills > 3 ? kills + " in a row" : best.getFirst().how();
		if (kills == 1 && what.isEmpty()) what = best.getLast().tick() >= round.end - 40 ? "The winning kill" : "A kill";
		int from = Math.max(Math.max(round.fightOrStart(), track.first), Math.max(best.getFirst().tick() - 55, best.getLast().tick() - 200));
		int to = Math.min(round.end - 1, best.getLast().tick() + 26);
		return to <= from ? null : new Clip(index, best.getFirst().by(), best, what, bestPoints, from, to, null);
	}

	/** How far back a clip goes, and how many of them are shown. */
	private static final int BACK = 170, MOST_CLIPS = 6;

	/** What somebody wanted to see again, or null when it can't be shown. */
	private static Clip marked(Recording rec, int index, Recording.Mark mark) {
		Round round = rec.rounds.get(index);
		Track track = round.tracks.get(mark.star());
		if (track == null) return null;
		int from = Math.max(Math.max(round.fightOrStart(), track.first), mark.tick() - BACK), to = Math.min(round.end - 1, mark.tick() + 8);
		if (to - from < 20) return null;
		List<Moment> all = round.moments.stream().filter(m -> m.by().equals(mark.star()) && m.tick() >= from && m.tick() <= to).toList();
		int kills = all.size();
		// With nothing to slow down for, it just runs until they pressed.
		if (all.isEmpty()) all = List.of(new Moment(to, mark.star(), mark.star(), 0, ""));
		return new Clip(index, mark.star(), all, kills == 0 ? "" : kills == 1 ? all.getFirst().how() : kills + " kills", 0, from, to, mark.name());
	}

	/** What people clipped, then the best show of every round, and of those the best three. The very best comes last. */
	static List<Clip> reel(Recording rec) {
		List<Clip> all = new ArrayList<>();
		for (int i = 0; i < rec.rounds.size(); i++) {
			Clip clip = best(rec, i);
			if (clip != null) all.add(clip);
		}
		all.sort(Comparator.comparingInt((Clip c) -> -c.points));
		List<Clip> best = new ArrayList<>(all.subList(0, Math.min(3, all.size()))).reversed();
		List<Clip> shown = new ArrayList<>();
		for (int i = 0; i < rec.rounds.size(); i++) for (Recording.Mark mark : rec.rounds.get(i).marks) {
			Clip clip = marked(rec, i, mark);
			// Nobody needs to see the same thing twice.
			if (clip == null || shown.stream().anyMatch(c -> same(c, clip)) || best.stream().anyMatch(c -> same(c, clip))) continue;
			shown.add(clip);
		}
		while (shown.size() > MOST_CLIPS) shown.removeFirst();
		shown.addAll(best);
		return shown;
	}

	private static boolean same(Clip a, Clip b) {
		return a.round == b.round && a.star.equals(b.star) && Math.min(a.to, b.to) - Math.max(a.from, b.from) > (b.to - b.from) / 2;
	}

	private Clip clip() {
		return clips.get(index);
	}

	// Showing them

	@Override
	void begin() {
		roundIndex = clip().round;
		if (fresh) {
			beginFromNow(clip().from);
		} else {
			super.begin();
			seek(clip().from);
		}
		lens = new Lens(level, stage);
	}

	/** Which side to look from: over the shoulder of whoever it's about, at whoever goes down. */
	private void sides() {
		Moment last = clip().moments.getLast();
		Vec3 scene = cast.lastPlace(clip().star, last.tick()), victim = cast.lastPlace(last.victim(), last.tick());
		Vec3 way = victim == null || scene == null || victim.distanceToSqr(scene) < 0.2 ? new Vec3(1, 0, 0) : scene.subtract(victim);
		side = Math.atan2(way.z, way.x) + 0.55;
	}

	@Override
	void toView(ServerPlayer player) {
		Vec3 at = cast.lastPlace(clip().star, clip().moments.getLast().tick());
		if (at == null) at = Vec3.atCenterOf(round().center);
		// Out of the picture, but close enough to have everything around it on screen.
		player.teleportTo(level, at.x, at.y + 18, at.z, Set.of(), player.getYRot(), 60, true);
	}

	@Override
	void opened() {
		bar.setVisible(false);
	}

	private boolean playing;

	@Override
	void tick() {
		ticks++;
		if (!started) {
			if (!ready()) return;
			raise();
			return;
		}
		if (!playing) {
			// Everyone's game gets a moment to load the place and the skins.
			Vec3 at = cast.lastPlace(clip().star, clip().from);
			BlockPos where = at == null ? round().center : BlockPos.containing(at);
			boolean ready = watchers().stream().allMatch(p -> p.level() != level || Game.hasChunksAround(p, where, 1));
			stage.flush(watchers());
			if (shownFor++ < 8 || shownFor < 60 && !ready) return;
			start();
			return;
		}
		shownFor++;
		cast.tick();
		if (ticks % 10 == 1) hide();
		if (ticks % 10 == 0 && skipping()) return;
		if (shownFor > CARD && over == 0) {
			play(pace(cursor));
			if (cursor >= clip().to) over = 1;
		}
		look(0.16);
		stage.flush(watchers());
		if (over > 0 && ++over > LAST) next();
	}

	private void start() {
		playing = true;
		shownFor = 0;
		over = 0;
		sides();
		cast.jump(cursor);
		look(1);
		for (ServerPlayer p : watchers()) lens.give(p);
		Clip clip = clip();
		String title = clip.by != null ? "Clip by " + clip.by : clips.size() == 1 ? "Play of the game" : index == clips.size() - 1 ? "The best of the match" : "Number " + (clips.size() - index);
		game.title(Component.literal(title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(rec.nameOf(clip.star)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD).append(Component.literal("  " + clip.what).withStyle(s -> s.withColor(ChatFormatting.YELLOW).withBold(false))), 45);
		game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1.4f);
	}

	/** The next one, or the end. */
	private void next() {
		if (index + 1 >= clips.size()) {
			game.replays.stop();
			return;
		}
		index++;
		if (clip().round != roundIndex) {
			roundIndex = clip().round;
			cast.round(round());
		}
		seek(clip().from);
		playing = false;
		shownFor = 0;
		for (ServerPlayer p : watchers()) toView(p);
	}

	@Override
	void join(ServerPlayer player) {
		super.join(player);
		if (playing) lens.give(player);
	}

	/** The camera goes where this says, whatever someone chose for a replay. */
	@Override
	void aim(double quick) {
	}

	/** Slower and slower towards a hit, almost still when it lands. */
	private double pace(double at) {
		List<Moment> moments = clip().moments;
		for (int i = 0; i < moments.size(); i++) {
			if (moments.get(i).points() == 0) continue;
			double off = at - moments.get(i).tick();
			boolean last = i == moments.size() - 1;
			if (off < -16 || off > 14) continue;
			if (!last) {
				if (off > -8 && off < 5) return 0.45;
				continue;
			}
			return off < -6 ? 0.45 : off < -2 ? 0.25 : off < 3 ? 0.14 : off < 9 ? 0.35 : 0.7;
		}
		return 1.15;
	}

	@Override
	void passed(int t) {
		List<Moment> moments = clip().moments;
		for (int i = 0; i < moments.size(); i++) if (moments.get(i).tick() == t && moments.get(i).points() > 0) hit(moments.get(i), i + 1);
	}

	private void hit(Moment m, int count) {
		Vec3 at = cast.lastPlace(m.victim(), m.tick());
		boolean last = count == clip().moments.size();
		for (ServerPlayer p : watchers()) {
			if (at != null) {
				level.sendParticles(p, ParticleTypes.CRIT, true, true, at.x, at.y + 1.1, at.z, 40, 0.25, 0.35, 0.25, 0.5);
				level.sendParticles(p, ParticleTypes.SWEEP_ATTACK, true, true, at.x, at.y + 1.1, at.z, 1, 0, 0, 0, 0);
			}
			Game.soundFor(p, SoundEvents.PLAYER_ATTACK_CRIT, last ? 0.5f : 0.9f);
			if (last) Game.soundFor(p, SoundEvents.WARDEN_HEARTBEAT, 0.8f);
		}
		if (clip().moments.size() > 1) game.title(Component.empty(), Component.literal(String.valueOf(count)).withStyle(last ? ChatFormatting.GOLD : ChatFormatting.YELLOW, ChatFormatting.BOLD), 14);
	}

	/** Behind whoever it's about, a little to the side, slowly going around. */
	private void look(double quick) {
		Clip clip = clip();
		Vec3 at = cast.lastPlace(clip.star, cursor);
		if (at == null) return;
		Vec3 want = at.add(0, 1.3, 0);
		for (Moment m : clip.moments) {
			double off = Math.abs(cursor - m.tick());
			Vec3 other = off < 24 ? cast.lastPlace(m.victim(), Math.min(cursor, m.tick())) : null;
			if (other != null && other.distanceToSqr(at) < 26 * 26) want = want.lerp(other.add(0, 1.1, 0), 0.4 * (1 - off / 24));
		}
		lens.around = side + (cursor - clip.from) / Math.max(1, clip.to - clip.from) - 0.5;
		lens.look(want, quick);
		send(lens.moved());
	}

	/** Sneak to skip it. Half of everyone is enough. True when it's over. */
	private boolean skipping() {
		Collection<ServerPlayer> all = watchers();
		for (ServerPlayer p : all) if (p.isShiftKeyDown() && shownFor > 10) enough.add(p.getUUID());
		enough.removeIf(id -> all.stream().noneMatch(p -> p.getUUID().equals(id)));
		if (!all.isEmpty() && enough.size() * 2 >= all.size() && !enough.isEmpty()) {
			game.replays.stop();
			return true;
		}
		String title = (clip().by != null ? "Clip by " + clip().by + ": " : clips.size() == 1 ? "Play of the game: " : "Best moments: ") + rec.nameOf(clip().star) + (clip().what.isEmpty() ? "" : ", " + clip().what.toLowerCase(Locale.ROOT));
		for (ServerPlayer p : all) p.sendOverlayMessage(Component.literal(title).withStyle(ChatFormatting.GOLD)
			.append(Component.literal(enough.contains(p.getUUID()) ? "   Skips when half of you sneak (" + enough.size() + " of " + all.size() + ")" : "   Sneak to skip").withStyle(ChatFormatting.GRAY)));
		return false;
	}

	@Override
	void end() {
		for (ServerPlayer p : watchers()) {
			lens.take(p);
			p.sendOverlayMessage(Component.empty());
		}
		close();
		if (!fresh) return;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (game.mayControl(p) && started) p.sendSystemMessage(Component.literal("Want to save that round? ").withStyle(ChatFormatting.GRAY)
			.append(Component.literal("[Save it]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand("/mp savelast")))));
		game.highlightOver();
	}

	/** Shown right after a round, rather than because someone asked for it. */
	boolean fresh() {
		return fresh;
	}
}
