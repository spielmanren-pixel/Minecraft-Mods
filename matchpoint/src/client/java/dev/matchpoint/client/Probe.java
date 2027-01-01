package dev.matchpoint.client;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Phase;
import dev.matchpoint.ProbeServer;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/** Only on the try-out branch: plays a few games by itself, and says all the time how much of the map can be seen. */
public final class Probe {
	public static final AtomicInteger cancelled = new AtomicInteger(), made = new AtomicInteger(), lights = new AtomicInteger(), chunks = new AtomicInteger(), blocks = new AtomicInteger(), biomes = new AtomicInteger();
	private record Step(String name, Runnable begins, BooleanSupplier over, int most) {
	}

	private static final List<Step> STEPS = new ArrayList<>();
	private static int at = -1, ticks, quiet, frames;
	private static long since, lastFrame, worstFrame, said;

	private static boolean told(String what, int after) {
		if (ticks < after) return false;
		Glitches.tell(what);
		return true;
	}

	public static void start() {
		if (System.getenv("PROBE") == null) return;
		step("world", () -> {
		}, () -> quiet > 60, 90);
		for (String what : System.getenv("PROBE").split(" ")) {
			String[] w = what.split(":");
			switch (w[0]) {
				case "lobby" -> step("lobby", () -> command("mp lobby"), () -> phase() == Phase.LOBBY && quiet > 60, 60);
				case "wait" -> step("wait", () -> {
				}, () -> ticks > Integer.parseInt(w[1]) * 20, 100);
				case "game" -> step(what, () -> game(ArenaMap.valueOf(w[1]), w.length > 2 ? w[2] : "LAST_STANDING", w.length > 3 ? w[3] : "MEDIUM"), () -> phase() == Phase.FIGHT && quiet > 60, 70);
				// Wins the round, and waits until everyone's back in the lobby and it's quiet there.
				case "win" -> step("win", () -> ProbeServer.act("winnow"), () -> phase() == Phase.LOBBY && ticks > 200 && quiet > 60, 60);
				case "die" -> step("die", ProbeServer::die, () -> ticks > (w.length > 1 ? Integer.parseInt(w[1]) : 5), 30);
				case "home" -> step("home", () -> {
				}, () -> phase() == Phase.LOBBY && quiet > 60, 60);
				case "again" -> step("again", () -> MatchpointClient.send("start", MatchpointClient.complete(last)), () -> phase() == Phase.FIGHT && quiet > 60, 70);
				case "choose" -> step(what, () -> choose(ArenaMap.valueOf(w[1])), () -> ProbeServer.early(), 40);
				case "tp" -> step(what, () -> command("tp @s " + w[1] + " " + w[2] + " " + w[3]), () -> ticks > 800, 60);
				// walk:PART:seconds:first:count
				case "walk" -> step(what, () -> ProbeServer.walk(w[1], w.length > 3 ? Integer.parseInt(w[3]) : 0), () -> Glitches.walk(Minecraft.getInstance(), Integer.parseInt(w[2]), w.length > 4 ? Integer.parseInt(w[4]) : 200), 1500);
				// The last match again, from the outside and through someone's eyes.
				case "replay" -> step(what, () -> command("replay watch"), () -> told("replay", 500), 60);
				case "eyes" -> step(what, () -> MatchpointClient.send("looknext", ""), () -> told("eyes", 300), 60);
				case "back" -> step(what, () -> command("replay stop"), () -> told("back", 200), 60);
				case "fly" -> step(what, () -> command("gamemode spectator"), () -> ticks > 20, 60);
				case "stop" -> step("stop", () -> MatchpointClient.send("stop", ""), () -> (phase() == Phase.LOBBY || phase() == Phase.IDLE) && quiet > 60, 60);
				case "reset" -> step("reset", () -> MatchpointClient.send("reset", ""), () -> phase() == Phase.IDLE && quiet > 60, 60);
				default -> throw new IllegalArgumentException(what);
			}
		}
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("matchpoint", "probe"), g -> frame());
		ClientTickEvents.END_CLIENT_TICK.register(Probe::tick);
	}

	private static void step(String name, Runnable begins, BooleanSupplier over, int most) {
		STEPS.add(new Step(name, begins, over, most));
	}

	private static Phase phase() {
		return MatchpointClient.state.phase;
	}

	private static void command(String text) {
		Minecraft.getInstance().player.connection.sendCommand(text);
	}

	private static void choose(ArenaMap map) {
		Settings s = settings(map, "LAST_STANDING", "MEDIUM");
		MatchpointClient.use(s);
		MatchpointClient.saveSettings();
		MatchpointClient.sync();
	}

	private static void game(ArenaMap map, String goal, String size) {
		Settings s = settings(map, goal, size);
		MatchpointClient.use(s);
		MatchpointClient.saveSettings();
		last = s;
		MatchpointClient.send("start", MatchpointClient.complete(s));
	}

	private static Settings last;

	private static Settings settings(ArenaMap map, String goal, String size) {
		Settings s = new Settings();
		s.goal = Settings.Goal.valueOf(goal);
		s.gatherMode = Settings.GatherMode.NOTHING;
		s.map = map;
		s.mapSize = Settings.MapSize.valueOf(size);
		s.bots = 3;
		s.lives = 1;
		s.countdown = 5;
		s.fightMinutes = 10;
		return s;
	}

	private static int looked;
	private static boolean down, near;

	private static void frame() {
		if (arrived != 0 || down) {
			long ms = (System.nanoTime() - arrived) / 1_000_000;
			looked++;
			if (Curtain.down() != down) {
				down = !down;
				ProbeServer.say("CURTAIN " + (down ? "down" : "up") + " picture " + looked + ", " + ms + " ms after the jump, " + Minecraft.getInstance().levelRenderer.visibleSections().size() + " in sight");
			}
		}
		long now = System.nanoTime();
		if (lastFrame != 0) worstFrame = Math.max(worstFrame, now - lastFrame);
		if (lastFrame != 0) Glitches.worst = Math.max(Glitches.worst, now - lastFrame);
		lastFrame = now;
		frames++;
	}

	private static void tick(Minecraft mc) {
		Sends.tick();
		if (mc.level == null || mc.player == null) return;
		Glitches.tick(mc);
		if (mc.gui.screen() != null && at <= 0 && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) mc.gui.setScreen(null);
		if (at < 0 || STEPS.get(at).over.getAsBoolean() || ticks > STEPS.get(at).most * 20) {
			if (at >= 0) ProbeServer.say("CLIENT step " + STEPS.get(at).name + " over after " + (System.nanoTime() - since) / 1_000_000 + " ms");
			if (++at >= STEPS.size()) {
				ProbeServer.say("CLIENT all done");
				at = STEPS.size() - 1;
				Runtime.getRuntime().halt(0);
			}
			ticks = quiet = 0;
			since = System.nanoTime();
			ProbeServer.say("CLIENT step " + STEPS.get(at).name + " begins, render distance " + mc.options.getEffectiveRenderDistance());
			STEPS.get(at).begins.run();
		}
		ticks++;
		long now = System.nanoTime();
		Vec3 here = mc.getCameraEntity().getEyePosition();
		if (was != null && here.distanceTo(was) > 60) {
			arrived = now;
			looked = 0;
			ProbeServer.say(String.format(Locale.ROOT, "JUMP to %.0f %.0f %.0f", here.x, here.y, here.z));
		}
		was = here;
		if (arrived != 0 && !down && looked > 3 && done(mc)) {
			ProbeServer.say(String.format(Locale.ROOT, "DRAWN %d ms after the jump, %d in sight", (now - arrived) / 1_000_000, mc.levelRenderer.visibleSections().size()));
			arrived = 0;
		}
		if (System.getenv("PROBE").contains("walk:")) return;
		if (now - said < 240_000_000L) return;
		long passed = now - said;
		said = now;
		say(mc, passed);
	}

	private static final java.util.Map<String, Integer> changes = new java.util.TreeMap<>();
	private static long toldChanges;

	/** What changes, and roughly where. */
	public static void changed(BlockPos at, net.minecraft.world.level.block.state.BlockState to) {
		int[] m = ProbeServer.middle;
		changes.merge(to.toString().replace("Block{minecraft:", "").replace("}", "") + (m == null ? "" : " @" + (at.getX() - m[0] >> 3) * 8 + "," + (at.getY() - m[1] >> 3) * 8 + "," + (at.getZ() - m[2] >> 3) * 8), 1, Integer::sum);
		long now = System.nanoTime();
		if (now - toldChanges < 4_000_000_000L) return;
		toldChanges = now;
		String most = changes.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(14).map(e -> e.getValue() + "x " + e.getKey()).collect(java.util.stream.Collectors.joining("; "));
		if (changes.values().stream().mapToInt(i -> i).sum() > 200) ProbeServer.say("CHANGES " + changes.size() + " kinds: " + most);
		changes.clear();
	}

	private static Vec3 was;
	private static long arrived;

	/** Everything within five pieces of the world is there and drawn. */
	private static boolean done(Minecraft mc) {
		var world = mc.levelRenderer;
		if (world.viewArea() == null || !world.hasRenderedAllSections()) return false;
		Vec3 eye = mc.getCameraEntity().getEyePosition();
		for (long at : world.sectionOcclusionGraph().expectedChunks())
			if (Math.abs((net.minecraft.world.level.ChunkPos.getX(at) << 4) + 8 - eye.x) < 80 && Math.abs((net.minecraft.world.level.ChunkPos.getZ(at) << 4) + 8 - eye.z) < 80) return false;
		boolean something = false;
		for (var piece : world.visibleSections()) {
			BlockPos at = piece.getRenderOrigin();
			if (Math.abs(at.getX() + 8 - eye.x) > 80 || Math.abs(at.getZ() + 8 - eye.z) > 80) continue;
			if (piece.getSectionMesh() == net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED) return false;
			something |= piece.getSectionMesh().hasRenderableLayers();
		}
		return something;
	}

	private static void say(Minecraft mc, long passed) {
		Vec3 eye = mc.getCameraEntity().getEyePosition();
		int cx = SectionPos.blockToSectionCoord(eye.x), cz = SectionPos.blockToSectionCoord(eye.z);
		int[] near = new int[3], map = new int[3], ground = new int[3];
		int[] m = ProbeServer.middle, kinds = new int[6];
		java.util.Set<Object> listed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		listed.addAll(mc.levelRenderer.visibleSections());
		var area = mc.levelRenderer.viewArea();
		int missing = 0, layers = mc.level.getSectionsCount();
		long millis = Util.getMillis();
		for (int x = cx - 8; x <= cx + 8; x++) for (int z = cz - 8; z <= cz + 8; z++) {
			LevelChunk chunk = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
			if (chunk == null) {
				missing++;
				continue;
			}
			for (int i = 0; i < layers; i++) {
				if (chunk.getSection(i).hasOnlyAir()) continue;
				int y = chunk.getSectionYFromSectionIndex(i);
				BlockPos in = new BlockPos((x << 4) + 8, (y << 4) + 8, (z << 4) + 8);
				var sec = area == null ? null : area.getRenderSectionAt(in);
				boolean seen = sec != null && sec.getSectionMesh() != net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED;
				boolean onMap = m != null && in.getY() > m[1] - 24 && Math.abs(in.getX() - m[0]) < m[3] + 24 && Math.abs(in.getZ() - m[2]) < m[3] + 24;
				int[] of = onMap ? map : ground;
				of[0]++;
				if (seen) of[1]++;
				if (Math.abs(x - cx) <= 2 && Math.abs(z - cz) <= 2 && Math.abs(in.getY() - eye.y) < 40) {
					near[0]++;
					var section = area == null ? null : area.getRenderSectionAt(in);
					if (section != null) {
						var mesh = section.getSectionMesh();
						boolean none = mesh == net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED;
						if (none) kinds[0]++;
						if (none && section.hasCompileTaskScheduled()) kinds[1]++;
						if (none && listed.contains(section)) kinds[2]++;
						long up = ((dev.matchpoint.client.mixin.ProbeSectionAccess) section).matchpoint$uploaded();
						if (!none && up <= 0) kinds[3]++;
						if (!none && up > 0 && millis - up < 1000) kinds[4]++;
						if (!none && up > 0 && !listed.contains(section)) kinds[5]++;
					}
					if (seen) near[1]++;
				}
			}
		}
		var sections = mc.levelRenderer.sectionRenderDispatcher();
		int queue = sections == null ? 0 : sections.getCompileQueueSize();
		int l = lights.getAndSet(0), c = chunks.getAndSet(0), b = blocks.getAndSet(0), bio = biomes.getAndSet(0), can = cancelled.getAndSet(0), did = made.getAndSet(0);
		boolean still = queue == 0 && l == 0 && c == 0 && b < 20 && did < 3 && (map[0] == 0 || map[1] > map[0] * 0.6);
		quiet = still ? quiet + 5 : 0;
		ProbeServer.say(String.format(Locale.ROOT, "CLIENT %.2f %s lightwait %d eye %.0f %.0f %.0f near %d/%d (no mesh %d, task %d, listed %d, no time %d, young %d, unlisted %d) free %d map %d/%d other %d/%d visible %d missing %d queue %d compiles %d cancelled %d light %d chunks %d blocks %d biomes %d fps %.0f worst %d ms, server worst %d ms, %s",
			(System.nanoTime() - since) / 1e9, phase(), ((dev.matchpoint.client.mixin.ProbeLevelAccess) mc.level).matchpoint$lightQueue().size(), eye.x, eye.y, eye.z, near[1], near[0], kinds[0], kinds[1], kinds[2], kinds[3], kinds[4], kinds[5], sections == null ? -1 : sections.getFreeBufferCount(), map[1], map[0], ground[1], ground[0], mc.levelRenderer.visibleSections().size(), missing, queue, did, can, l, c, b, bio, frames / (passed / 1e9), worstFrame / 1_000_000, ProbeServer.worst / 1_000_000, ProbeServer.pools()));
		frames = 0;
		worstFrame = 0;
		ProbeServer.worst = 0;
	}

	private Probe() {
	}
}
