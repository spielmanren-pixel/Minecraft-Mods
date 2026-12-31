package dev.matchpoint.client;

import dev.matchpoint.Phase;
import dev.matchpoint.ProbeServer;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Only on the try-out branch: counts everything someone would call a glitch while a part of the game runs. */
public final class Glitches {
	private static final ConcurrentLinkedQueue<Packet<?>> CAME = new ConcurrentLinkedQueue<>();
	private static final Map<String, Integer> kinds = new TreeMap<>(), sounds = new TreeMap<>(), slots = new TreeMap<>(), entities = new TreeMap<>();
	private static final Map<String, Integer> bar = new LinkedHashMap<>();
	private static final List<String> chat = new ArrayList<>(), titles = new ArrayList<>(), odd = new ArrayList<>();
	private static final ItemStack[] had = new ItemStack[41];
	private static String barNow = "", screen = "";
	private static int barTurns, ticks, turns, snaps;
	private static Vec3 was;
	private static float yaw, pitch, fov;
	private static int fovTurns;
	private static float fovWas;
	public static long worst;

	public static void came(Packet<?> packet) {
		if (packet instanceof BundlePacket<?> b) for (Packet<?> p : b.subPackets()) CAME.add(p);
		else if (packet.getClass().getSimpleName().startsWith("Clientbound")) CAME.add(packet);
	}

	private static Object get(Object of, String... names) {
		for (String name : names) for (Method m : of.getClass().getMethods()) if (m.getName().equals(name) && m.getParameterCount() == 0) try {
			return m.invoke(of);
		} catch (Exception e) {
			return null;
		}
		return null;
	}

	private static String words(Object of) {
		Object text = get(of, "text", "getText", "content", "component");
		return text instanceof net.minecraft.network.chat.Component c ? c.getString() : String.valueOf(text);
	}

	static void tick(Minecraft mc) {
		if (mc.player == null) return;
		ticks++;
		for (Packet<?> p; (p = CAME.poll()) != null; ) {
			String kind = p.getClass().getSimpleName().replace("Clientbound", "").replace("Packet", "");
			kinds.merge(kind, 1, Integer::sum);
			switch (kind) {
				case "Sound", "SoundEntity" -> {
					Object sound = get(p, "getSound", "sound");
					sounds.merge(sound instanceof net.minecraft.core.Holder<?> h ? h.getRegisteredName().replace("minecraft:", "") : "" + sound, 1, Integer::sum);
				}
				case "SetActionBarText" -> {
					String text = words(p);
					if (!text.equals(barNow)) barTurns++;
					barNow = text;
					bar.merge(text.replaceAll("[0-9]+", "#"), 1, Integer::sum);
				}
				case "SetTitleText", "SetSubtitleText" -> {
					String text = words(p);
					if (!text.isEmpty()) titles.add((kind.equals("SetTitleText") ? "T " : "S ") + text);
				}
				case "SystemChat" -> {
					Object over = get(p, "overlay");
					if (Boolean.TRUE.equals(over)) bar.merge("(chat) " + words(p), 1, Integer::sum);
					else chat.add(words(p));
				}
				case "AddEntity" -> entities.merge("+" + String.valueOf(get(p, "getType", "type")).replaceAll(".*[.:]", ""), 1, Integer::sum);
				case "PlayerPosition" -> snaps++;
				case "PlayerRotation" -> turns++;
				case "SetHeldSlot" -> odd.add("held slot");
				case "OpenScreen", "ShowDialog" -> odd.add("opens " + kind);
				default -> {
				}
			}
		}
		for (int i = 0; i < had.length; i++) {
			ItemStack now = mc.player.getInventory().getItem(i);
			if (had[i] != null && !ItemStack.isSameItemSameComponents(had[i], now)) slots.merge(i + " " + now.getItem(), 1, Integer::sum);
			had[i] = now.copy();
		}
		Vec3 here = mc.getCameraEntity() == null ? null : mc.getCameraEntity().position();
		if (was != null && here != null && here.distanceTo(was) > 1.3) odd.add(String.format(Locale.ROOT, "moved %.1f (%s)", here.distanceTo(was), mc.getCameraEntity() == mc.player ? "self" : "camera"));
		was = here;
		String name = mc.gui.screen() == null ? "" : mc.gui.screen().getClass().getSimpleName();
		if (!name.equals(screen) && !name.isEmpty()) odd.add("screen " + name);
		screen = name;
	}

	/** Says what it saw, and begins anew. */
	static void tell(String label) {
		if (ticks == 0) return;
		double s = ticks / 20.0;
		StringBuilder text = new StringBuilder();
		text.append(String.format(Locale.ROOT, "GLITCH %s | %.0f s, worst picture %d ms", label, s, worst / 1_000_000));
		text.append(" | snaps ").append(snaps).append(" turns ").append(turns);
		if (barTurns > 0) text.append(" | bar ").append(barTurns).append("x: ").append(top(bar, 5));
		if (!titles.isEmpty()) text.append(" | titles ").append(titles);
		if (!chat.isEmpty()) text.append(" | chat ").append(chat);
		if (!sounds.isEmpty()) text.append(" | sounds ").append(top(sounds, 6));
		if (!slots.isEmpty()) text.append(" | slots ").append(top(slots, 6));
		if (!entities.isEmpty()) text.append(" | new ").append(top(entities, 5));
		if (!odd.isEmpty()) {
			Map<String, Integer> all = new TreeMap<>();
			odd.forEach(o -> all.merge(o, 1, Integer::sum));
			text.append(" | odd ").append(top(all, 8));
		}
		text.append(" | packets ").append(top(kinds, 6));
		ProbeServer.say(text.toString().replace('\n', '/'));
		for (Map<?, ?> m : List.of(kinds, sounds, slots, entities, bar)) m.clear();
		chat.clear();
		titles.clear();
		odd.clear();
		barTurns = ticks = turns = snaps = 0;
		worst = 0;
	}

	private static String top(Map<String, Integer> of, int most) {
		return of.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(most).map(e -> e.getValue() + " " + e.getKey()).toList().toString();
	}

	// The walk through everything

	private static String label;
	private static int fights, all, steps;

	/** Goes on by itself: a few seconds of each thing. True once it went through as many as it should. */
	static boolean walk(Minecraft mc, int seconds, int count) {
		String now = MatchpointClient.state.walk;
		Phase phase = MatchpointClient.state.phase;
		all++;
		if (now == null) return all > 400;
		if (!now.equals(label)) {
			label = now;
			fights = all = 0;
			steps++;
		}
		boolean round = all > 30 && (phase == Phase.FIGHT || phase == Phase.GATHER), there = phase == Phase.LOBBY && all > 100;
		if (round || there) fights++;
		if (fights < seconds * 20 && all < 1800 && !(phase == Phase.ENDED && fights > 0)) return false;
		tell(now + " " + MatchpointClient.state.phase);
		if (steps >= count) return true;
		mc.player.connection.sendCommand("mp next");
		fights = all = 0;
		return false;
	}

	private Glitches() {
	}
}
