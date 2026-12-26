package dev.onebrain;

import java.util.List;
import java.util.stream.Collectors;

/** A named bundle of controls. */
public record Role(String name, int color, List<Part> parts) {
	static Role of(String name, int color, Part... parts) {
		return new Role(name, color, List.of(parts));
	}

	public int mask() {
		return Part.mask(parts);
	}

	public String controls() {
		return parts.stream().map(p -> p.label).collect(Collectors.joining(", "));
	}

	/** Fits on screen in big letters. The full list is always above the hotbar. */
	public String shortControls() {
		return parts.size() <= 2 ? controls() : parts.get(0).label + ", " + parts.get(1).label + "...";
	}
}
