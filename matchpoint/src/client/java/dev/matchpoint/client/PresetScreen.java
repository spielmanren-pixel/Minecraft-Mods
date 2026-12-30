package dev.matchpoint.client;

import dev.matchpoint.Icons;
import dev.matchpoint.Presets;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** One preset: a name, a picture, and what's in it. To make a new one, or to change one that's there. */
final class PresetScreen extends Sheet {
	private static final int CELL = 24, GAP = 5;

	/** The one it's about, or null for a new one. */
	private final Presets.Shown preset;
	/** What a new one is made of: text that was pasted, or null for what's chosen now. */
	private final Settings pasted;
	private String name, icon;
	private Field box;
	/** Only closed again by saving when the tour waits for it. */
	private final Runnable saved;

	private PresetScreen(Screen parent, Presets.Shown preset, Settings pasted, Runnable saved) {
		super(parent, preset != null ? "Your preset" : pasted != null ? "Save what you pasted" : "Save as a preset");
		this.preset = preset;
		this.pasted = pasted;
		this.saved = saved;
		name = preset != null ? preset.name : Presets.suggest(what(), MatchpointClient.presets.stream().map(p -> p.name).toList());
		icon = preset != null ? preset.icon : Icons.value(what().goal);
	}

	static PresetScreen of(Screen parent, Presets.Shown preset) {
		return new PresetScreen(parent, preset, null, null);
	}

	/** @param saved what to do once it's there, or null */
	static PresetScreen make(Screen parent, Runnable saved) {
		return new PresetScreen(parent, null, null, saved);
	}

	static PresetScreen pasted(Screen parent, Settings settings) {
		return new PresetScreen(parent, null, settings, null);
	}

	private Settings what() {
		return pasted != null ? pasted : MatchpointClient.settings();
	}

	private boolean mine() {
		return preset == null || preset.mine;
	}

	private List<String> icons() {
		List<String> icons = new ArrayList<>(Presets.ICONS);
		if (!icons.contains(icon)) icons.addFirst(icon);
		return icons;
	}

	@Override
	int most() {
		return height < 330 && preset != null ? 440 : 11 * CELL + 27;
	}

	@Override
	int highest() {
		return 46 + 36 + (mine() ? (icons().size() + 10) / 11 * CELL + 6 : 18) + 36 + (preset != null ? 54 : 0) + BAR;
	}

	@Override
	String about() {
		return mine() ? "Give it a name and pick a picture." : "By " + preset.by + ". Only they or the owner can change it.";
	}

	@Override
	void fill() {
		List<String> icons = icons();
		// On a small window the pictures are closer together, and where it goes in the row is next to its name.
		boolean small = height < 330 && preset != null;
		int cell = small ? 20 : CELL, beside = small ? 3 * 23 + 4 : 0;
		int across = Math.max(1, (room + 1) / cell), rows = (icons.size() + across - 1) / across, top = this.top + 1;
		addRenderableWidget(new Big(left, top));
		box = addRenderableWidget(new Field(left + 34, top + 2, room - 34 - beside, 24, "Name", "What's it called?", null));
		box.setMaxLength(Presets.LONGEST_NAME);
		box.setValue(name);
		box.setResponder(text -> name = text);
		box.setEditable(mine());
		top += 35;
		if (mine()) {
			for (int i = 0; i < icons.size(); i++) addRenderableWidget(new Picture(left + i % across * cell, top + i / across * cell, cell - 3, icons.get(i)));
			top += rows * cell + (small ? 2 : 5);
		}
		String line = preset != null ? preset.line : what().summary();
		addRenderableWidget(new Still.Words(left, top, room, small ? 14 : 26, Component.literal(line), Look.QUIET).type(Type.SMALL));
		top += small ? 17 : 31;

		if (preset != null) {
			int third = (room - GAP * 2) / 3;
			addRenderableWidget(able(Sure.button("Save changes", "Replaces it with your settings now", third, () -> does("update", false)).place(left, top), mine()));
			addRenderableWidget(Flat.builder("Copy as text", b -> {
				MatchpointClient.preset("text", preset.id, "", "", "");
				b.setMessage(Component.literal("Copied!").withStyle(ChatFormatting.GREEN));
			}).bounds(left + third + GAP, top, third, 20).icon(Glyph.COPY).tip("So a friend can paste it").build());
			addRenderableWidget(able(Sure.button("Delete", "You can undo this on the first page", room - (third + GAP) * 2, () -> does("remove", true)).icon(Glyph.TRASH_2).tone(Look.BAD).place(left + (third + GAP) * 2, top), mine()));
			if (small) {
				int x = left + room - 3 * 23 + 3, y = this.top + 5;
				addRenderableWidget(able(Flat.builder("Move to first", b -> does("first", false)).bounds(x, y, 20, 20).icon(Glyph.CHEVRONS_LEFT).alone().tip("Move to first").build(), mine()));
				addRenderableWidget(able(Flat.builder("Move left", b -> does("earlier", false)).bounds(x + 23, y, 20, 20).icon(Glyph.ARROW_LEFT).alone().tip("Move left").build(), mine()));
				addRenderableWidget(able(Flat.builder("Move right", b -> does("later", false)).bounds(x + 46, y, 20, 20).icon(Glyph.ARROW_RIGHT).alone().tip("Move right").build(), mine()));
			}
			top += 25;
			if (!small) addRenderableWidget(able(Flat.builder("Move to first", b -> does("first", false)).bounds(left, top, third, 20).build(), mine()));
			if (!small) addRenderableWidget(able(Flat.builder("Move left", b -> does("earlier", false)).bounds(left + third + GAP, top, third, 20).icon(Glyph.ARROW_LEFT).build(), mine()));
			if (!small) addRenderableWidget(able(Flat.builder("Move right", b -> does("later", false)).bounds(left + (third + GAP) * 2, top, room - (third + GAP) * 2, 20).icon(Glyph.ARROW_RIGHT).build(), mine()));
		}
		int half = (room + 4 - GAP) / 2;
		if (preset != null) bar("Use it", 0, half, null, b -> {
			keep();
			MatchpointClient.preset("use", preset.id, "", "", "");
			back();
		}).tone(Look.GOOD);
		else bar("Save", 0, half, null, b -> save()).tone(Look.GOOD);
		bar(preset != null ? "Done" : "Cancel", 1, half, null, b -> onClose());
		if (preset == null) {
			setInitialFocus(box);
			box.moveCursorToEnd(false);
		}
	}

