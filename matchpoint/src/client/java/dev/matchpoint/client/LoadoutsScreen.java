package dev.matchpoint.client;

import dev.matchpoint.Kits;
import dev.matchpoint.Loadout;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.util.RandomSource;

/** Loadouts: exactly what everyone fights with. */
final class LoadoutsScreen extends KitScreen {
	private static final List<Integer> LEVELS = IntStream.rangeClosed(0, 10).boxed().toList();
	private static String editing = "";

	LoadoutsScreen(MatchpointScreen panel) {
		super(panel, "Loadouts", Loadouts.GAME);
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	@Override
	String editing() {
		return editing;
	}

	@Override
	void edit(String id) {
		editing = id;
	}

	@Override
	List<Integer> levels() {
		return LEVELS;
	}

	@Override
	String about() {
		return "Exactly what everyone fights with. Click an item to add it.";
	}

	@Override
	void empty(int y) {
		int half = (LoadoutView.WIDTH - 4) / 2;
		put("Copy what I carry", "Fills it with what you're wearing and carrying now, enchantments and all.", left, y, half, () -> fill(mine(), current == null || current.name.startsWith("Loadout") ? Kits.name(mine()) : null));
		put("Surprise me", "Makes one up that goes together, such as a knight's or an archer's. Change anything you like after.", left + half + 4, y, LoadoutView.WIDTH - half - 4, () -> {
			Loadout made = Kits.surprise(minecraft.level.registryAccess(), RandomSource.create());
			fill(made.read(minecraft.level.registryAccess()), made.name);
		}).tone(Look.PINK);
	}

	@Override
	void under(int y) {
		if (s().gatherMode == Settings.GatherMode.LOADOUT) {
			var who = panel.loadoutChoice(LoadoutView.WIDTH);
			who.setX(left);
			who.setY(y);
			addRenderableWidget(who);
			return;
		}
		put("Use loadouts in the next round", "Skips gathering. Everyone gets this loadout, unless you choose another for them on the Players page.", left, y, LoadoutView.WIDTH, () -> {
			s().gatherMode = Settings.GatherMode.LOADOUT;
			s().loadout = editing;
			panel.changedElsewhere();
			again();
		}).tone(Look.GOOD);
	}

	@Override
	void extra(int at, int width) {
		bar("Duplicate", at, width, "A copy of this one, to change a little.", b -> open(from.copy(current))).active = current != null;
	}

	@Override
	void gone(Loadout loadout) {
		s().loadoutPicks.values().removeIf(loadout.id::equals);
		if (s().loadout.equals(loadout.id)) s().loadout = "";
	}
}
