package dev.matchpoint;

import dev.matchpoint.Recording.Round;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The last seconds before someone went down, through the eyes of whoever got them. It's a replay for one player: the
 * round goes on for everyone else, and everyone in it is out of that player's sight until it's over.
 */
final class KillCam {
	/** How far back it goes, how much it shows after the hit, and how long it waits for the skins. */
	private static final int BACK = 72, AFTER = 9, WARM = 7, LEAST = 24;

	/** One player's own replay. */
	private final class Cam {
		final UUID whose, by;
		final String name;
		final Recording rec;
		final Round round;
		final int hit;
		final Vec3 place;
		Cast cast;
		ServerLevel level;
		double cursor;
		int heard, ticks;
		boolean rolling;

		Cam(ServerPlayer p, ServerPlayer killer, Recording rec) {
			whose = p.getUUID();
			by = killer.getUUID();
			name = killer.getPlainTextName();
			this.rec = rec;
			round = rec.rounds.getLast();
			hit = rec.length;
			place = p.position();
		}

		ServerPlayer player() {
			return game.server.getPlayerList().getPlayer(whose);
		}

		List<ServerPlayer> watching() {
			ServerPlayer p = player();
			return p == null ? List.of() : List.of(p);
		}
	}

	private final Game game;
	private final Map<UUID, Cam> cams = new HashMap<>();

	KillCam(Game game) {
		this.game = game;
	}

	/** Someone went down. What they get to see is up to how long they have to wait. */
	void died(ServerPlayer p, ServerPlayer killer) {
		if (!game.settings.followKiller || Bots.is(p) || killer == p || killer.level() != p.level()) return;
		Recording rec = game.replays.current();
		if (rec == null || !rec.rounds.getLast().tracks.containsKey(killer.getUUID())) return;
		stop(p.getUUID());
		cams.put(p.getUUID(), new Cam(p, killer, rec));
	}

	/** Whether someone is looking at the past, and what's really there would only be in the way. */
	boolean hides(Entity what, ServerPlayer from) {
		if (cams.isEmpty() || what == from) return false;
		Cam cam = cams.get(from.getUUID());
		return cam != null && cam.rolling;
	}

	boolean watching(UUID who) {
		Cam cam = cams.get(who);
		return cam != null && cam.rolling;
	}

	void tick() {
		if (cams.isEmpty()) return;
		for (Cam cam : List.copyOf(cams.values())) if (!step(cam)) stop(cam.whose);
	}

	/** False when it's over. */
	private boolean step(Cam cam) {
		ServerPlayer p = cam.player();
		if (p == null || game.phase() != Phase.FIGHT || game.replays.playing() || game.replays.current() != cam.rec || cam.rec.rounds.getLast() != cam.round) return false;
		cam.ticks++;
		if (!cam.rolling) {
			// The death screen first. Whoever is back in the game right away wants to play and not to watch.
			if (!p.isSpectator()) return cam.ticks < 100 && (p.isDeadOrDying() || cam.ticks < 5);
			if (p.getCamera() != p) return false;
			if (cam.cast == null) {
				if (cam.rec.length < cam.hit + AFTER - 4) return true;
				return ready(cam, p);
			}
			if (cam.ticks < WARM) return true;
			roll(cam, p);
			return true;
		}
		// Back in the game, or watching someone by now.
		if (!p.isSpectator() || p.getCamera() != p || p.level() != cam.level) return false;
		if (cam.ticks > 8 && p.isShiftKeyDown()) return false;
		double left = cam.hit - cam.cursor, by = left > 7 || left < -1 ? 1 : left > 3 ? 0.6 : 0.4;
		int end = Math.min(cam.hit + AFTER, cam.rec.length - 2), from = (int) cam.cursor;
		if (cam.cursor + by >= end) return false;
		cam.cast.tick();
		cam.cursor += by;
		if ((int) cam.cursor > from) {
			cam.cast.happened((int) cam.cursor, false);
			for (; cam.heard < cam.rec.heard.size() && cam.rec.heardTicks.getInt(cam.heard) <= (int) cam.cursor; cam.heard++) {
				Packet<? super ClientGamePacketListener> packet = cam.rec.heard.get(cam.heard);
				p.connection.send(packet);
			}
		}
		cam.cast.move(cam.cursor);
		follow(cam, p);
		if (cam.ticks % 10 == 1) tell(cam, p);
		return true;
	}

	/** Everyone who was there is made ready high up in the sky, where nobody sees them. */
	private boolean ready(Cam cam, ServerPlayer p) {
		cam.level = p.level();
		Contestant c = game.contestants.get(cam.whose);
		int room = c != null && c.lives > 0 && c.backAt > 0 ? c.backAt - game.clock - WARM - 12 : BACK + AFTER;
		int from = Math.max(cam.round.fightOrStart(), cam.hit - Math.min(BACK, room - AFTER));
		cam.cast = new Cast(cam.rec, cam.level, cam::watching);
		cam.cast.round(cam.round);
		// Only from when whoever did it was last somewhere else, like dead.
		for (int t = cam.hit - 1; t > from; t--) if (cam.cast.where(cam.by, t) == null) from = t + 1;
		if (cam.hit - from < LEAST) return false;
		cam.cursor = from;
		cam.ticks = 0;
		return true;
	}

	private void roll(Cam cam, ServerPlayer p) {
		cam.rolling = true;
		cam.ticks = 0;
		// Everyone who's really there goes out of sight.
		cam.level.getChunkSource().move(p);
		cam.cast.jump(cam.cursor);
		cam.heard = cam.rec.heardAt((int) cam.cursor + 1);
		LivingEntity eyes = cam.cast.doll(cam.by);
		if (eyes != null) p.connection.send(new ClientboundSetCameraPacket(eyes));
		follow(cam, p);
	}

	/** The part of the world around the camera has to come along. */
	private void follow(Cam cam, ServerPlayer p) {
		LivingEntity eyes = cam.cast.doll(cam.by);
		if (eyes == null || !cam.cast.on(cam.by)) return;
		p.absSnapTo(eyes.getX(), eyes.getY() + 1.62, eyes.getZ(), eyes.getYHeadRot(), eyes.getXRot());
		cam.level.getChunkSource().move(p);
	}

	private void tell(Cam cam, ServerPlayer p) {
		game.steady(p, Hud.Line.WATCHING, Component.literal(cam.name).withStyle(ChatFormatting.RED).append(Component.literal("   Sneak to skip").withStyle(ChatFormatting.GRAY)));
	}

	/** Back to how things are now. */
	void stop(UUID who) {
		Cam cam = cams.remove(who);
		ServerPlayer p = cam == null ? null : cam.player();
		if (p == null || cam.cast == null) return;
		boolean rolled = cam.rolling;
		cam.rolling = false;
		if (rolled) {
			p.level().getChunkSource().move(p);
			p.connection.send(new ClientboundSetCameraPacket(p.getCamera()));
		}
		cam.cast.dismiss(p);
		if (!rolled) return;
		// Whoever still waits flies where they fell. Everyone else is where the game put them.
		if (p.isSpectator() && p.getCamera() == p && p.level() == cam.level) p.teleportTo(cam.level, cam.place.x, cam.place.y + 2, cam.place.z, Set.of(), p.getYRot(), 30, true);
		p.level().getChunkSource().move(p);
	}

	void clear() {
		for (UUID who : List.copyOf(cams.keySet())) stop(who);
	}
}
