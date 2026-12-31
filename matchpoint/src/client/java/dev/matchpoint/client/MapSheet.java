package dev.matchpoint.client;

import dev.matchpoint.OwnMaps;
import dev.matchpoint.Settings;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** A map that somebody built: what a new one is called and how big it is, or what there is to do with one that's there. */
final class MapSheet extends Sheet {
	private static final List<Integer> SIZES = IntStream.rangeClosed(OwnMaps.SMALLEST, OwnMaps.LARGEST).boxed().toList();
	private static int size = OwnMaps.USUAL;

	/** The one it's about, or null for a new one. */
	private final OwnMaps.Shown map;
	private final Supplier<Settings> settings;
	private final Runnable changed;
	private String name;
	private Field box;
	private int ticks;

	MapSheet(Screen parent, OwnMaps.Shown map, Supplier<Settings> settings, Runnable changed) {
		super(parent, map == null ? "Save a new map" : map.name);
		this.map = map;
		this.settings = settings;
		this.changed = changed;
		name = map == null ? free() : map.name;
	}

	private static String free() {
		for (int i = 1; ; i++) {
			String name = "My map " + i;
			if (MatchpointClient.maps.stream().noneMatch(m -> m.name.equalsIgnoreCase(name))) return name;
		}
	}

	private boolean mine() {
		return map == null || map.mine;
	}

	@Override
	int most() {
		return 300;
	}

	@Override
	int highest() {
		return 38 + 32 + Cell.HEIGHT + 6 + 24 + BAR;
	}

	/** While someone chooses the size, they see its edge around them, so nothing is in front of it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (map != null) super.extractBackground(g);
	}

	@Override
	void fill() {
		int top = this.top;
		box = addRenderableWidget(new Field(left, top + 2, room, 24, "Name", "Name", null));
		box.setMaxLength(OwnMaps.LONGEST_NAME);
		box.setValue(name);
		box.setResponder(text -> name = text);
		box.setEditable(mine());
		top += 32;
		int half = (room + 4 - 5) / 2;
		if (map == null) {
			addRenderableWidget(new SettingSlider("Size", "filled_map", room, SIZES, size, OwnMaps.USUAL, v -> v * 2 + 1 + " x " + (v * 2 + 1), v -> {
				size = v;
				edge();
			}, null)).setPosition(left, top);
			addRenderableWidget(Flat.builder("Building tools", b -> {
				MatchpointClient.map("tools", "", "", 0);
				minecraft.gui.setScreen(null);
			}).bounds(left, top + Cell.HEIGHT + 5, room, 22).icon("blaze_rod").tip("Fill, copy, and mark starts, flags and beds").build());
			bar("Save", 0, half, null, b -> save()).tone(Look.GOOD);
			bar("Cancel", 1, half, null, b -> onClose());
			setInitialFocus(box);
			box.moveCursorToEnd(false);
			edge();
			return;
		}
		addRenderableWidget(new Cell.Switch("Votes and random maps", "paper", room, !settings.get().ownOut.contains(map.name), true, on -> {
			if (on) settings.get().ownOut.remove(map.name);
			else settings.get().ownOut.add(map.name);
			changed.run();
		})).setPosition(left, top);
		top += Cell.HEIGHT + 5;
		Flat change = addRenderableWidget(Flat.builder("Change it", b -> {
			keep();
			MatchpointClient.map("change", mine() && !name.isBlank() ? name.strip() : map.name, "", 0);
			minecraft.gui.setScreen(null);
		}).bounds(left, top, half, 22).icon("crafting_table").build());
		Flat delete = addRenderableWidget(Sure.button("Delete", null, room - half - 5, () -> {
			MatchpointClient.map("delete", map.name, "", 0);
			back();
		}).icon("lava_bucket").tone(Look.BAD).place(left + half + 5, top));
		change.active = delete.active = mine();
		bar("Use it", 0, half, null, b -> {
			keep();
			MatchpointClient.map("use", mine() && !name.isBlank() ? name.strip() : map.name, "", 0);
			back();
		}).tone(Look.GOOD);
		bar("Back", 1, half, null, b -> onClose());
	}

	private void edge() {
		MatchpointClient.map("edge", "", "", size);
	}

	@Override
	void step() {
		if (map == null && ++ticks % 40 == 0) edge();
	}

	private void save() {
		MatchpointClient.map("save", name, "", size);
		minecraft.gui.setScreen(null);
	}

	/** A new name is kept without asking. */
	private void keep() {
		if (map != null && map.mine && !name.isBlank() && !name.strip().equals(map.name)) MatchpointClient.map("rename", map.name, name, 0);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && getFocused() == box) {
			if (map == null) save();
			else onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		keep();
		super.onClose();
	}
}
