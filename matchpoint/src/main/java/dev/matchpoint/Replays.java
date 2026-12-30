package dev.matchpoint;

import dev.matchpoint.Lens.Kind;
import dev.matchpoint.Lens.View;
import dev.matchpoint.Recording.Actor;
import dev.matchpoint.Recording.Moment;
import dev.matchpoint.Recording.Round;
import dev.matchpoint.Recording.Thing;
import dev.matchpoint.Recording.Track;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Records every match, keeps the ones worth keeping, and shows them again. This is where the rest of the game finds
 * replays: {@link Recording} is what's kept, {@link Playback} shows it. Nobody needs the mod to watch, and the world
 * itself never changes.
 */
public final class Replays {
	/** Seconds to jump with Back and Forward. */
	private static final int JUMP = 10 * 20;
	/** More block changes than this in one match are no longer kept, so the memory can't run out. */
	private static final int MOST_CHANGES = 3_000_000;
	/** And no more moves than this, about ten players for three hours. */
	private static final int MOST_FRAMES = 2_000_000;
	private static final int MOST_THINGS = 4000, MOST_HEARD = 400_000;
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d 'at' h:mm a", Locale.ENGLISH);

	private final Game game;
	/** The match being played, or the last one. */
	private Recording last;
	/** The match before this one, kept until this one has had a fight worth watching. */
	private Recording previous;
	private boolean open;
	private Round round;
	private boolean tooMany;
	private final Set<UUID> hurt = new HashSet<>();
	private final Set<UUID> swung = new HashSet<>();
	/** Everything that flies or lies around at the moment, by its id in the game. */
	private final Map<Integer, Thing> live = new HashMap<>();
	private Playback playing;

	Replays(Game game) {
		this.game = game;
	}

	// Recording

	/** A round begins. The first round of a match starts a new recording, which replaces the last one. */
	void roundStarted(boolean newMatch, ResourceKey<Level> dimension, BlockPos center, String goal, int number) {
		// A round that began in the same moment the last one ended.
		if (open && round != null && round.end < 0) finish();
		if (newMatch || last == null || !open) {
			if (!open && last != null) previous = last;
			last = new Recording();
			last.when = System.currentTimeMillis();
			last.dimension = dimension;
			game.air.keep(last);
			tooMany = false;
			frames = 0;
			open = true;
		}
		live.clear();
		round = new Round();
		round.number = number;
		round.goal = goal;
		round.center = center;
		round.start = last.length;
		last.rounds.add(round);
	}

	/** Someone died in the round being recorded. */
	void knockedOut() {
		if (open && round != null && round.end < 0 && round.fight >= 0) round.knockOuts.add(last.length);
	}

	void moment(UUID by, UUID victim, int points, String how) {
		if (open && round != null && round.end < 0 && round.fight >= 0) round.moments.add(new Moment(last.length, by, victim, points, how));
	}

	/** The most that can be clipped in one round. */
	private static final int CLIPS = 12;

	/** Keeps what just happened for the best moments. Gives back what went wrong, or null. */
	String clip(ServerPlayer p, UUID star) {
		if (!open || round == null || round.end >= 0 || round.fight < 0 || !round.tracks.containsKey(star)) return "There's nothing to clip right now.";
		if (round.marks.size() >= CLIPS) return "This round has " + CLIPS + " clips already.";
		for (Recording.Mark m : round.marks) if (m.by().equals(p.getUUID()) && last.length - m.tick() < 100) return "You just clipped that.";
		round.marks.add(new Recording.Mark(last.length, p.getUUID(), p.getPlainTextName(), star));
		return null;
	}

	/** The map was built somewhere else than where the round began, so the replay starts there. */
	void arenaAt(BlockPos center) {
		if (open && round != null && round.end < 0) round.center = center;
	}

	/** Whether block changes matter now, for a recording or for whoever watches one. */
	public boolean recording() {
		return open || playing != null;
	}

	/** What's being written down right now, or null. */
	Recording current() {
		return open && round != null && round.end < 0 && !tooMany ? last : null;
	}

	/** Every block change, from the world itself. */
	public void onBlock(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
		if (playing != null && playing.level == level) playing.stage.disturbed(pos);
		if (!open || tooMany || level.dimension() != last.dimension) return;
		if (last.changeStates.size() >= MOST_CHANGES) {
			tooMany = true;
			Matchpoint.LOGGER.warn("Matchpoint replay: too many block changes, the rest of this match is kept without them");
			return;
		}
		long key = pos.asLong();
		last.baseline.putIfAbsent(key, old);
		last.changeTicks.add(last.length);
		last.changePositions.add(key);
		last.changeStates.add(now);
		last.changeBefore.add(old);
	}

	private boolean listening(ResourceKey<Level> where) {
		return open && playing == null && round != null && round.end < 0 && round.fight >= 0 && where == last.dimension && last.heard.size() < MOST_HEARD;
	}

