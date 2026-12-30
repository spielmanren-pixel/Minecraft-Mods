package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Asks something important, with a button for every answer. */
final class Question extends Sheet {
	private record Answer(String label, String help, int tone, Runnable does) {
	}

	private final String text;
	private final List<Answer> answers = new ArrayList<>();

	Question(Screen parent, String title, String text) {
		super(parent, title);
		this.text = text;
	}

	/** The last one that's added is on the right. */
	Question answer(String label, String help, int tone, Runnable does) {
		answers.add(new Answer(label, help, tone, does));
		return this;
	}

	@Override
	int most() {
		return 360;
	}

	@Override
	int highest() {
		return 34 + new Still.Note(Math.min(width - 24, most()) - 28, Component.literal(text)).getHeight() + 14 + BAR;
	}

	@Override
	void fill() {
		addRenderableWidget(new Still.Note(room, Component.literal(text))).setPosition(left, top + 4);
		int each = (wide - 24 - (answers.size() - 1) * 5) / answers.size();
		for (int i = 0; i < answers.size(); i++) {
			Answer a = answers.get(i);
			bar(a.label, answers.size() - 1 - i, each, a.help, b -> {
				if (a.does == null) onClose();
				else a.does.run();
			}).tone(a.tone);
		}
	}
}
