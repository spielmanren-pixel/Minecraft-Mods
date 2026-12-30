package dev.matchpoint.client;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** Types an exact number for a slider. */
final class NumberScreen extends Sheet {
	private final int min, max, normal;
	private final String range;
	private final IntConsumer onDone;
	private String typed;
	private Flat ok;

	NumberScreen(Screen parent, String title, int min, int max, int now, int normal, IntFunction<String> text, IntConsumer onDone) {
		super(parent, title);
		this.min = min;
		this.max = max;
		this.normal = normal;
		this.range = min + " to " + max + (text.apply(max).equals("" + max) ? "" : " (" + text.apply(min) + " to " + text.apply(max) + ")");
		this.onDone = onDone;
		typed = "" + now;
	}

	@Override
	int most() {
		return 270;
	}

	@Override
	int highest() {
		return 120;
	}

	@Override
	String about() {
		return range;
	}

	@Override
	void fill() {
		Field box = addRenderableWidget(new Field(left, top + 2, room, 24, "Number", null, Glyph.PENCIL));
		box.setMaxLength(6);
		box.setValue(typed);
		box.setResponder(text -> {
			typed = text;
			ok.active = number() != null;
		});
		int each = (room - 10) / 3;
		bar("Cancel", 2, each, null, b -> onClose());
		bar("Default", 1, each, null, b -> box.setValue("" + normal));
		ok = bar("OK", 0, each, null, b -> done()).tone(Look.GOOD);
		setInitialFocus(box);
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
		back();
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
}
