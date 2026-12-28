package dev.matchpoint.client;

import dev.matchpoint.Settings;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Save, rename, replace and delete setups. */
class SetupsScreen extends Screen {
	private static final int WIDTH = 332;

	private final Screen parent;
	private final Consumer<Settings> onUse;
	private String name = "";

	SetupsScreen(Screen parent, Consumer<Settings> onUse) {
		super(Component.literal("My setups"));
		this.parent = parent;
		this.onUse = onUse;
	}

	@Override
	protected void init() {
		int left = (width - WIDTH) / 2;
		addRenderableWidget(new StringWidget(left, 8, WIDTH, 10, title.copy().withStyle(ChatFormatting.YELLOW).append(Component.literal("   Every single choice is saved, in all tabs.").withStyle(ChatFormatting.GRAY)), font));
		EditBox box = addRenderableWidget(new EditBox(font, left, 24, WIDTH - 124, 20, Component.literal("Name")));
		box.setMaxLength(32);
		box.setHint(Component.literal(Setups.freeName()).withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(name);
		box.setResponder(text -> name = text);
		Button save = addRenderableWidget(Button.builder(Component.literal("Save as new"), b -> {
			Setups.add(name, MatchpointClient.settings());
			name = "";
			rebuildWidgets();
		}).bounds(left + WIDTH - 120, 24, 120, 20).tooltip(tip("Remember everything you've chosen now.")).build());
		save.active = Setups.all().size() < Setups.MOST;

		LinearLayout rows = LinearLayout.vertical().spacing(4);
		for (Setups.Setup setup : Setups.all()) {
			LinearLayout row = LinearLayout.horizontal().spacing(4);
			EditBox label = new EditBox(font, 0, 0, 140, 20, Component.literal("Name"));
			label.setMaxLength(32);
			label.setValue(setup.name);
			label.setTooltip(tip(setup.read().summary() + "\n\nClick to rename it."));
			label.setResponder(text -> {
				if (text.isBlank()) return;
				setup.name = text.trim();
				Setups.save();
			});
			row.addChild(label);
			row.addChild(Button.builder(Component.literal("Use").withStyle(ChatFormatting.GREEN), b -> {
				onClose();
				onUse.accept(setup.read());
			}).width(44).tooltip(tip(setup.read().summary())).build());
			row.addChild(sure("Replace", "Save what you have now in its place.", () -> Setups.update(setup, MatchpointClient.settings()), 64));
			row.addChild(sure("Delete", null, () -> Setups.delete(setup), 60));
			rows.addChild(row);
		}
		if (Setups.all().isEmpty()) rows.addChild(new StringWidget(WIDTH - 16, 20, Component.literal("Nothing saved yet.").withStyle(ChatFormatting.GRAY), font));
		ScrollableLayout scroll = new ScrollableLayout(minecraft, rows, height - 52 - 34);
		scroll.arrangeElements();
		FrameLayout.alignInRectangle(scroll, new ScreenRectangle(0, 52, width, height - 52 - 34), 0.5F, 0);
		scroll.visitWidgets(this::addRenderableWidget);
		// Copy and paste live here, so the Play tab stays short.
		int x = (width - 3 * 120 - 8) / 2;
		addRenderableWidget(Button.builder(Component.literal("Copy setup as text"), b -> {
			minecraft.keyboardHandler.setClipboard(Setups.text(MatchpointClient.settings()));
			b.setMessage(Component.literal("Copied!"));
		}).bounds(x, height - 26, 120, 20).tooltip(tip("Puts everything you've chosen on the clipboard, loadouts too, to keep or to send to another host.")).build());
		addRenderableWidget(Button.builder(Component.literal("Paste setup"), b -> {
			Settings setup = Setups.read(minecraft.keyboardHandler.getClipboard());
			if (setup == null) {
				b.setMessage(Component.literal("Nothing to paste").withStyle(ChatFormatting.RED));
				return;
			}
			// Someone else's text could let your friends in without you noticing.
			boolean opens = setup.friendsMenu && !MatchpointClient.settings().friendsMenu;
			MatchpointClient.use(Setups.use(setup));
			b.setMessage(Component.literal(opens ? "Pasted. Friends' menu is on" : "Pasted!").withStyle(opens ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
		}).bounds(x + 124, height - 26, 120, 20).tooltip(tip("Use a setup from text that you copied. This replaces everything you've chosen now.")).build());
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(x + 248, height - 26, 120, 20).build());
	}

	/** Asks once more before something is gone. */
	private Button sure(String label, String help, Runnable action, int width) {
		return Button.builder(Component.literal(label), b -> {
			if (!b.getMessage().getString().equals("Sure?")) {
				b.setMessage(Component.literal("Sure?").withStyle(ChatFormatting.RED));
				return;
			}
			action.run();
			rebuildWidgets();
		}).width(width).tooltip(help == null ? null : tip(help)).build();
	}

	private static Tooltip tip(String text) {
		return Tooltip.create(Component.literal(text));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
