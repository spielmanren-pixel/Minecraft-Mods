package dev.onebrain;

import net.minecraft.world.entity.player.Input;

/**
 * What one friend is holding down. A game without the mod only says when something starts, stops or happens,
 * so held mouse buttons are worked out from that. With the mod, it simply says.
 */
final class Inputs {
	/** A game that's mining reports in at least this often, even in the pause between two blocks. */
	private static final int MINING_GAP = 8;
	/** Right-clicking repeats every 4 ticks. An item that never starts being used counts as let go after this. */
	private static final int USE_GAP = 8;

	Input move = Input.EMPTY;
	private int attackClicks;
	private int useClicks;
	private boolean mining;
	private int minedAt;
	private boolean using;
	private int usedAt;
	private int now;
	private boolean exact;
	private boolean exactAttack;
	private boolean exactUse;
	private boolean clickedThisTick;
	private boolean usedThisTick;

	void clear() {
		move = Input.EMPTY;
		attackClicks = 0;
		useClicks = 0;
		mining = false;
		using = false;
		exactAttack = false;
		exactUse = false;
	}

	/** From a friend who has the mod. */
	void held(boolean attack, boolean use) {
		exact = true;
		exactAttack = attack;
		exactUse = use;
	}

	void mineStart() {
		if (!mining) {
			attackClick();
		}
		mining = true;
		minedAt = now;
	}

	void mineOn() {
		minedAt = now;
	}

	void mineStop() {
		mining = false;
	}

	/** Any swing. While mining, swings are just part of it. */
	void punch() {
		if (mining) {
			minedAt = now;
		} else {
			attackClick();
		}
	}

	/** Hitting something sends more than one packet, so only one click counts per tick. */
	void attackClick() {
		if (!clickedThisTick) {
			clickedThisTick = true;
			attackClicks++;
		}
	}

	void useClick(boolean mayHold) {
		if (!usedThisTick) {
			usedThisTick = true;
			useClicks++;
		}
		if (mayHold) {
			using = true;
			usedAt = now;
		}
	}

	void useStop() {
		using = false;
	}

	/** @param bodyUsing whether the body is really eating, drawing a bow and so on */
	void tick(boolean bodyUsing) {
		now++;
		clickedThisTick = false;
		usedThisTick = false;
		if (mining && now - minedAt > MINING_GAP) {
			mining = false;
		}
		if (bodyUsing) {
			usedAt = now;
		} else if (using && now - usedAt > USE_GAP) {
			using = false;
		}
	}

	boolean attackHeld() {
		return exact ? exactAttack : mining;
	}

	boolean useHeld() {
		return exact ? exactUse : using;
	}

	int takeAttackClicks() {
		int n = attackClicks;
		attackClicks = 0;
		return n;
	}

	int takeUseClicks() {
		int n = useClicks;
		useClicks = 0;
		return n;
	}
}
