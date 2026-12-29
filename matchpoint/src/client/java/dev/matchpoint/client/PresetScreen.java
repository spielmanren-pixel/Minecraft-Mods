package dev.matchpoint.client;

import dev.matchpoint.Icons;
import dev.matchpoint.Presets;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** One preset: a name, a picture, and what's in it. To make a new one, or to change one that's there. */
final class PresetScreen extends Screen {
	private static final int CELL = 20, GAP = 4;

	private final Screen parent;
	/** The one it's about, or null for a new one. */
	private final Presets.Shown preset;
	/** What a new one is made of: text that was pasted, or null for what's chosen now. */
	private final Settings pasted;
	private String name, icon;
	private EditBox box;
	/** Only closed again by saving when the tour waits for it. */
	private final Runnable saved;

	private PresetScreen(Screen parent, Presets.Shown preset, Settings pasted, Runnable saved) {
		super(Component.literal(preset != null ? "A preset of yours" : pasted != null ? "Save what you pasted" : "Save as a preset"));
		this.parent = parent;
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

	@Override
	protected void init() {
		List<String> icons = new ArrayList<>(Presets.ICONS);
		if (!icons.contains(icon)) icons.addFirst(icon);
		int w = Math.min(width - 16, 10 * CELL + 124), across = (w - 16) / CELL, rows = (icons.size() + across - 1) / across;
		int h = Math.min(height - 8, 24 + 24 + 12 + rows * CELL + 40 + (preset != null ? 48 : 0) + 30);
		int x = (width - w) / 2, y = (height - h) / 2, left = x + 8, room = w - 16;
		addRenderableWidget(new Look.Window(x, y, w, h, 0, 30));
		addRenderableWidget(new Still.Words(left, y + 8, room, 9, title.copy().withStyle(ChatFormatting.BOLD), Look.TEXT));

		addRenderableWidget(new Big(left, y + 22, icon));
		box = addRenderableWidget(new EditBox(font, left + 28, y + 23, room - 28, 20, Component.literal("Name")));
		box.setMaxLength(Presets.LONGEST_NAME);
		box.setHint(Component.literal("What's it called?").withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(name);
		box.setResponder(text -> name = text);
		boolean mine = preset == null || preset.mine;
		box.setEditable(mine);

		int top = y + 48;
		addRenderableWidget(new Still.Words(left, top, room, 9, Component.literal(mine ? "Pick a picture" : "By " + preset.by + ". Only the owner and whoever made it can change it."), Look.QUIET));
		top += 12;
		for (int i = 0; i < icons.size(); i++) {
			String one = icons.get(i);
			if (mine) addRenderableWidget(new Picture(left + i % across * CELL, top + i / across * CELL, one));
		}
		top += (mine ? rows * CELL : 0) + 4;
		String line = preset != null ? preset.line : what().summary().replace("  -  ", ", ");
		addRenderableWidget(new Lines(left, top, room, Component.literal(preset != null ? "In it: " + line : "Everything you've chosen, on every page: " + line)));
		top += 30;

		if (preset != null) {
			int third = (room - GAP * 2) / 3;
			addRenderableWidget(able(Sure.button("Save over it", "What you've chosen now takes its place.\n\nNow: " + MatchpointClient.settings().summary(), third, () -> does("update", false)).place(left, top), mine));
			addRenderableWidget(Flat.builder(Component.literal("Copy as text"), b -> {
				MatchpointClient.preset("text", preset.id, "", "", "");
				b.setMessage(Component.literal("Copied!").withStyle(ChatFormatting.GREEN));
			}).bounds(left + third + GAP, top, third, 20).tooltip(MatchpointScreen.tooltip("Everything in it as one line of text, to send to a friend. They paste it on their own first page.")).build());
			addRenderableWidget(able(Sure.button("Throw away", "You can bring back the last one on the first page.", room - (third + GAP) * 2, () -> does("remove", true)).place(left + (third + GAP) * 2, top), mine));
			top += 24;
			addRenderableWidget(able(Flat.builder(Component.literal("To the front"), b -> does("first", false)).bounds(left, top, third, 20).build(), mine));
			addRenderableWidget(able(Flat.builder(Component.literal("One earlier"), b -> does("earlier", false)).bounds(left + third + GAP, top, third, 20).build(), mine));
			addRenderableWidget(able(Flat.builder(Component.literal("One later"), b -> does("later", false)).bounds(left + (third + GAP) * 2, top, room - (third + GAP) * 2, 20).build(), mine));
		}
		int foot = y + h - 25, half = (room - GAP) / 2;
		if (preset != null) addRenderableWidget(Flat.builder(Component.literal("Use it"), b -> {
			keep();
			MatchpointClient.preset("use", preset.id, "", "", "");
			minecraft.gui.setScreen(parent);
		}).bounds(left, foot, half, 20).tone(Look.GOOD).build());
		else addRenderableWidget(Flat.builder(Component.literal("Save"), b -> save()).bounds(left, foot, half, 20).tone(Look.GOOD).tooltip(MatchpointScreen.tooltip("Enter does it too.")).build());
		addRenderableWidget(Flat.builder(Component.literal(preset != null ? "Done" : "Cancel"), b -> onClose()).bounds(left + half + GAP, foot, room - half - GAP, 20).build());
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
		if (gone) minecraft.gui.setScreen(parent);
	}

	private void save() {
		if (pasted != null) MatchpointClient.preset("add", "", name, icon, pasted.toJson());
		else MatchpointClient.preset("save", "", name, icon, "");
		if (saved != null) saved.run();
		minecraft.gui.setScreen(parent);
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
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		keep();
		minecraft.gui.setScreen(parent);
	}

	/** The picture it has now, large. */
	private final class Big extends Still {
		Big(int x, int y, String icon) {
			super(24, 24, Component.literal("Picture"));
			setX(x);
			setY(y);
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			Look.box(g, getX(), getY(), width, height, Look.CARD, Look.EDGE);
			Look.item(g, Look.picture(icon), getX() + 2, getY() + 2, 1.25f);
		}
	}

	private final class Picture extends Piece {
		private final String of;
		private final ItemStack stack;

		Picture(int x, int y, String of) {
			super(CELL - 1, CELL - 1, Component.literal("Picture: " + of.replace('_', ' ')));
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
			boolean on = of.equals(icon);
			Look.box(g, getX(), getY(), width, height, on ? Look.mix(Look.CARD, Look.GOOD, 0.3f) : Look.mix(Look.CARD, Look.CARD_OVER, over), on ? Look.GOOD : Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			g.fakeItem(stack, getX() + 1, getY() + 1);
		}
	}

	/** Up to three quiet lines. */
	private static final class Lines extends Still {
		Lines(int x, int y, int width, Component text) {
			super(width, 28, text);
			setX(x);
			setY(y);
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
			List<FormattedCharSequence> lines = Look.font().split(getMessage(), width);
			for (int i = 0; i < Math.min(3, lines.size()); i++) g.text(Look.font(), lines.get(i), getX(), getY() + i * 10, Look.QUIET, false);
		}
	}
}
