package dev.matchpoint.client;

import dev.matchpoint.Options;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Finds a setting by a word, on any tab. A click opens its tab with the setting picked out, so nobody has to
 * remember where something lives. Ctrl+F in the panel opens it.
 */
class FindScreen extends Screen {
	private static final int ROW = 22;
	private static String typed = "";

	private final MatchpointScreen parent;
	private final List<Flat> results = new ArrayList<>();
	private EditBox box;
	private StringWidget none;

	private record Found(int tab, String label, String value, String where, String help) {
	}

	FindScreen(MatchpointScreen parent) {
		super(Component.literal("Find a setting"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int w = Math.min(320, width - 16);
		int left = (width - w) / 2;
		addRenderableWidget(new Look.Window(left - 8, 2, w + 16, height - 4, 0, 30));
		addRenderableWidget(new StringWidget(left, 8, w, 12, title.copy().withStyle(ChatFormatting.YELLOW), font));
		box = new EditBox(font, left, 24, w, 20, Component.literal("Find a setting"));
		box.setMaxLength(40);
		box.setHint(Component.literal("Such as hearts, border or teams. Enter opens the first").withStyle(EditBox.SEARCH_HINT_STYLE));
		box.setValue(typed);
		box.setResponder(text -> {
			typed = text;
			show();
		});
		addRenderableWidget(box);
		setInitialFocus(box);
		none = addRenderableWidget(new StringWidget(left, 52, w, 12, Component.empty(), font));
		addRenderableWidget(Flat.builder(Component.literal("Back"), b -> onClose()).bounds(width / 2 - 75, height - 26, 150, 20).build());
		show();
	}

	/** Every setting that's on a tab right now, with the words that find it. */
	private static List<Found> all() {
		Settings s = MatchpointClient.settings();
		List<Found> found = new ArrayList<>();
		for (int i = 0; i < Options.PAGES.size(); i++) {
			if (i == MatchpointScreen.OWNER_TAB && !MatchpointClient.state.allowed) continue;
			Options.Page page = Options.PAGES.get(i);
			for (Options.Section section : page.sections()) {
				for (Options.Option option : section.shown(s)) {
					if (option instanceof Options.Note) continue;
					String label = option.label(s);
					if (label == null || label.isBlank()) continue;
					String value;
					try {
						value = option instanceof Options.Special ? "" : option.value(s);
					} catch (RuntimeException e) {
						value = "";
					}
					found.add(new Found(i, label, value == null ? "" : value, page.title() + " > " + section.title(), option.help()));
				}
			}
		}
		return found;
	}

	private void show() {
		results.forEach(this::removeWidget);
		results.clear();
		String words = typed.strip().toLowerCase(Locale.ROOT);
		if (words.isEmpty()) {
			none.setMessage(Component.literal("Type a word to find it on any page.").withStyle(ChatFormatting.GRAY));
			return;
		}
		int w = Math.min(320, width - 16);
		int left = (width - w) / 2;
		int room = Math.max(1, (height - 52 - 34) / ROW);
		List<Found> matches = all().stream().filter(f -> matches(f, words)).sorted(java.util.Comparator.comparingInt((Found f) -> f.label().toLowerCase(Locale.ROOT).contains(words) ? 0 : 1)).toList();
		none.setMessage(matches.isEmpty() ? Component.literal("Nothing found for \"" + typed.strip() + "\"").withStyle(ChatFormatting.GRAY)
			: matches.size() > room ? Component.literal(matches.size() + " found, showing " + room + ". Type more to narrow it down.").withStyle(ChatFormatting.GRAY) : Component.empty());
		int y = 52 + (matches.isEmpty() || matches.size() > room ? 14 : 0);
		for (Found f : matches.subList(0, Math.min(matches.size(), room))) {
			if (y + 20 > height - 32) break;
			Component text = Component.literal(f.label() + (f.value().isEmpty() ? "" : ": ")).append(Component.literal(f.value()).withStyle(ChatFormatting.AQUA)).append(Component.literal("  " + f.where()).withStyle(ChatFormatting.DARK_GRAY));
			Flat button = Flat.builder(text, b -> {
				minecraft.gui.setScreen(parent);
				parent.jumpTo(f.tab(), f.label());
			}).bounds(left, y, w, 20).tooltip(MatchpointScreen.tooltip(f.help())).build();
			results.add(addRenderableWidget(button));
			y += ROW;
		}
	}

	/** Every word has to be in the name, where it is, or its explanation. */
	private static boolean matches(Found f, String words) {
		String hay = (f.label() + " " + f.where() + " " + (f.help() == null ? "" : f.help())).toLowerCase(Locale.ROOT);
		for (String word : words.split("\\s+")) if (!hay.contains(word)) return false;
		return true;
	}

	/** Enter opens the first one found, so typing a word and pressing Enter is enough. */
	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event.isConfirmation() && !results.isEmpty()) {
			results.getFirst().press();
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
		minecraft.gui.setScreen(parent);
	}
}
