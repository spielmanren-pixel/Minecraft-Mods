package dev.matchpoint.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/** Looks whether a screen is laid out well: nothing sticks out, and nothing lies on something else. */
public final class Neat {
	private Neat() {
	}

	/** What's wrong with it. Empty when nothing is. */
	public static List<String> problems(Screen screen) {
		List<String> wrong = new ArrayList<>();
		look(screen, 0, 0, screen.width, screen.height, wrong);
		return wrong;
	}

	private static void look(ContainerEventHandler in, int x0, int y0, int x1, int y1, List<String> wrong) {
		List<AbstractWidget> all = new ArrayList<>();
		boolean rolls = in instanceof Scroller;
		for (GuiEventListener child : in.children()) {
			if (!(child instanceof AbstractWidget w) || !w.isVisible() || w.getWidth() <= 0 || w.getHeight() <= 0) continue;
			if (w.getX() < x0 || w.getRight() > x1 || !rolls && (w.getY() < y0 || w.getBottom() > y1)) wrong.add(name(w) + " sticks out of " + x0 + ", " + y0 + " to " + x1 + ", " + y1);
			all.add(w);
			if (w instanceof Scroller inner) look(inner, w.getX() - 4, w.getY(), w.getRight() + 2, w.getBottom(), wrong);
		}
		for (int i = 0; i < all.size(); i++) for (int j = i + 1; j < all.size(); j++) {
			AbstractWidget a = all.get(i), b = all.get(j);
			// The poster is behind its buttons, and the tour lies over everything.
			if (meant(a) || meant(b)) continue;
			if (a instanceof Still && b instanceof Still && !(a instanceof Still.Words && b instanceof Still.Words)) continue;
			int wide = Math.min(right(a), right(b)) - Math.max(a.getX(), b.getX()), high = Math.min(a.getBottom(), b.getBottom()) - Math.max(a.getY(), b.getY());
			if (wide > 1 && high > 1) wrong.add(name(a) + " lies on " + name(b));
		}
	}

	private static boolean meant(AbstractWidget w) {
		return w instanceof Poster || w.getClass().getSimpleName().equals("Veil");
	}

	/** Words often have more room than they need. */
	private static int right(AbstractWidget w) {
		return w instanceof Still.Words words ? Math.min(w.getRight(), w.getX() + words.needs()) : w.getRight();
	}

	private static String name(AbstractWidget w) {
		String text = w.getMessage().getString();
		return w.getClass().getSimpleName() + " \"" + (text.length() > 40 ? text.substring(0, 40) + "..." : text) + "\" (" + w.getX() + ", " + w.getY() + ", " + w.getWidth() + " x " + w.getHeight() + ")";
	}
}
