package dev.matchpoint.client;

import static dev.matchpoint.test.TestWorld.check;

import dev.matchpoint.Peek;
import dev.matchpoint.Settings;
import java.util.ArrayList;

/** Whether setups and copied text really hold everything. */
public final class Saving {
	private Saving() {
	}

	public static Settings settings() {
		return MatchpointClient.settings();
	}

	public static void use(Settings settings) {
		MatchpointClient.use(Setups.use(settings));
	}

	public static String key() {
		return MatchpointClient.OPEN.saveString();
	}

	/** The owner's page for one player. */
	public static void openPlayer(String name) {
		dev.matchpoint.State.PlayerInfo player = MatchpointClient.state.players.stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow(() -> new AssertionError("The panel doesn't know " + name));
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new PowersScreen(new MatchpointScreen(null), player.id()));
	}

	public static void openEveryone() {
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new PowersScreen(new MatchpointScreen(null), PowersScreen.ALL));
	}

	/** The owner's powers that have no place or no picture in the panel, for whoever it's open for. */
	public static java.util.List<String> forgottenPowers() {
		return MatchpointClient.state.powers.isEmpty() ? java.util.List.of("All of them") : PowersScreen.forgotten(MatchpointClient.state.powers);
	}

	/** What's on disk of the owner's gear. */
	public static String gear() {
		try {
			return java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("matchpoint/owner-gear.json"));
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
	}

	/** Everything in a copied setup. */
	public static String text() {
		return Setups.read(Setups.text(settings())).toJson();
	}

	/** Which step of the tour the panel is at, or -1. */
	/** How much is in each loadout. */
	public static java.util.List<Integer> kits() {
		return Loadouts.GAME.all().stream().map(l -> l.slots.size()).toList();
	}

	public static java.util.List<String> kitNames() {
		return Loadouts.GAME.all().stream().map(l -> l.name).toList();
	}

	/** Every kind of made-up loadout has to work. */
	public static void surprise() {
		var from = net.minecraft.client.Minecraft.getInstance().level.registryAccess();
		check(dev.matchpoint.Kits.surprise(from, net.minecraft.util.RandomSource.create()).slots.size() > 5, "A made-up loadout is never empty");
	}

	public static int tour() {
		return Tour.step();
	}

	/** What the server kept is what was on the screen. */
	public static void checkPreset(Settings kept) {
		java.util.List<String> lost = Peek.lost(settings(), kept);
		lost.removeIf(l -> l.startsWith("loadouts:") || l.startsWith("preset:"));
		check(lost.isEmpty(), "A preset holds every single setting " + lost);
	}

	public static void checkAll() {
		Settings all = Peek.allDifferent();
		check(Peek.unchanged(all).isEmpty(), "Every setting can be changed " + Peek.unchanged(all));
		check(Peek.unreachable().isEmpty(), "Every setting has a place in the panel " + Peek.unreachable());
		Loadouts.GAME.all().addAll(all.loadouts);
		String text = Setups.text(all);
		Settings copy = Setups.read(text.substring(0, 60) + "\n" + text.substring(60) + "  ");
		check(copy != null && Peek.lost(all, copy).isEmpty(), "Copied text holds every single setting, in " + text.length() + " letters " + (copy == null ? "" : Peek.lost(all, copy)));
		// The same loadout isn't added twice, a changed one doesn't replace yours, and a deleted one comes back.
		int before = Loadouts.GAME.all().size();
		Setups.use(Setups.read(text));
		check(Loadouts.GAME.all().size() == before, "Pasting your own setup doesn't double your loadouts");
		Loadouts.GAME.find("kit").slots = new ArrayList<>();
		Settings used = Setups.use(Setups.read(text));
		check(Loadouts.GAME.all().size() == before + 1 && Loadouts.GAME.find("kit").slots.isEmpty() && !used.loadout.equals("kit") && Loadouts.GAME.find(used.loadout).name.equals("Kit (2)") && used.loadoutPicks.containsValue(used.loadout), "A loadout you changed since stays, and the setup brings its own along");
		Loadouts.GAME.all().clear();
		used = Setups.use(Setups.read(text));
		check(used.loadout.equals("kit") && Loadouts.GAME.find("kit").slots.size() == 1, "A setup brings back loadouts that are gone");
		Loadouts.GAME.all().clear();
		Loadouts.GAME.save();
		check(Setups.read("hello") == null && Setups.read("MATCHPOINT:nonsense!") == null && Setups.read("{\"gatherMode\":") == null, "Other text is no setup");
		check(Setups.read("{\"version\":2,\"gatherMode\":\"KIT\",\"twist\":\"SWAP\"}").twists.size() == 1, "Text copied from an older version still works");
	}
}
