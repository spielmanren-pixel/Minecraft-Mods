package io.github.somethingsoff;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What the menu sees and does. The menu lives on the game window's side, so it gets copies, and asks for changes. */
public final class Panel {
	/** {@code own} is 0 when they just follow everyone. {@code next} is seconds until auto pranks them, or -1. */
	public record Person(UUID id, String name, boolean host, boolean off, int own, int level, int next) {
	}

	public record State(boolean auto, int autoLeft, double minutes, int level, String theme, boolean tell, boolean disguised, boolean sayWhere, boolean watch, String blameName,
			Set<String> banned, Set<String> stars, Set<Kind> muted, List<Integer> done, List<Integer> noticed,
			List<Person> people, List<Director.Done> log, int now, int running, int left) {
	}

	/** How many people out of a hundred should notice, by level. */
	public static final List<Integer> AIM = List.of(0, 10, 20, 30, 50, 100);
	/** Opens the menu. Only set when there's a window to open it in. */
	public static Runnable open;

	private Panel() {
	}

	public static State look(MinecraftServer server) {
		Settings s = Settings.get();
		boolean on = s.auto || Director.autoLeft() > 0;
		List<Person> people = server.getPlayerList().getPlayers().stream().map(p -> new Person(p.getUUID(), p.getScoreboardName(), Commands.isHost(p),
				s.off.contains(p.getUUID()), s.levels.getOrDefault(p.getUUID(), 0), Director.autoLevel(p), on && Director.allowed(p) ? Director.next(p) : -1)).toList();
		return new State(s.auto, Director.autoLeft(), s.minutes, s.level, s.theme, s.tell, s.disguised, s.sayWhere, s.watch, s.blameName,
				Set.copyOf(s.banned), Set.copyOf(s.stars), Set.copyOf(s.mutedKinds), list(s.done), list(s.noticed),
				people, Director.log(), Director.now(), Sched.size(), Real.blocks() + Real.creatures());
	}

	private static List<Integer> list(int[] from) {
		return java.util.Arrays.stream(from).boxed().toList();
	}

	private static ServerPlayer host(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(Commands::isHost).findFirst().orElse(null);
	}

	/** Runs one of the host's commands, and gives back what it would have said instead of saying it. */
	public static String run(MinecraftServer server, String command) {
		ServerPlayer me = host(server);
		return me == null ? "" : Commands.quietly(() -> server.getCommands().performPrefixedCommand(me.createCommandSourceStack(), command));
	}

	/** Adds a favourite, or takes it away. */
	public static String star(String id) {
		boolean added = Settings.get().stars.add(id);
		if (!added) {
			Settings.get().stars.remove(id);
		}
		Settings.save();
		return added ? "Added to favourites" : "Taken out of favourites";
	}

	public static String disguise() {
		Settings.get().disguised = !Settings.get().disguised;
		Settings.save();
		return Settings.get().disguised ? "The button now says \"More Options...\"" : "The button says \"Prank Menu\" again";
	}

	/** Empty goes back to the host's own name. */
	public static String blame(String name) {
		Settings.get().blameName = name;
		Settings.save();
		return name.isEmpty() ? "The title will use your Minecraft name" : "The title will say: OH MY LORD " + name.toUpperCase(java.util.Locale.ROOT);
	}

	/** Allows every sort of prank, or none, so just a few can be picked. */
	public static String muteAll(boolean mute) {
		Settings.get().mutedKinds.clear();
		if (mute) {
			Settings.get().mutedKinds.addAll(List.of(Kind.values()));
		}
		Settings.save();
		return mute ? "Every sort is banned. Click the ones you want" : "Every sort is allowed again";
	}

	public static String resetSettings() {
		Settings.reset();
		Director.autoFor(0);
		return "Everything is back to how it came. Your favourites are still here";
	}

	public static void shown() {
		if (!SomethingsOff.version().equals(Settings.get().shownIn)) {
			Settings.get().shownIn = SomethingsOff.version();
			Settings.save();
		}
	}

	public static String sayWhere() {
		Settings.get().sayWhere = !Settings.get().sayWhere;
		Settings.save();
		return Settings.get().sayWhere ? "Your chat will say how to open this each time a world opens" : "Your chat won't mention the menu any more";
	}

	public static String watch() {
		Settings.get().watch = !Settings.get().watch;
		Settings.save();
		return Settings.get().watch ? "You'll see a note when auto pranks a friend, so you can go and watch" : "Auto won't tell you who it gets";
	}

	/** Does it now if possible. If not, does it the first moment it is, within ten minutes. */
	public static String keepTrying(MinecraftServer server, String id, String who) {
		ServerPlayer me = host(server);
		Prank prank = Library.get(id);
		List<ServerPlayer> found = me == null || prank == null ? List.of() : Commands.find(me.createCommandSourceStack(), who).stream().filter(Director::allowed).toList();
		List<String> did = new ArrayList<>();
		List<String> waiting = new ArrayList<>();
		for (ServerPlayer p : found) {
			if (Director.run(prank, p)) {
				did.add(p.getScoreboardName());
			} else {
				waiting.add(p.getScoreboardName());
				new Ctx(p).repeat(20, 12000, n -> !Director.run(prank, n.p));
			}
		}
		return found.isEmpty() ? "Nobody to prank right now" : (did.isEmpty() ? "" : "Done to " + String.join(", ", did) + ". ")
				+ (waiting.isEmpty() ? "" : "Waiting for the right moment for " + String.join(", ", waiting) + ", up to 10 minutes");
	}

	/** Does the first of these that's possible for each person right now. */
	public static String runAny(MinecraftServer server, List<String> ids, String who) {
		ServerPlayer me = host(server);
		List<String> did = new ArrayList<>();
		for (ServerPlayer p : me == null ? List.<ServerPlayer>of() : Commands.find(me.createCommandSourceStack(), who)) {
			ids.stream().map(Library::get).filter(prank -> prank != null && Director.run(prank, p)).findFirst()
					.ifPresent(prank -> did.add(p.getScoreboardName() + ": " + prank.text()));
		}
		return did.isEmpty() ? "None of those fit right now" : String.join("  ", did);
	}

	/** One after another, with a gap between. Ones that can't happen are skipped. */
	public static String playAll(MinecraftServer server, List<String> ids, String who, int gapSeconds) {
		ServerPlayer me = host(server);
		List<ServerPlayer> found = me == null ? List.of() : Commands.find(me.createCommandSourceStack(), who).stream().filter(Director::allowed).toList();
		List<Prank> pranks = new ArrayList<>();
		ids.forEach(id -> pranks.add(Library.get(id)));
		pranks.removeIf(java.util.Objects::isNull);
		if (found.isEmpty() || pranks.isEmpty()) {
			return "Nobody to prank right now";
		}
		for (ServerPlayer p : found) {
			for (int i = 0; i < pranks.size(); i++) {
				Prank prank = pranks.get(i);
				new Ctx(p).later(1 + i * gapSeconds * 20, n -> Director.run(prank, n.p));
			}
		}
		return pranks.size() + " in a row for " + String.join(", ", found.stream().map(ServerPlayer::getScoreboardName).toList()) + ", " + gapSeconds + " seconds apart";
	}
}
