package bellbreaker.client.game;

import bellbreaker.Foe;
import bellbreaker.Walker;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.joml.Vector3f;

/**
 * Says what to do next, once, and then leaves people alone. Tips come up one time each, when they matter and only if the
 * player has not worked it out already. Somebody who gets nowhere for a good while hears the next bell and sees the goal again.
 */
public final class Guide {
	/** Seconds without getting anywhere before a nudge, and between nudges. */
	private static final float PATIENCE = 50, AGAIN = 75;
	private static final String[] GOALS = {"Find the bell and ring it", "Something heard that. Finish them all off", "The next bell is on top of the stacks", "Finish them all off", "The last bell is past the dry mile",
		"Finish them all off", "All three have rung. Head for the gate", "Bring it down", "Go through the gate"};

	private final Set<String> told = new HashSet<>();
	/** What the bells give, and the stage from which each may be had. None of them works before its line has been on screen. */
	private static final String[] GIFTS = {"slam", "pit", "slow"};
	private static final int[] FROM = {1, 2, 4};
	private String line = "", next = "";
	private float left, quiet = 1.5f, stuck, wait = PATIENCE, best, below, hiding;
	private int stage = -1, sacs, wasLeft;
	/** What the player has done without being told, and which kind of creature has hurt them. */
	boolean glided, dashed, threw;
	int hurtBy = -1;
	/** Seconds left of showing the way to the goal. */
	float marker;
	/** Seconds since a fight was won. */
	float won = 99;

	/** The line on screen, or nothing. */
	public String line() {
		return left > 0 ? line : "";
	}

	/** Whether something the bells give is theirs yet. */
	public boolean knows(String gift) {
		for (int i = 0; i < GIFTS.length; i++) if (GIFTS[i].equals(gift)) return stage >= FROM[i] && told.contains(gift);
		return false;
	}

	/** Introduces whatever has been earned but not mentioned yet. */
	private boolean gift() {
		Options o = Minecraft.getInstance().options;
		for (int i = 0; i < GIFTS.length; i++) {
			if (stage < FROM[i] || !told.add(GIFTS[i])) continue;
			say(switch (i) {
				case 0 -> "New: jump, look down and press " + key(o.keyShift) + " to slam. The higher, the harder. It flips shields onto their backs";
				case 1 -> "New: " + key(o.keyDrop) + " opens a pit that tears apart whatever it drags in. It costs souls, like healing";
				default -> "New: " + key(o.keySwapOffhand) + " spends souls to slow everything except you and your friends";
			}, 6.5f);
			return true;
		}
		return false;
	}

	/** Seconds since the player last got anywhere, for tests. */
	public float stuck() {
		return stuck;
	}

	private void say(String s, float seconds) {
		line = s;
		left = seconds;
		quiet = 3;
	}

	/** Says something the first time it is asked to, and never again. */
	private boolean once(String id, boolean when, String s) {
		if (!when || left > 0 || quiet > 0 || !told.add(id)) return false;
		say(s, Math.max(3.5f, 1.8f + s.length() * 0.06f));
		return true;
	}

	/** The bell was hit while it would not answer. */
	void tooBusy() {
		if (left <= 0) say("It won't ring with those things around", 3.5f);
	}

	void noSouls() {
		if (left <= 0) say("Not enough souls. Fight for more", 3);
	}

	void cannotHeal(Game g) {
		if (g.health() < g.mostHealth() && g.soul() < bellbreaker.Story.SPEND) noSouls();
	}

	/** Reached for a stone where there is none. */
	void empty() {
		if (left <= 0) say(told.add("empty") ? "No loose stone there. Look for ones lying on the ground" : "No loose stone there", 3);
	}

	void step(float dt, Game g, Audio audio) {
		Figure me = g.hero.figure;
		glided |= me.gliding;
		dashed |= me.dashing;
		won += dt;
		if (g.moment() != 0) {
			left = marker = 0;
			quiet = 0.8f;
			return;
		}
		left -= dt;
		marker -= dt;
		if (g.hero.turned != 0 && left <= 0) say(g.won ? "That was the last of it. The rest of the canyon is yours" : g.hero.turned > 0 && g.stage % 2 == 0 ? "The wind won't let you past. Ring the bell first" : "The wind won't let you out until this is over", 3.5f);
		if (left <= 0) quiet -= dt;
		if (g.stage != stage) {
			if (stage >= 0 && stage % 2 == 1 && g.stage == stage + 1 && g.stage < 8) {
				won = 0;
				audio.once("toll", 0.5f, 1.35f);
			}
			stage = g.stage;
			marker = stage % 2 == 0 && !g.won ? won < 1 ? 14 : 10 : 0;
			best = -999;
			stuck = sacs = 0;
			wait = PATIENCE;
			next = g.won ? "" : GOALS[stage];
			left = 0;
			if (next.isEmpty() || g.down() > 0 || gift()) return;
			say(next, 5);
			next = "";
			return;
		}
		if (g.down() > 0) {
			left = 0;
			return;
		}
		if (left <= 0 && !gift() && !next.isEmpty()) {
			say(next, 5);
			next = "";
		}
		tips(dt, g, me);
		leftovers(dt, g, me, audio);
		if (g.won) once("won", true, g.found == 511 ? "The canyon is quiet now. Stay as long as you like" : "The canyon is quiet now. Stay as long as you like, there are still pieces of home out here");
		else nudge(dt, g, me, audio);
	}