	/** Every sound and every cracked block the game tells anyone about. */
	public void onHeard(ResourceKey<Level> where, Packet<?> packet) {
		if (!listening(where)) return;
		if (packet instanceof ClientboundSoundPacket sound) {
			if (near(sound.getX(), sound.getZ())) heard(sound);
		} else if (packet instanceof ClientboundLevelEventPacket event) {
			if (near(event.getPos().getX(), event.getPos().getZ())) heard(event);
		} else if (packet instanceof ClientboundSoundEntityPacket sound) {
			ServerLevel level = game.server.getLevel(where);
			Entity from = level == null ? null : level.getEntity(sound.getId());
			if (from != null && near(from.getX(), from.getZ())) heard(new ClientboundSoundPacket(sound.getSound(), sound.getSource(), from.getX(), from.getY(), from.getZ(), sound.getVolume(), sound.getPitch(), sound.getSeed()));
		}
	}

	/** An explosion is sent to everyone in its own way, so it's written down as what it looks and sounds like. */
	public void onExplosion(ServerLevel level, double x, double y, double z, float power) {
		if (!listening(level.dimension()) || !near(x, z)) return;
		onFlash(level, x, y, z, power);
		heard(new ClientboundSoundPacket(SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, x, y, z, 4, 0.9f, 0));
	}

	/** One without its sound. */
	void onFlash(ServerLevel level, double x, double y, double z, float power) {
		if (listening(level.dimension()) && near(x, z)) heard(new ClientboundLevelParticlesPacket(power >= 2 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, true, true, x, y, z, 0, 0, 0, 1, 1));
	}

	private boolean near(double x, double z) {
		return Math.abs(x - round.center.getX()) < 160 && Math.abs(z - round.center.getZ()) < 160;
	}

	private void heard(Packet<? super ClientGamePacketListener> packet) {
		last.heardTicks.add(last.length);
		last.heard.add(packet);
	}

	public void onSwing(ServerPlayer player) {
		if (round != null && round.end < 0) swung.add(player.getUUID());
	}

	public void onHurt(ServerPlayer player) {
		if (round != null && round.end < 0) hurt.add(player.getUUID());
	}

	/** Called every tick, before anything else in the game. */
	void tick(boolean running, boolean fighting, boolean matchOver, boolean paused, Set<UUID> playing) {
		if (this.playing != null) {
			this.playing.tick();
			return;
		}
		if (!open) return;
		// Nobody wants to watch a pause.
		if (running && paused) {
			hurt.clear();
			swung.clear();
			return;
		}
		if (round != null && round.end < 0) {
			if (!running) {
				finish();
			} else {
				if (fighting && round.fight < 0) {
					round.fight = last.length;
					more();
				}
				for (UUID id : playing) {
					ServerPlayer player = game.server.getPlayerList().getPlayer(id);
					if (player != null && !round.tracks.containsKey(id)) start(player);
				}
				for (Map.Entry<UUID, Track> e : round.tracks.entrySet()) frame(e.getValue(), game.server.getPlayerList().getPlayer(e.getKey()));
				things();
			}
		}
		hurt.clear();
		swung.clear();
		last.length++;
		if (matchOver && (round == null || round.end >= 0)) over();
	}

	private void finish() {
		round.end = last.length;
		for (Thing thing : live.values()) thing.end = last.length;
		live.clear();
	}

