package dev.onebrain;

/** The fun stuff. Each can be on or off. */
public enum Extra {
	SWAP_WHEN_HURT("Swap when hurt", "Losing 3 or more hearts at once shuffles the roles"),
	MYSTERY_ROLES("Mystery roles", "Nobody is told their new role"),
	HICCUPS("Hiccups", "Random little jumps"),
	BUTTERFINGERS("Butterfingers", "Sometimes drops what's in your hand"),
	DIZZY_SWITCH("Dizzy switch", "The screen wobbles after a swap"),
	SNEEZE("Sneeze", "A sneeze knocks the body backward"),
	SLEEPWALKING("Sleepwalking", "The body wanders off by itself for 3 seconds"),
	OPPOSITE_DAY("Opposite day", "Walking is backward for 15 seconds"),
	MUTINY("Mutiny", "Players can vote to swap right now with /onebrain mutiny"),
	LUCKY_SWAP("Lucky swap", "Each swap brings a gift or a curse for 60 seconds"),
	GROWTH_SPURT("Growth spurt", "The body changes size on every swap"),
	SUGAR_RUSH("Sugar rush", "Sweet food gives super speed, then a crash"),
	DOUBLE_AGENT("Double agent", "One player secretly gets a sabotage mission each round");

	public final String title;
	public final String about;

	Extra(String title, String about) {
		this.title = title;
		this.about = about;
	}

	/** Happens by itself at random times. */
	public boolean random() {
		return switch (this) {
			case HICCUPS, BUTTERFINGERS, SNEEZE, SLEEPWALKING, OPPOSITE_DAY -> true;
			default -> false;
		};
	}
}
