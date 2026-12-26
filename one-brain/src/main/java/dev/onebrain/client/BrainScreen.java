package dev.onebrain.client;

import dev.onebrain.Extra;
import dev.onebrain.Net;
import dev.onebrain.ReportCard;
import dev.onebrain.Settings;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The menu. Friends with the mod can look, and only the host can change anything. */
public final class BrainScreen extends Screen {
	enum Tab {
		MAIN("Main"), FUN("Fun Stuff"), REPORT("Report Card");

		final String title;

		Tab(String title) {
			this.title = title;
		}
	}

	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFB0B0B0;
	private static final int BLUE = 0xFF5CC8FF;
	private static final int WIDE = 310;
	private static final int ROW = 22;

	static Tab tab = Tab.MAIN;
	private static Net.Facts facts = new Net.Facts();
	/** Friends the host has ticked, in order. */
	private static final Set<String> chosen = new LinkedHashSet<>();
	private static final Set<String> met = new LinkedHashSet<>();
	private static boolean known;

	private int left;
	private int top;

	BrainScreen() {
		super(Component.literal("One Brain"));
		known = false;
		ask("look");
	}

	/** The world answers with everything the menu shows. */
	static void facts(Net.Facts next) {
		BrainScreen open = Minecraft.getInstance().gui.screen() instanceof BrainScreen screen ? screen : null;
		if (open != null && open.waiting > 0) {
			// Something's being dragged. Don't pull it out from under the mouse.
			next.settings = facts.settings;
		}
		facts = next;
		known = true;
		List<String> here = next.people.stream().map(Net.Person::id).toList();
		chosen.retainAll(here);
		met.retainAll(here);
		// Newcomers are picked by themselves while there's room.
		for (String id : here) {
			if (met.add(id) && !next.running && chosen.size() < next.settings.players - 1) {
				chosen.add(id);
			}
		}
		if (open != null) {
			if (open.waiting == 0) {
				open.rebuildWidgets();
			}
		} else if (!next.said.isEmpty() && Minecraft.getInstance().player != null) {
			Minecraft.getInstance().player.sendOverlayMessage(Component.literal(next.said).withColor(0xFF7070));
		}
	}

	private void ask(String what) {
		List<UUID> friends = chosen.stream().limit(facts.settings.players - 1).map(UUID::fromString).toList();
		ClientPlayNetworking.send(new Net.Ask(what, facts.settings.write(), friends));
	}

	private void changed() {
		ask("settings");
	}

	@Override
	protected void init() {
		left = (width - WIDE) / 2;
		top = Math.max(4, (height - 236) / 2);
		int x = left;
		for (Tab t : Tab.values()) {
			AbstractWidget button = add(Button.builder(Component.literal(t.title), b -> {
				tab = t;
				rebuildWidgets();
			}), x, top + 14, 102);
			button.active = tab != t;
			x += 104;
		}
		if (!known) {
			return;
		}
		switch (tab) {
			case MAIN -> main(top + 40);
			case FUN -> fun(top + 40);
			case REPORT -> add(Button.builder(Component.literal("Done"), b -> onClose()), left + 105, top + 212, 100);
		}
	}

	private AbstractWidget add(Button.Builder button, int x, int y, int w) {
		return addRenderableWidget(button.bounds(x, y, w, 20).build());
	}

	/** Greyed out for anyone who isn't the host. */
	private AbstractWidget host(AbstractWidget widget, String tip) {
		widget.active &= facts.boss;
		if (tip != null) {
			widget.setTooltip(Tooltip.create(Component.literal(tip)));
		}
		return widget;
	}

	private void main(int y) {
		Settings s = facts.settings;
		int half = 153;
		int right = left + 157;
		for (int n = 2; n <= 4; n++) {
			int players = n;
			AbstractWidget button = host(add(Button.builder(Component.literal(n + " players"), b -> {
				s.players = players;
				changed();
			}), left + (n - 2) * 104, y, 102), null);
			button.active &= s.players != n && !facts.running;
		}
		y += ROW;
		int step = 0;
		for (int i = 0; i < Settings.SWITCH_STEPS.length; i++) {
			if (Settings.SWITCH_STEPS[i] == s.switchSeconds) {
				step = i;
			}
		}
		slider(left, y, half, step, 0, Settings.SWITCH_STEPS.length - 1, i -> "Switch: " + time(Settings.SWITCH_STEPS[i]), i -> s.switchSeconds = Settings.SWITCH_STEPS[i],
				"How long everyone keeps their role");
		slider(right, y, half, s.countdown, 0, 30, i -> "Countdown: " + (i == 0 ? "none" : i + " sec"), i -> s.countdown = i, "The warning before a switch");
		y += ROW;
		toggle(left, y, half, "Random timing", s.randomTiming, on -> s.randomTiming = on, "Switches come as a surprise, from half to one and a half times the set time");
		host(add(Button.builder(Component.literal("Order: " + (s.randomOrder ? "Random" : "Take turns")), b -> {
			s.randomOrder = !s.randomOrder;
			changed();
		}), right, y, half), "Either way, everyone always gets a new role");
		y += ROW;
		toggle(left, y, half, "Swap on death", s.swapOnDeath, on -> s.swapOnDeath = on, "Everyone gets a new role when the body dies");
		host(add(Button.builder(Component.literal("Random events: " + s.often.title), b -> {
			s.often = Settings.Often.values()[(s.often.ordinal() + 1) % Settings.Often.values().length];
			changed();
		}), right, y, half), "How often the random fun stuff happens");
		y += ROW;
		Settings.Preset[] presets = Settings.Preset.values();
		for (int i = 0; i < presets.length; i++) {
			Settings.Preset preset = presets[i];
			host(add(Button.builder(Component.literal(preset.title), b -> {
				s.apply(preset, new Random());
				changed();
			}), left + i * 78, y, 76), "Changes everything except the number of players");
		}
		y += ROW + 12;
		friends(y);
		y = top + 212;
		if (facts.running) {
			host(add(Button.builder(Component.literal("Stop"), b -> ask("stop")), left, y, 100), null);
			host(add(Button.builder(Component.literal(facts.frozen ? "Go on without them" : "Swap Now"), b -> ask(facts.frozen ? "continue" : "swap")), left + 105, y, 100), null);
		} else {
			AbstractWidget start = host(add(Button.builder(Component.literal("Start"), b -> {
				ask("start");
				onClose();
			}), left, y, 100), null);
			start.active &= chosen.size() == s.players - 1;
			host(add(Button.builder(Component.literal("Reset"), b -> {
				s.apply(Settings.Preset.NORMAL, new Random());
				s.players = 3;
				changed();
			}), left + 105, y, 100), "Back to how it was when you got it");
		}
		add(Button.builder(Component.literal("Done"), b -> onClose()), left + 210, y, 100);
	}