	private static Flat able(Flat flat, boolean active) {
		flat.active = active;
		return flat;
	}

	private void does(String what, boolean gone) {
		MatchpointClient.preset(what, preset.id, "", "", "");
		if (gone) back();
	}

	private void save() {
		if (pasted != null) MatchpointClient.preset("add", "", name, icon, pasted.toJson());
		else MatchpointClient.preset("save", "", name, icon, "");
		if (saved != null) saved.run();
		back();
	}

	/** The name and the picture of one that was there already are kept without asking. */
	private void keep() {
		if (preset == null || !preset.mine) return;
		if (!name.isBlank() && !name.strip().equals(preset.name)) MatchpointClient.preset("rename", preset.id, name, "", "");
		if (!icon.equals(preset.icon)) MatchpointClient.preset("icon", preset.id, "", icon, "");
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && getFocused() == box) {
			if (preset == null) save();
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

	/** The picture it has now, a bit bigger. */
	private final class Big extends Still {
		private String before;
		private double since;

		Big(int x, int y) {
			super(28, 28, Component.literal("Picture"));
			setX(x);
			setY(y);
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			if (!icon.equals(before)) since = Motion.now();
			before = icon;
			float size = 0.7f + 0.3f * Motion.back(Motion.since(since, 0.25));
			Draw.round(g, getX(), getY(), 28, 28, 7, Look.mix(Look.CARD, Look.GOLD, 0.2f));
			Draw.ring(g, getX(), getY(), 28, 28, 7, Look.fade(Look.GOLD, 0.5f));
			Look.item(g, Look.picture(icon), getX() + 14 - 8 * size, getY() + 14 - 8 * size, size);
		}
	}

	private final class Picture extends Piece {
		private final String of;
		private final ItemStack stack;
		private final Motion.Glide lit = new Motion.Glide(0.15);

		Picture(int x, int y, int size, String of) {
			super(size, size, Component.literal("Picture: " + of.replace('_', ' ')));
			this.of = of;
			stack = Look.picture(of);
			setX(x);
			setY(y);
		}

		@Override
		void press(int button) {
			icon = of;
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float on = lit.to(of.equals(icon) ? 1 : 0);
			Draw.round(g, getX(), getY(), width, height, 5, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.CARD, Look.GOLD, 0.35f), on));
			if (on + over > 0) Draw.ring(g, getX(), getY(), width, height, 5, Look.fade(on > 0 ? Look.GOLD : Look.EDGE_OVER, Math.max(on, over * 0.7f)));
			Look.item(g, stack, getX() + (width - 16) / 2f, getY() + (height - 16) / 2f, 1);
		}
	}
}