	private void tips(float dt, Game g, Figure me) {
		Options o = Minecraft.getInstance().options;
		boolean calm = g.foes.all.isEmpty();
		float x = me.pos.x;
		if (g.dodgeAge < 1) once("dodge", true, "Clean dodge. Your next throw goes straight through");
		if (stage == 0) {
			if (once("glide", !glided && g.played > 5, "Jump twice, then hold " + key(o.keyJump) + " to glide")) return;
			if (once("stone", !threw && g.played > 14, key(o.keyUse) + " picks up a loose stone, " + key(o.keyAttack).toLowerCase(java.util.Locale.ROOT) + " throws it")) return;
			if (once("dash", !dashed && !calm, key(o.keyShift) + " to dash. Nothing can touch you while you do")) return;
		}
		if (stage == 0) once("ring", calm && x > 92 && g.beside(0), "Hit the bell with a stone");
		once("hard", threw && g.played > 20, "Hold " + key(o.keyAttack).toLowerCase(java.util.Locale.ROOT) + " for a full throw. It hits three times as hard and goes straight through");
		once("pieces", stage == 2 && calm && g.found == 0 && x > 125, "Pieces of home fell down here too. Listen for them");
		once("heal", g.health() < g.mostHealth() && g.soul() >= bellbreaker.Story.SPEND, "You have souls to spend. Stand still and hold " + key(o.keyInventory) + " to heal");
		// About a creature: only after it has got somebody.
		once("spit", hurtBy == Foe.LOBBER, "You can catch what they spit. Thrown back it hits harder and is worth twice the souls");
		once("shell", hurtBy == Foe.SHELLBACK, "Shields stop plain stones. Slam next to them, or throw back a caught one");
		once("kite", hurtBy == Foe.KITE, "Dash as a flier dives and it hits the ground");
		once("burst", hurtBy == Foe.BURSTER, "The swollen ones burst. Hit them while they are near the others");
		once("delve", hurtBy == Foe.DELVER, "When the ground heaves, move, or slam it out of there");
		once("bull", hurtBy == Foe.BULL, "Let the big one run into a wall, then get behind it");
		if (stage == 7 && faced && g.foes.boss == null && g.foes.dying < 0 && left <= 0) {
			faced = false;
			say("It is whole again. So are you, and a little tougher", 4);
		}
		faced = stage == 7 && (faced || g.foes.boss != null);
		if (stage == 7 && g.foes.boss != null) {
			once("call", g.foes.all.size() > 3, "It roars for help. What comes is worth souls");
			once("legs", g.foes.boss.state() == Walker.FIGHT, "Hit the swellings on its legs");
			once("belly", g.foes.boss.state() == Walker.KNEEL, "Now, the belly");
		}
		below = stage == 3 && me.pos.y < 84 ? below + dt : 0;
		once("draught", below > 5, "Glide into the rising dust to get back up");
	}

	/** The last fight has been going on. */
	private boolean faced;

	/** The last one or two of a wave can be hard to find. After a while one of them gives itself away. */
	private void leftovers(float dt, Game g, Figure me, Audio audio) {
		int n = g.foes.all.size();
		hiding = stage % 2 == 1 && stage < 7 && n > 0 && n < 3 && n == wasLeft ? hiding + dt : 0;
		wasLeft = n;
		if (hiding < 30 || left > 0) return;
		hiding = 8;
		Foes.View v = g.foes.all.values().iterator().next();
		Vector3f d = new Vector3f(v.pos).sub(me.pos);
		if (d.length() > 12) d.normalize(12);
		audio.at("hiss", d.add(me.pos), g.scene.camera, 0.8f, 0.8f, 40);
		if (told.add("left")) say("There is still something out there", 4);
	}

	/** Getting anywhere means further along, or a fight that is still moving. */
	private void nudge(float dt, Game g, Figure me, Audio audio) {
		boolean boss = stage == 7 && g.foes.boss != null;
		int mask = boss ? g.foes.boss.sacs() * 8 + g.foes.boss.state() : 0;
		float far = me.pos.x + (stage == 2 ? 0.8f * me.pos.y : 0); // up counts too, on the stacks
		boolean busy = !boss && (stage % 2 == 1 && below < 40 || g.fighting());
		if (far > best + 6 || mask != sacs || busy) {
			best = Math.max(best, far);
			sacs = mask;
			stuck = 0;
			wait = PATIENCE;
			return;
		}
		stuck += dt;
		if (stuck < wait || left > 0) return;
		wait = stuck + AGAIN;
		say(boss ? g.foes.boss.state() == Walker.KNEEL ? "Now, the belly" : "Hit the swellings on its legs" : below > 0 ? "Glide into the rising dust to get back up" : stage < 6 && g.beside(stage / 2) ? "Hit the bell with a stone" : GOALS[stage], 4.5f);
		marker = 8;
		Vector3f to = g.goal();
		if (to == null || boss) return;
		// It sounds from where it is, however far that may be.
		Vector3f d = new Vector3f(to).sub(me.pos);
		if (d.length() > 14) d.normalize(14);
		audio.at("bell", d.add(me.pos), g.scene.camera, 0.55f, 0.9f, 60);
	}

	static String key(KeyMapping k) {
		String s = k.getTranslatedKeyMessage().getString();
		if (s.endsWith(" Button")) s = s.substring(0, s.length() - 7) + " click";
		return s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s;
	}
}
