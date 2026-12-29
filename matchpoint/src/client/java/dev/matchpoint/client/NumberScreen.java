package dev.matchpoint.client;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Types an exact number for a slider. */
class NumberScreen extends Screen {
	private final Screen parent;
	private final int min;
	private final int max;
	private final int normal;
	private final String range;
	private final IntConsumer onDone;
	private String typed;
	private Flat ok;

	NumberScreen(Screen parent, String title, int min, int max, int now, int normal, IntFunction<String> text, IntConsumer onDone) {
		super(Component.literal(title));
		this.parent = parent;
		this.min = min;
		this.max = max;
		this.normal = normal;
		this.range = min + " to " + max + (text.apply(max).equals("" + max) ? "" : " (" + text.apply(min) + " to " + text.apply(max) + ")");
		this.onDone = onDone;
		typed = "" + now;
	}

	@Override
	protected void init() {
		int x = width / 2 - 100, y = height / 2 - 45;
		addRenderableWidget(new Look.Window(x - 14, y - 12, 228, 100, 0, 0));
		addRenderableWidget(centered(title.copy().withStyle(ChatFormatting.YELLOW), y));
		addRenderableWidget(centered(Component.literal(range).withStyle(ChatFormatting.GRAY), y + 14));
		EditBox box = addRenderableWidget(new EditBox(font, x, y + 30, 200, 20, title));
		box.setMaxLength(6);
		box.setValue(typed);
		box.setResponder(text -> {
			typed = text;
			ok.active = number() != null;
		});
		ok = addRenderableWidget(Flat.builder(Component.literal("OK"), b -> done()).bounds(x, y + 56, 64, 20).tone(Look.GOOD).build());
		addRenderableWidget(Flat.builder(Component.literal("Default"), b -> box.setValue("" + normal)).bounds(x + 68, y + 56, 64, 20).build());
		addRenderableWidget(Flat.builder(Component.literal("Cancel"), b -> onClose()).bounds(x + 136, y + 56, 64, 20).build());
		setInitialFocus(box);
	}

	private StringWidget centered(Component text, int y) {
		int wide = font.width(text);
		return new StringWidget((width - wide) / 2, y, wide, 9, text, font);
	}

	private Integer number() {
		try {
			int number = Integer.parseInt(typed.trim());
			return number < min || number > max ? null : number;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void done() {
		Integer number = number();
		if (number == null) return;
		minecraft.gui.setScreen(parent);
		onDone.accept(number);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && !(getFocused() instanceof Flat)) {
			done();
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