	/** The match is over. */
	private void over() {
		open = false;
		// A match that was stopped before anyone fought isn't worth keeping, and it doesn't replace the
		// last real one either.
		last.rounds.removeIf(r -> r.fight < 0 || r.end - r.fight < 20);
		if (last.rounds.isEmpty()) {
			last = previous;
			previous = null;
			return;
		}
		previous = null;
		// Only the owner can show it, so only the owner hears about it.
		boolean best = !Highlight.reel(last).isEmpty();
		int clips = last.rounds.stream().mapToInt(r -> r.marks.size()).sum();
		Component offer = Component.literal("The match was recorded" + (clips == 0 ? ". " : clips == 1 ? ", with 1 clip. " : ", with " + clips + " clips. ")).withStyle(ChatFormatting.GRAY)
			.append(link("[Watch it again]", "/replay watch", "Everyone watches it"))
			.append(best ? Component.literal("  ").append(link("[Best moments]", "/replay best", "The best kills, in slow motion")) : Component.empty());
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) if (game.mayControl(p)) p.sendSystemMessage(offer);
	}

	private static Component link(String text, String command, String about) {
		return Component.literal(text).withStyle(st -> st.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(command))).withStyle(st -> Hints.hover(st, about));
	}

	private void start(ServerPlayer player) {
		Track track = new Track();
		track.first = last.length;
		round.tracks.put(player.getUUID(), track);
		last.actors.computeIfAbsent(player.getUUID(), id -> new Actor(id, player.getPlainTextName(), profile(player)));
	}

	/** The skin, written the way an item would write it, which is the same way a mannequin reads it. */
	static Tag profile(ServerPlayer player) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
		var ops = player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Tag item = ItemStack.CODEC.encodeStart(ops, head).result().orElse(null);
		if (item instanceof CompoundTag tag && tag.getCompoundOrEmpty("components").get("minecraft:profile") instanceof Tag profile) return profile;
		CompoundTag name = new CompoundTag();
		name.putString("name", player.getPlainTextName());
		return name;
	}

	private int frames;

	private boolean room() {
		if (++frames <= MOST_FRAMES) return true;
		if (frames == MOST_FRAMES + 1) Matchpoint.LOGGER.warn("Matchpoint replay: the match is too long to keep every move, the rest isn't recorded");
		return false;
	}

	private static int fine(double at) {
		return (int) Math.round(at * Recording.FINE);
	}

	private void frame(Track track, ServerPlayer player) {
		if (!room()) return;
		boolean there = player != null && player.isAlive() && !player.isSpectator() && player.level().dimension() == last.dimension;
		if (!there) {
			for (int i = 0; i < Recording.FRAME; i++) track.frames.add(0);
			return;
		}
		int flags = Recording.PRESENT;
		if (player.isShiftKeyDown()) flags |= Recording.CROUCH;
		if (player.isVisuallySwimming()) flags |= Recording.SWIM;
		if (player.isFallFlying()) flags |= Recording.GLIDE;
		if (player.isSleeping()) flags |= Recording.SLEEP;
		if (player.isInvisible()) flags |= Recording.UNSEEN;
		if (player.isCurrentlyGlowing()) flags |= Recording.GLOW;
		if (player.isOnFire()) flags |= Recording.BURN;
		if (player.onGround()) flags |= Recording.GROUND;
		if (player.isAutoSpinAttack()) flags |= Recording.SPIN;
		if (player.isUsingItem()) flags |= Recording.USE | (player.getUsedItemHand() == InteractionHand.OFF_HAND ? Recording.USE_OFF : 0);
		if (swung.contains(player.getUUID())) flags |= Recording.SWING;
		if (hurt.contains(player.getUUID())) flags |= Recording.HURT;
		// Half hearts, and one more, so that nothing at all means nobody wrote it down.
		flags |= Math.clamp((long) Math.ceil(player.getHealth() + player.getAbsorptionAmount()), 0, 30_000) + 1 << 16;
		track.frames.add(fine(player.getX()));
		track.frames.add(fine(player.getY()));
		track.frames.add(fine(player.getZ()));
		track.frames.add(Math.round(player.getYRot() * 100));
		track.frames.add(Math.round(player.getXRot() * 100));
		track.frames.add(Math.round(player.getYHeadRot() * 100));
		track.frames.add(flags);
		if (track.color < 0) {
			int color = player.getTeamColor() & 0xFFFFFF;
			if (color != 0xFFFFFF) track.color = color;
		}
		int size = (int) Math.round(player.getAttributeValue(Attributes.SCALE) * 1000);
		if (size != track.lastSize) {
			track.lastSize = size;
			track.sizes.add(last.length);
			track.sizes.add(size);
		}
		for (int s = 0; s < Recording.SLOTS.length; s++) {
			ItemStack now = player.getItemBySlot(Recording.SLOTS[s]);
			// A sword that wears down is the same sword. Only a different item or amount is a change.
			if (track.last[s] != null && ItemStack.isSameItem(track.last[s], now) && track.last[s].getCount() == now.getCount()) continue;
			track.last[s] = now.copy();
			track.gearTicks.add(last.length);
			track.gearSlots.add(s);
			track.gearItems.add(now.copy());
		}
	}

	/** Everything else that moves: arrows, dropped items, TNT, monsters, signs in the air. */
	private void things() {
		ServerLevel level = game.server.getLevel(last.dimension);
		if (level == null) return;
		AABB box = AABB.ofSize(Vec3.atCenterOf(round.center), 260, 260, 260);
		Set<Integer> seen = new HashSet<>();
		for (Entity e : level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !e.isRemoved() && e.shouldBeSaved())) {
			Thing thing = live.get(e.getId());
			if (thing == null) {
				if (round.things.size() >= MOST_THINGS) continue;
				thing = thing(e, level);
				if (thing == null) continue;
				round.things.add(thing);
				live.put(e.getId(), thing);
			}
			seen.add(e.getId());
			write(thing, e);
		}
		live.entrySet().removeIf(e -> {
			if (seen.contains(e.getKey())) return false;
			e.getValue().end = last.length;
			return true;
		});
	}

	private Thing thing(Entity e, ServerLevel level) {
		CompoundTag tag;
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(e.problemPath(), Matchpoint.LOGGER)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, level.registryAccess());
			if (!e.save(out)) return null;
			tag = out.buildResult();
		}
		// It's only a picture of it: it stands where it's put, does nothing by itself and is nobody's.
		for (String gone : List.of("UUID", "Passengers", "Motion", "Owner", "leash", "Brain", "Fire", "HurtTime", "DeathTime", "AngryAt", "anger_end_time")) tag.remove(gone);
		tag.putBoolean("NoGravity", true);
		tag.putBoolean("Silent", true);
		tag.putBoolean("NoAI", true);
		if (e instanceof AbstractArrow) tag.putBoolean("inGround", true);
		Thing thing = new Thing();
		thing.first = last.length;
		thing.tag = tag;
		thing.data = e instanceof FallingBlockEntity block ? Block.getId(block.getBlockState()) : e instanceof PrimedTnt tnt ? tnt.getFuse() : 0;
		return thing;
	}

	private void write(Thing thing, Entity e) {
		int flags = Recording.PRESENT;
		if (e.isOnFire()) flags |= Recording.BURN;
		if (e.onGround()) flags |= Recording.GROUND;
		if (e instanceof LivingEntity living) {
			if (living.hurtTime > 0 && living.hurtTime == living.hurtDuration) flags |= Recording.HURT;
		}
		int[] now = {last.length, fine(e.getX()), fine(e.getY()), fine(e.getZ()), Math.round(e.getYRot() * 100), Math.round(e.getXRot() * 100), flags};
		int was = thing.moves.size() - Thing.MOVE;
		boolean same = was >= 0;
		for (int i = 1; i < Thing.MOVE && same; i++) same = thing.moves.getInt(was + i) == now[i];
		if (same || !room()) return;
		for (int n : now) thing.moves.add(n);
	}

	/** What the signs of the map say and whose heads stand there, once it's all built. */
	private void more() {
		ServerLevel level = game.server.getLevel(last.dimension);
		if (level == null) return;
		int cx = round.center.getX() >> 4, cz = round.center.getZ() >> 4;
		for (int x = cx - 8; x <= cx + 8; x++) for (int z = cz - 8; z <= cz + 8; z++) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk == null) continue;
			for (Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
				long key = e.getKey().asLong();
				if (last.baseline.containsKey(key) && !last.extras.containsKey(key)) last.extras.put(key, e.getValue().saveWithFullMetadata(level.registryAccess()));
			}
		}
	}

	// Asking

	public boolean playing() {
		return playing != null && !highlighting();
	}

	/** Whether everyone is looking at the play of the game. */
	boolean highlighting() {
		return playing instanceof Highlight h && h.fresh();
	}

	boolean hasLast() {
		return last != null && !open;
	}

	/** One line about the last match. */
	String about() {
		if (last == null) return "No replay yet. Your last match is saved here after you play.";
		if (open) return "This match is being recorded. You can watch it after.";
		return describe(last);
	}

	private static String describe(Recording r) {
		int s = r.seconds();
		return (r.rounds.size() == 1 ? "1 round" : r.rounds.size() + " rounds") + ", " + s / 60 + " min " + s % 60 + " s, " + when(r);
	}

	private static String when(Recording r) {
		return WHEN.format(Instant.ofEpochMilli(r.when).atZone(ZoneId.systemDefault()));
	}

	/** The game is about to give someone a part of the world. True when they got the one from the replay instead. */
	public boolean instead(ServerPlayer player, LevelChunk chunk) {
		return playing != null && chunk.getLevel() == playing.level && playing.viewers.containsKey(player.getUUID()) && playing.stage.instead(player, chunk);
	}

	// Watching

	/** Starts the last match from its first round, or tells the owner why not. */
	String watchLast() {
		if (last == null) return "There's no match to watch yet.";
		if (open || game.matchHappening()) return "You can watch it after the match.";
		return watch(last, false);
	}

	private String watch(Recording recording, boolean best) {
		if (game.matchHappening()) return "You can watch it after the match.";
		skipHighlight();
		if (playing != null) stop();
		ServerLevel level = game.server.getLevel(recording.dimension);
		if (level == null) return "That world is gone.";
		List<Highlight.Clip> clips = best ? Highlight.reel(recording) : List.of();
		if (best && clips.isEmpty()) return "There are no kills in this replay.";
		game.owner().stopWatching();
		playing = best ? new Highlight(game, recording, level, clips, false) : new Playback(game, recording, level);
		playing.begin();
		return null;
	}

	/** The best three of the match that plays, or else of the last one. */
	private String best() {
		if (playing()) return watch(playing.rec, true);
		if (last == null) return "There's no match to watch yet.";
		if (open || game.matchHappening()) return "You can watch it after the match.";
		return watch(last, true);
	}

	/** What the best moments of the last match are, in words. */
	List<String> reel() {
		return last == null ? List.of() : Highlight.reel(last).stream().map(c -> (c.by() == null ? c.what() : "Clip by " + c.by()) + ": " + last.nameOf(c.star())).toList();
	}

	/** Puts everyone back the way they were. */
	public void stop() {
		if (playing == null) return;
		Playback p = playing;
		playing = null;
		p.end();
	}

	void onJoin(ServerPlayer player) {
		if (playing != null) playing.join(player);
	}

	void onLeave(ServerPlayer player) {
		if (playing != null) playing.leave(player);
	}

	// The play of the game

	/** Whether there's anything to show once the round is over. */
	boolean worthShowing() {
		return round != null && !round.moments.isEmpty() && last != null && last.length - round.fight >= 100;
	}

	/** Whose moment that was and what they did, once the round is over. Null when nothing stood out. */
	String[] bestMoment() {
		if (last == null || last.rounds.isEmpty() || last.rounds.getLast().end < 0 || last.rounds.getLast().moments.isEmpty()) return null;
		Highlight.Clip clip = Highlight.best(last, last.rounds.size() - 1);
		if (clip == null) return null;
		Contestant star = game.contestants.get(clip.star());
		return star == null ? null : new String[] {star.name, clip.what()};
	}

	/** Shows everyone the best moment of the round, in slow motion. Gives back whether there is one. */
	boolean showHighlight() {
		if (playing != null || last == null || round == null || round.end < 0 || last.rounds.isEmpty() || last.rounds.getLast() != round) return false;
		Highlight.Clip clip = Highlight.best(last, last.rounds.size() - 1);
		ServerLevel level = game.server.getLevel(last.dimension);
		if (clip == null || level == null) return false;
		shownRound = last.rounds.size() - 1;
		playing = new Highlight(game, last, level, List.of(clip), true);
		playing.begin();
		return true;
	}

	/** Something more important comes up. */
	void skipHighlight() {
		if (highlighting()) stop();
	}

	private int shownRound = -1;

	/** Keeps the round everyone just saw the best of. */
	String saveShown(ServerPlayer owner) {
		if (last == null || shownRound < 0 || shownRound >= last.rounds.size() || last.rounds.get(shownRound).end < 0) return "There's no round to save.";
		return save(last, shownRound, owner);
	}

	// The buttons

	/** What a click on the replay controls does. Only the owner gets here. */
	void click(ServerPlayer owner, String[] parts) {
		String what = parts.length > 1 ? parts[1] : "";
		String said = press(owner, what, parts.length > 2 ? parts[2] : "");
		if (said != null) owner.sendSystemMessage(Component.literal(said).withStyle(said.startsWith("Saved") ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
	}

	/** For /replay and what comes after it. */
	String command(ServerPlayer owner, String text) {
		String[] words = text.strip().toLowerCase(Locale.ROOT).split("\\s+", 2);
		if (words[0].isEmpty()) {
			open(owner, null);
			return null;
		}
		if (!Set.of("watch", "best", "again", "stop", "pause", "slower", "faster", "back", "forward", "nextko", "lastko", "saveround", "savematch").contains(words[0])) return "Try /replay watch, best, pause, slower, faster, back, forward or stop.";
		return press(owner, words[0], "");
	}

	private String press(ServerPlayer owner, String what, String with) {
		switch (what) {
			case "watch" -> {
				return watchLast();
			}
			case "best" -> {
				return best();
			}
			case "savematch" -> {
				Recording from = playing() ? playing.rec : last;
				return from == null || open && !playing() ? "There's nothing to save yet." : save(from, -1, owner);
			}
			case "open", "openbest" -> {
				Recording saved = load(with);
				return saved == null ? "That replay is broken." : watch(saved, what.equals("openbest"));
			}
			case "saved" -> {
				savedPage(owner);
				return null;
			}
			case "delete" -> {
				delete(with);
				return null;
			}
			case "stop" -> {
				if (playing()) stop();
				return null;
			}
			case "", "menu" -> {
				open(owner, null);
				return null;
			}
			default -> {
			}
		}
		if (!playing() || playing instanceof Highlight) return playing == null ? "No replay is on. Type /replay to pick one." : null;
		Playback p = playing;
		if (!p.started) return null;
		Round r = p.round();
		int now = (int) p.cursor;
		switch (what) {
			case "pause" -> {
				if (p.paused && p.cursor >= r.end - 1) p.seek(r.watchFrom());
				p.paused = !p.paused;
			}
			case "slower" -> p.speed = Math.max(0, p.speed - 1);
			case "faster" -> p.speed = Math.min(Playback.SPEEDS.length - 1, p.speed + 1);
			case "normal" -> p.speed = Playback.NORMAL;
			case "back" -> p.seek(now - JUMP);
			case "back30" -> p.seek(now - JUMP * 3);
			case "back5" -> p.seek(now - JUMP / 2);
			case "forward5" -> p.seek(now + JUMP / 2);
			case "forward30" -> p.seek(now + JUMP * 3);
			case "forward" -> p.seek(now + JUMP);
			// To any moment, counted from the start of the round.
			case "to" -> p.seek(r.start + Menus.number(with));
			case "step" -> {
				p.paused = true;
				p.seek(now + 1);
			}
			case "stepback" -> {
				p.paused = true;
				p.seek(now - 1);
			}
			case "fight" -> p.seek(r.fightOrStart());
			case "lastko" -> {
				// The one before the one just shown, so pressing it again keeps going back.
				int ko = r.knockOutBefore(now + 50);
				if (ko >= 0) p.seek(ko - 60);
			}
			case "nextko" -> {
				// A few seconds before it, so you see it coming.
				int ko = r.knockOutAfter(now + 70);
				if (ko >= 0) p.seek(ko - 60);
			}
			case "restart" -> p.seek(r.start);
			case "again" -> p.goToRound(0, false);
			case "round" -> p.goToRound(Menus.number(with), false);
			case "hearts" -> p.cast.hearts = !p.cast.hearts;
			case "saveround" -> {
				return save(p.rec, p.roundIndex, owner);
			}
			default -> {
				return null;
			}
		}
		// Everyone sees the new speed or place at once, not a moment later.
		if (playing == p) p.tell();
		return null;
	}

	/** Everyone chooses their own camera. */
	String look(ServerPlayer p, String how) {
		if (playing == null || !playing.started || playing instanceof Highlight) return "There's nobody to look at right now.";
		String[] words = how.strip().split("[ :]", 2);
		Kind kind = switch (words[0].toLowerCase(Locale.ROOT)) {
			case "free" -> Kind.FREE;
			case "director", "auto" -> Kind.DIRECTOR;
			case "eyes" -> Kind.EYES;
			default -> Kind.FOLLOW;
		};
		if (kind == Kind.FREE || kind == Kind.DIRECTOR) {
			playing.view(p, new View(kind, null));
			return null;
		}
		String who = words[0].equals("follow") || words[0].equals("eyes") ? words.length > 1 ? words[1] : "" : how.strip();
		for (UUID id : playing.round().tracks.keySet()) {
			if (!id.toString().equals(who) && !playing.rec.nameOf(id).equalsIgnoreCase(who)) continue;
			if (!playing.cast.on(id)) return playing.rec.nameOf(id) + " isn't there right now.";
			playing.view(p, new View(kind, id));
			return null;
		}
		return "Nobody called " + who + " is in this round.";
	}

	/** The next player to follow, or through whose eyes to look. */
	String lookNext(ServerPlayer p) {
		if (playing == null || !playing.started || playing instanceof Highlight) return null;
		List<UUID> here = playing.cast.here();
		if (here.isEmpty()) return "Nobody is there right now.";
		View now = playing.viewOf(p);
		UUID next = here.get((here.indexOf(now.whom()) + 1) % here.size());
		playing.view(p, new View(now.kind() == Kind.EYES ? Kind.EYES : Kind.FOLLOW, next));
		return null;
	}

	// The pages, for everyone without the mod

	/** The controls while something plays, or what there is to watch. */
	void open(ServerPlayer owner, String message) {
		if (message != null) owner.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.YELLOW));
		if (playing()) controls(owner, true);
		else shelf(owner);
	}

	private static List<Component> gray(String text) {
		return Chest.wrap(text, ChatFormatting.GRAY);
	}

	private static Component name(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color, ChatFormatting.BOLD);
	}

	private void press(ServerPlayer p, String what) {
		click(p, ("replay:" + what).split(":"));
	}

	private void shelf(ServerPlayer owner) {
		Menus.close(owner);
		Chest.open(owner, "Replays", page -> {
			// It began in the meantime, so this becomes its controls.
			if (playing()) {
				controls(owner, true);
				return;
			}
			boolean ready = hasLast() && !game.matchHappening();
			page.put(4, Chest.picture("spyglass", name("The last match", ChatFormatting.AQUA), gray(about())), (Chest.Click) null);
			if (ready) {
				page.put(20, Chest.picture("lime_concrete", name("Watch it", ChatFormatting.GREEN), gray("Everyone watches it")), () -> {
					owner.closeContainer();
					press(owner, "watch");
				});
				page.put(22, Chest.shining(Chest.picture("nether_star", name("Best moments", ChatFormatting.GOLD), gray("The best kills, in slow motion"))), () -> {
					owner.closeContainer();
					press(owner, "best");
				});
				page.put(24, Chest.picture("writable_book", name("Save it", ChatFormatting.WHITE), List.of()), () -> press(owner, "savematch"));
			}
			int saved = files().size();
			page.put(40, Chest.picture("bookshelf", name("Saved replays: " + saved, ChatFormatting.WHITE), List.of()), () -> savedPage(owner));
			page.line(5, "light_blue");
		});
	}

	private void savedPage(ServerPlayer owner) {
		Menus.close(owner);
		String[] sure = {""};
		Chest.open(owner, "Saved replays", page -> {
			if (playing()) {
				controls(owner, true);
				return;
			}
			List<Path> files = files();
			boolean may = !game.matchHappening();
			if (files.isEmpty()) page.put(22, Chest.picture("barrier", Chest.text("Nothing saved yet", ChatFormatting.WHITE), List.of()), (Chest.Click) null);
			for (int i = 0; i < Math.min(files.size(), 45); i++) {
				String id = id(files.get(i));
				boolean asked = sure[0].equals(id);
				List<Component> about = new ArrayList<>(List.of(Chest.text("Right-click for its best moments", ChatFormatting.GRAY)));
				about.add(Chest.text(asked ? "Shift-click again to delete it" : "Shift-click to delete it", asked ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
				page.put(i, Chest.picture(asked ? "red_concrete" : id.endsWith("round") ? "map" : "filled_map", Chest.text(nameOf(files.get(i)), ChatFormatting.AQUA), about), (right, shift) -> {
					if (shift) {
						if (asked) delete(id);
						sure[0] = asked ? "" : id;
						return;
					}
					sure[0] = "";
					if (!may) return;
					owner.closeContainer();
					press(owner, (right ? "openbest:" : "open:") + id);
				});
			}
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> shelf(owner));
		});
	}

	/** The time line, the buttons and the cameras, all on one page. Everyone but the owner only gets the cameras. */
	void controls(ServerPlayer p, boolean owner) {
		Menus.close(p);
		Chest.open(p, owner ? "Replay" : "Choose your camera", page -> {
			if (!playing() || playing instanceof Highlight || !playing.started) {
				page.put(22, Chest.picture("clock", Chest.text(playing == null ? "Nothing is playing" : "One moment", ChatFormatting.WHITE), List.of()), (Chest.Click) null);
				if (playing != null && owner) page.put(53, Chest.picture("red_concrete", name("Stop", ChatFormatting.RED), List.of()), () -> {
					p.closeContainer();
					press(p, "stop");
				});
				return;
			}
			Playback play = playing;
			Round r = play.round();
			if (owner) timeline(p, page, play, r);
			cameras(p, page, play, owner ? 36 : 18);
			if (!owner) return;
			page.put(27, Chest.picture("nether_star", name("Best moments", ChatFormatting.GOLD), gray("The best kills, in slow motion")), () -> {
				p.closeContainer();
				press(p, "best");
			});
			page.put(28, Chest.picture("writable_book", name("Save this round", ChatFormatting.WHITE), List.of()), () -> press(p, "saveround"));
			if (play.rec.rounds.size() > 1 && play.rec.name.isEmpty()) page.put(29, Chest.picture("bookshelf", name("Save the match", ChatFormatting.WHITE), List.of()), () -> press(p, "savematch"));
			page.put(30, Chest.picture(play.cast.hearts ? "red_dye" : "gray_dye", name("Hearts next to names: " + (play.cast.hearts ? "On" : "Off"), ChatFormatting.WHITE), List.of()), () -> press(p, "hearts"));
			// With one round there's nothing to switch to.
			for (int i = 0; i < Math.min(4, play.rec.rounds.size()) && play.rec.rounds.size() > 1; i++) {
				int from = Math.clamp(play.roundIndex - 1, 0, Math.max(0, play.rec.rounds.size() - 4)), index = from + i;
				Round other = play.rec.rounds.get(index);
				ItemStack paper = Chest.picture("paper", name("Round " + other.number, index == play.roundIndex ? ChatFormatting.GREEN : ChatFormatting.AQUA), gray(other.goal));
				page.put(31 + i, index == play.roundIndex ? Chest.shining(paper) : paper, () -> press(p, "round:" + index));
			}
			page.put(35, Chest.picture("red_concrete", name("Stop", ChatFormatting.RED), List.of()), () -> {
				p.closeContainer();
				press(p, "stop");
			});
		});
	}

	/** Eighteen parts of the round to click, with a skull where someone went down, and the buttons under it. */
	private void timeline(ServerPlayer p, Chest page, Playback play, Round r) {
		int length = Math.max(1, r.end - 1 - r.start), at = (int) play.cursor - r.start;
		for (int i = 0; i < 18; i++) {
			int from = length * i / 18, to = length * (i + 1) / 18;
			int down = r.knockOutsBetween(r.start + from, r.start + to);
			boolean here = at >= from && at < to || i == 17 && at >= to;
			String icon = down > 0 ? "skeleton_skull" : here ? "white_stained_glass_pane" : at >= to ? "light_blue_stained_glass_pane" : "gray_stained_glass_pane";
			List<Component> about = new ArrayList<>();
			if (down > 0) about.add(Chest.text(down == 1 ? "1 kill" : down + " kills", ChatFormatting.RED));
			if (r.fight - r.start >= from && r.fight - r.start < to) about.add(Chest.text("The fight begins", ChatFormatting.GOLD));
			ItemStack part = Chest.picture(icon, Component.literal(Playback.clock(from / 20) + " to " + Playback.clock(to / 20)).withStyle(here ? ChatFormatting.GREEN : ChatFormatting.AQUA), about);
			page.put(i, here ? Chest.shining(part) : part, () -> press(p, "to:" + from));
		}
		page.put(18, Chest.picture("skeleton_skull", name("Last kill", ChatFormatting.WHITE), List.of()), () -> press(p, "lastko"));
		page.put(19, Chest.picture("arrow", name("Back 10 s", ChatFormatting.WHITE), List.of(Chest.text("Right-click: 30 s", ChatFormatting.DARK_GRAY))), (right, shift) -> press(p, right ? "back30" : "back"));
		page.put(20, Chest.picture("turtle_helmet", name("Slower", ChatFormatting.WHITE), gray("Now: " + play.speedText())), () -> press(p, "slower"));
		page.put(21, Chest.picture("feather", name("1 step back", ChatFormatting.WHITE), List.of()), () -> press(p, "stepback"));
		page.put(22, Chest.picture(play.paused ? "lime_concrete" : "yellow_concrete", name(play.paused ? "Play" : "Pause", ChatFormatting.GREEN), List.of(play.status())), () -> press(p, "pause"));
		page.put(23, Chest.picture("feather", name("1 step forward", ChatFormatting.WHITE), List.of()), () -> press(p, "step"));
		page.put(24, Chest.picture("sugar", name("Faster", ChatFormatting.WHITE), gray("Now: " + play.speedText())), () -> press(p, "faster"));
		page.put(25, Chest.picture("arrow", name("Forward 10 s", ChatFormatting.WHITE), List.of(Chest.text("Right-click: 30 s", ChatFormatting.DARK_GRAY))), (right, shift) -> press(p, right ? "forward30" : "forward"));
		page.put(26, Chest.picture("skeleton_skull", name("Next kill", ChatFormatting.WHITE), List.of()), () -> press(p, "nextko"));
	}

	private void cameras(ServerPlayer p, Chest page, Playback play, int from) {
		View now = play.viewOf(p);
		page.put(from, camera("elytra", Kind.FREE, now), () -> play.view(p, View.FREE));
		page.put(from + 1, camera("spyglass", Kind.DIRECTOR, now), () -> play.view(p, new View(Kind.DIRECTOR, null)));
		int i = from + 2;
		for (UUID id : play.round().tracks.keySet()) {
			if (i >= 54) break;
			boolean here = play.cast.on(id), chosen = id.equals(now.whom());
			ItemStack head = new ItemStack(Items.PLAYER_HEAD);
			ServerPlayer online = game.server.getPlayerList().getPlayer(id);
			if (online != null) head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(online.getGameProfile()));
			ItemStack picture = Chest.picture(head, name(play.rec.nameOf(id), chosen ? ChatFormatting.GREEN : here ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY), here
				? gray("Right-click to see through their eyes") : gray("Not there right now"));
			page.put(i++, chosen ? Chest.shining(picture) : picture, (right, shift) -> {
				String problem = look(p, (right ? "eyes:" : "follow:") + id);
				if (problem != null) p.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			});
		}
	}

	private static ItemStack camera(String icon, Kind kind, View now) {
		ItemStack picture = Chest.picture(icon, name(kind.label, now.kind() == kind ? ChatFormatting.GREEN : ChatFormatting.AQUA), gray(kind.about));
		return now.kind() == kind ? Chest.shining(picture) : picture;
	}

	// Keeping

	private Path folder() {
		return game.server.getWorldPath(LevelResource.ROOT).resolve("matchpoint-replays");
	}

	private List<Path> files() {
		try (Stream<Path> list = Files.exists(folder()) ? Files.list(folder()) : Stream.empty()) {
			return list.filter(f -> f.getFileName().toString().endsWith(".dat")).sorted(Comparator.comparing(Path::getFileName).reversed()).toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static String id(Path file) {
		String name = file.getFileName().toString();
		return name.substring(0, name.length() - 4);
	}

	private final Map<String, String> names = new HashMap<>();

	private String nameOf(Path file) {
		return names.computeIfAbsent(id(file), id -> {
			try {
				Path name = folder().resolve(id + ".name");
				if (Files.exists(name)) return Files.readString(name);
				return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getStringOr("name", id);
			} catch (IOException e) {
				return id;
			}
		});
	}

	private void delete(String id) {
		if (!id.matches("[a-z0-9-]+")) return;
		try {
			Files.deleteIfExists(folder().resolve(id + ".dat"));
			Files.deleteIfExists(folder().resolve(id + ".name"));
			names.remove(id);
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not delete replay {}", id, e);
		}
	}

	/** Keeps one round, or the whole match with -1, for good. */
	private String save(Recording from, int index, ServerPlayer owner) {
		Recording kept = from.part(index);
		if (index >= 0) kept.name = "Round " + from.rounds.get(index).number + " (" + from.rounds.get(index).goal + "), " + when(from);
		else kept.name = from.name.isEmpty() ? "Match of " + (from.rounds.size() == 1 ? "1 round" : from.rounds.size() + " rounds") + ", " + when(from) : from.name;
		String id = Long.toString(System.currentTimeMillis(), 36) + "-" + (index >= 0 ? "round" : "match");
		Path file = folder().resolve(id + ".dat");
		try {
			Files.createDirectories(folder());
			NbtIo.writeCompressed(kept.write(owner.registryAccess()), file);
			// The name on its own, so the list doesn't have to open every replay there is.
			Files.writeString(folder().resolve(id + ".name"), kept.name);
			names.put(id, kept.name);
			return "Saved as \"" + kept.name + "\". Find it under Saved replays.";
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save a replay", e);
			return "Couldn't save it: " + e.getMessage();
		}
	}

	private Recording load(String id) {
		if (!id.matches("[a-z0-9-]+")) return null;
		try {
			return Recording.read(NbtIo.readCompressed(folder().resolve(id + ".dat"), NbtAccounter.unlimitedHeap()), game.server.registryAccess(), id);
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not read replay {}", id, e);
			return null;
		}
	}

	// For the tests

	/** How many ticks the last match has, how many block changes, rounds, things that moved and sounds. */
	int[] size() {
		return last == null ? new int[5] : new int[] {last.length, last.changeStates.size(), last.rounds.size(), last.rounds.stream().mapToInt(r -> r.things.size()).sum(), last.heard.size()};
	}

	int puppets() {
		return playing == null ? 0 : playing.cast.count();
	}

	Playback now() {
		return playing;
	}

	List<String> saved() {
		return files().stream().map(Replays::id).toList();
	}
}
