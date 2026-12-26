package dev.onebrain;

import java.util.List;

import static dev.onebrain.Part.*;

/** Who controls what, for each number of players. */
public final class Roles {
	private static final int GREEN = 0x6BE36B;
	private static final int BLUE = 0x5CC8FF;
	private static final int ORANGE = 0xFFB347;
	private static final int PINK = 0xFF7AC6;

	private static final List<Role> TWO = List.of(
			Role.of("Body", GREEN, WALK, SPRINT, JUMP, SNEAK, HOTBAR, USE),
			Role.of("Brain", BLUE, LOOK, ATTACK, INVENTORY));
	private static final List<Role> THREE = List.of(
			Role.of("Legs", GREEN, WALK, SPRINT, JUMP, SNEAK),
			Role.of("Head", BLUE, LOOK, ATTACK),
			Role.of("Hands", ORANGE, HOTBAR, USE, INVENTORY));
	private static final List<Role> FOUR = List.of(
			Role.of("Legs", GREEN, WALK, SPRINT),
			Role.of("Head", BLUE, LOOK, JUMP, SNEAK),
			Role.of("Right Arm", PINK, ATTACK, HOTBAR),
			Role.of("Left Arm", ORANGE, USE, INVENTORY));

	private Roles() {
	}

	public static List<Role> of(int players) {
		return switch (players) {
			case 2 -> TWO;
			case 3 -> THREE;
			case 4 -> FOUR;
			default -> throw new IllegalArgumentException("One Brain is for 2 to 4 players, not " + players);
		};
	}
}
