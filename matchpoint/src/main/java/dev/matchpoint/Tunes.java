package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Short tunes out of note blocks, for the moments that deserve one. Everyone can turn them off for themselves. */
final class Tunes {
	/** One instrument, how loud it is, and its notes from 0 to 24. Less than 0 is a pause. */
	private record Voice(SoundEvent sound, float volume, int[] notes) {
		static Voice of(Holder<SoundEvent> sound, double volume, String notes) {
			return new Voice(sound.value(), (float) volume, java.util.Arrays.stream(notes.strip().split("\\s+")).mapToInt(n -> n.equals("-") ? -1 : Integer.parseInt(n)).toArray());
		}
	}

	enum Tune {
		VICTORY(3, false,
			Voice.of(SoundEvents.NOTE_BLOCK_PLING, 0.8, "7 - 11 14 19 - 14 - 16 - 18 - 19"),
			Voice.of(SoundEvents.NOTE_BLOCK_GUITAR, 0.7, "14 - - - 11 - - - 12 - 9 - 11 - - 14"),
			Voice.of(SoundEvents.NOTE_BLOCK_BELL, 0.6, "- - - - - - - - - - - - 7 - 11 - 14 - 19"),
			Voice.of(SoundEvents.NOTE_BLOCK_BASS, 1, "7 - - - 7 - - - 0 - 2 - 7")),
		DEFEAT(5, false,
			Voice.of(SoundEvents.NOTE_BLOCK_HARP, 0.7, "14 - 10 - 9 - 7"),
			Voice.of(SoundEvents.NOTE_BLOCK_BASS, 0.8, "7 - - - 2 - 7")),
		/** Everyone knows it's nearly over. It goes around until it is. */
		SHOWDOWN(4, true,
			Voice.of(SoundEvents.NOTE_BLOCK_BASS, 0.5, "6 - 6 - 9 - 6 - 6 - 6 - 11 - 9 - 6 - 6 - 9 - 6 - 4 - 4 - 1 - 4 -"),
			Voice.of(SoundEvents.NOTE_BLOCK_BASEDRUM, 0.45, "0 - - - 0 - - - 0 - - - 0 - 0 - 0 - - - 0 - - - 0 - - - 0 0 0 0"),
			Voice.of(SoundEvents.NOTE_BLOCK_HAT, 0.25, "- - 12 - - - 12 - - - 12 - - - 12 12 - - 12 - - - 12 - - - 12 - - - 12 12"),
			Voice.of(SoundEvents.NOTE_BLOCK_BIT, 0.16, "- - - - - - - - 18 - 21 - 18 - 16 - - - - - - - - - 13 - 16 - 13 - - -")),
		/** For whoever wins a whole evening or a tournament. */
		CROWN(4, false,
			Voice.of(SoundEvents.NOTE_BLOCK_PLING, 0.8, "5 - 9 - 12 - 17 - 14 - 17 - 21 - - - 19 - 17 - 16 - 19 - 17 - - - - - - -"),
			Voice.of(SoundEvents.NOTE_BLOCK_CHIME, 0.6, "- - - - 17 - - - - - - - 14 - 17 - - - - - 12 - 16 - 17 - 21 - 24"),
			Voice.of(SoundEvents.NOTE_BLOCK_GUITAR, 0.7, "17 - - - 17 - - - 14 - - - 14 - - - 12 - - - 12 - - - 9 - 12 - 17"),
			Voice.of(SoundEvents.NOTE_BLOCK_BASS, 1, "5 - - - 5 - - - 10 - - - 10 - - - 12 - - - 0 - - - 5 - - - 5"),
			Voice.of(SoundEvents.NOTE_BLOCK_SNARE, 0.4, "12 - - 12 12 - - - 12 - - 12 12 - - - 12 - - 12 12 - 12 12 12 - - - 12"));

		private final int step, steps;
		private final boolean loops;
		private final List<Voice> voices;

		Tune(int step, boolean loops, Voice... voices) {
			this.step = step;
			this.loops = loops;
			this.voices = List.of(voices);
			int longest = 0;
			for (Voice v : voices) longest = Math.max(longest, v.notes.length);
			steps = longest;
		}
	}

	private record Playing(Tune tune, int from) {
	}

	/** Longer than this and it would only get on everyone's nerves. */
	private static final int LONGEST = 900;

	private final Game game;
	private final Map<UUID, Playing> playing = new HashMap<>();

	Tunes(Game game) {
		this.game = game;
	}

	private boolean wants(ServerPlayer p) {
		return !Game.QUIET.contains(p.getUUID()) && game.prefs.on(p.getUUID(), Prefs.Pref.MUSIC);
	}

	/** Whatever played before stops. False when they don't want to hear any. */
	boolean play(ServerPlayer p, Tune tune) {
		if (!wants(p)) return false;
		// In slow motion the notes would crawl, so they wait until that's over.
		playing.put(p.getUUID(), new Playing(tune, game.server.getTickCount() + (game.feel.slowed() ? 9 : 1)));
		return true;
	}

	void playAll(Tune tune) {
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) play(p, tune);
	}

	/** It's getting tight: everyone hears it, once a round. */
	void showdown() {
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (!hears(p, Tune.SHOWDOWN)) play(p, Tune.SHOWDOWN);
	}

	boolean hears(ServerPlayer p, Tune tune) {
		Playing now = playing.get(p.getUUID());
		return now != null && now.tune == tune;
	}

	void tick() {
		if (playing.isEmpty()) return;
		int now = game.server.getTickCount();
		boolean fight = game.phase() == Phase.FIGHT && !game.paused;
		for (Map.Entry<UUID, Playing> e : new ArrayList<>(playing.entrySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(e.getKey());
			Playing song = e.getValue();
			int at = now - song.from;
			if (at < 0) continue;
			int step = at / song.tune.step;
			if (p == null || !wants(p) || song.tune.loops && (!fight || at > LONGEST) || !song.tune.loops && step >= song.tune.steps) {
				playing.remove(e.getKey(), song);
				continue;
			}
			if (at % song.tune.step != 0) continue;
			float loud = game.prefs.shown(p.getUUID(), Prefs.Pref.SOUNDS).equals("Quiet") ? 0.35f : 1;
			for (Voice v : song.tune.voices) {
				int note = v.notes[song.tune.loops ? step % v.notes.length : Math.min(step, v.notes.length - 1)];
				if (note < 0 || !song.tune.loops && step >= v.notes.length) continue;
				p.connection.send(new ClientboundSoundPacket(Holder.direct(v.sound), SoundSource.RECORDS, p.getX(), p.getEyeY(), p.getZ(), v.volume * loud, (float) Math.pow(2, (note - 12) / 12.0), 0));
			}
		}
	}
}
