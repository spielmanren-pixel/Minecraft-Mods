package io.github.somethingsoff;

/** One prank. {@code act} returns false if it can't happen right now (say, no sheep nearby), and another is picked. */
public record Prank(String id, int level, Kind kind, String text, Act act) {
	@FunctionalInterface
	public interface Act {
		boolean go(Ctx c);
	}
}