	private void friends(int y) {
		int x = left;
		for (Net.Person person : facts.people.stream().limit(8).toList()) {
			boolean in = facts.running ? person.playing() : chosen.contains(person.id());
			AbstractWidget button = host(add(Button.builder(Component.literal((in ? "\u2714 " : "") + person.name()).withColor(in ? 0x6BE36B : 0xFFFFFF), b -> {
				if (!chosen.remove(person.id())) {
					chosen.add(person.id());
				}
				rebuildWidgets();
			}), x, y, 76), person.mod() ? "Has the mod too" : "Doesn't have the mod, and doesn't need it");
			button.active &= !facts.running && (in || chosen.size() < facts.settings.players - 1);
			x += 78;
			if (x >= left + WIDE) {
				x = left;
				y += ROW;
			}
		}
	}

	private void fun(int y) {
		Settings s = facts.settings;
		int i = 0;
		for (Extra extra : Extra.values()) {
			toggle(left + (i % 2) * 157, y + (i / 2) * ROW, 153, extra.title, s.has(extra), on -> s.set(extra, on), extra.about);
			i++;
		}
		add(Button.builder(Component.literal("Done"), b -> onClose()), left + 105, top + 212, 100);
	}

	private interface Set1 {
		void set(boolean on);
	}

	private void toggle(int x, int y, int w, String name, boolean on, Set1 set, String tip) {
		Component label = Component.literal(name + ": ").append(Component.literal(on ? "ON" : "OFF").withColor(on ? 0x6BE36B : 0xB0B0B0));
		host(add(Button.builder(label, b -> {
			set.set(!on);
			changed();
		}), x, y, w), tip);
	}

	private void slider(int x, int y, int w, int now, int least, int most, IntFunction<String> label, IntConsumer set, String tip) {
		host(addRenderableWidget(new Steps(x, y, w, now, least, most, label, set)), tip);
	}

	/** Only tells the world once it's let go. */
	private final class Steps extends AbstractSliderButton {
		private final int least;
		private final int most;
		private final IntFunction<String> label;
		private final IntConsumer set;

		Steps(int x, int y, int w, int now, int least, int most, IntFunction<String> label, IntConsumer set) {
			super(x, y, w, 20, Component.literal(label.apply(now)), (now - least) / (double) (most - least));
			this.least = least;
			this.most = most;
			this.label = label;
			this.set = set;
		}

		private int now() {
			return least + (int) Math.round(value * (most - least));
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(label.apply(now())));
		}

		@Override
		protected void applyValue() {
			set.accept(now());
			waiting = 8;
		}
	}

	/** Ticks until slider changes are sent, so dragging doesn't send dozens. */
	private int waiting;

	@Override
	public void tick() {
		if (waiting > 0 && !isDragging() && --waiting == 0) {
			changed();
		}
	}

	@Override
	public void onClose() {
		if (waiting > 0) {
			waiting = 0;
			changed();
		}
		super.onClose();
	}

	static String time(int seconds) {
		if (seconds == Settings.NEVER) {
			return "never";
		}
		return seconds < 60 ? seconds + " sec" : seconds % 60 == 0 ? seconds / 60 + " min" : seconds / 60 + " min " + seconds % 60;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		g.centeredText(font, title, width / 2, top + 2, BLUE);
		if (!known) {
			g.centeredText(font, "Asking the host...", width / 2, height / 2, GRAY);
			return;
		}
		if (tab == Tab.MAIN) {
			String who = facts.running ? facts.frozen ? "Someone left. The body is safe until they're back" : "Playing now"
					: facts.people.isEmpty() ? "Nobody else is here yet. Open your world to friends" : "Friends in the body: " + chosen.size() + " of " + (facts.settings.players - 1);
			g.text(font, who, left, top + 40 + 5 * ROW + 1, facts.people.isEmpty() ? GRAY : WHITE);
			String said = !facts.said.isEmpty() ? facts.said : facts.boss ? "" : "Only the host can change these";
			g.centeredText(font, said, width / 2, top + 201, 0xFFFF7070);
		} else if (tab == Tab.REPORT) {
			int y = top + 46;
			if (facts.awards.isEmpty()) {
				g.centeredText(font, "No awards yet. Go and mess something up!", width / 2, y, GRAY);
			}
			for (ReportCard.Award award : facts.awards) {
				g.text(font, award.title(), left, y, 0xFFFFE066);
				g.text(font, award.winner(), left + 130, y, WHITE);
				g.text(font, award.why(), left + 130, y + 10, GRAY);
				y += 25;
			}
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
