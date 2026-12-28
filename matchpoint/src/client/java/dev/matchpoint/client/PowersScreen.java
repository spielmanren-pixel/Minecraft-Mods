package dev.matchpoint.client;

import dev.matchpoint.Limit;
import dev.matchpoint.State;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The owner's powers on a screen of their own, so the Owner tab stays short. Buttons come in small groups with a
 * heading, four to a line, and the screen follows along when something changes in the game.
 */
abstract class PowersScreen extends Screen {
	static final int SMALL = 72;
	static final int HALF = SMALL * 2 + 4;
	static final int WIDE = SMALL * 4 + 12;
	private static final int TOP = 26;
	private static final int BOTTOM = 34;

	final MatchpointScreen parent;
	private ScrollableLayout scroll;
	private String shown = "";
	private int ticks;

	PowersScreen(MatchpointScreen parent, String title) {
		super(Component.literal(title));
		this.parent = parent;
	}

	/** Everything on the screen, top to bottom. */
	abstract void build(Rows rows);

	/** Whatever should make the screen draw itself again when it changes. */
	abstract String showing();

	@Override
	protected void init() {
		shown = showing() + "|" + MatchpointClient.state.again;
		GridLayout content = new GridLayout().spacing(4);
		build(new Rows(content.createRowHelper(4)));
		scroll = new ScrollableLayout(minecraft, content, Math.max(40, height - TOP - BOTTOM));
		scroll.arrangeElements();
		FrameLayout.alignInRectangle(scroll, new ScreenRectangle(0, TOP, width, height - TOP - BOTTOM), 0.5F, 0F);
		scroll.visitWidgets(this::addRenderableWidget);
		addRenderableWidget(new StringWidget(0, 8, width, 12, title.copy().withStyle(ChatFormatting.YELLOW), font));
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(width / 2 - 75, height - 26, 150, 20).build());
		// The last power one click away, whatever page it was on.
		String again = MatchpointClient.state.again;
		if (again != null && !again.isEmpty() && width >= 400) {
			addRenderableWidget(Button.builder(Component.literal("Again: " + again).withStyle(ChatFormatting.GREEN), b -> MatchpointScreen.power("again", null, null))
				.bounds(width / 2 + 79, height - 26, Math.min(150, width / 2 - 83), 20).tooltip(MatchpointScreen.tooltip("Does your last power once more, the same way: " + again)).build());
		}
	}

	@Override
	public void tick() {
		if (!MatchpointClient.state.allowed) {
			onClose();
			return;
		}
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		if (!(showing() + "|" + MatchpointClient.state.again).equals(shown) && !typing() && !MatchpointScreen.armed()) {
			double at = scroll.getScrollAmount();
			rebuildWidgets();
			scroll.setScrollAmount(at);
		}
	}

	/** Whether keys go into a text box now, which a redraw would take away. */
	private boolean typing() {
		GuiEventListener focused = getFocused();
		while (focused instanceof ContainerEventHandler container && container.getFocused() != null) focused = container.getFocused();
		return focused instanceof EditBox;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	// Pieces

	Button power(String label, String help, String what, String player) {
		return power(label, help, what, player, null);
	}

	Button power(String label, String help, String what, String player, String text) {
		return Button.builder(Component.literal(label), b -> MatchpointScreen.power(what, player, text)).width(SMALL).tooltip(MatchpointScreen.tooltip(help)).build();
	}

	static final List<String> BOOSTS = List.of("speed", "strength", "jump", "invisible");
	static final List<String> BOOST_NAMES = List.of("Speed", "Strength", "Jump boost", "Invisible");
	static final List<String> BOOST_HELP = List.of("Run faster.", "Hit harder.", "Jump higher.", "Nobody can see them, except what they hold and wear.");

	/** An effect that stays until it's turned off. Green while it's on. */
	Button boost(int i, boolean on, String player, String who) {
		Component label = Component.literal(BOOST_NAMES.get(i) + ": ").append(Component.literal(on ? "On" : "Off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		return Button.builder(label, b -> MatchpointScreen.power("boost", player, BOOSTS.get(i))).width(HALF)
			.tooltip(MatchpointScreen.tooltip(BOOST_HELP.get(i) + " It stays on for " + who + " until you turn it off, also after dying.")).build();
	}

	/** Stops or allows one thing. Red while it's stopped. */
	Button limit(Limit limit, boolean stopped, String help, String player) {
		Component label = Component.literal(limit.label + ": ").append(Component.literal(stopped ? "Stopped" : "Allowed").withStyle(stopped ? ChatFormatting.RED : ChatFormatting.GREEN));
		return Button.builder(label, b -> MatchpointScreen.power("limit", player, limit.name())).width(HALF).tooltip(MatchpointScreen.tooltip(help)).build();
	}

	AbstractWidget toggle(String label, boolean value, String help, Consumer<Boolean> onChange) {
		return CycleButton.onOffBuilder(value).withTooltip(v -> MatchpointScreen.tooltip(help)).create(0, 0, HALF, 20, Component.literal(label), (b, v) -> {
			onChange.accept(v);
			MatchpointClient.saveSettings();
		});
	}

	static List<State.PlayerInfo> others() {
		return MatchpointClient.state.players.stream().filter(p -> !p.owner).toList();
	}

	/** Four small buttons to a line, with headings and notes across the whole width. */
	final class Rows {
		private final GridLayout.RowHelper helper;
		/** Cells used in the line being filled. */
		private int used;

		Rows(GridLayout.RowHelper helper) {
			this.helper = helper;
		}

		private void add(LayoutElement element, int cells) {
			if (used + cells > 4) end();
			helper.addChild(element, cells);
			used = (used + cells) % 4;
		}

		/** Fills up the rest of the line, so the next thing starts on a new one. */
		private void end() {
			while (used != 0) {
				helper.addChild(new StringWidget(SMALL, 20, Component.empty(), font));
				used = (used + 1) % 4;
			}
		}

		void label(String text) {
			end();
			add(new StringWidget(WIDE, 11, Component.literal(text).withStyle(ChatFormatting.YELLOW), font), 4);
		}

		void note(String text) {
			end();
			add(new MultiLineTextWidget(Component.literal(text).withStyle(ChatFormatting.GRAY), font).setMaxWidth(WIDE), 4);
		}

		void small(AbstractWidget widget) {
			add(widget, 1);
		}

		void half(AbstractWidget widget) {
			add(widget, 2);
		}

		void cells(LayoutElement element, int cells) {
			add(element, cells);
		}
	}
}
