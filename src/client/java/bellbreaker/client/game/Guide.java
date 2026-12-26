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
	private static final String[] GOALS = {"Find the bell and ring it", "Hold out until it is quiet", "The next bell is on top of the stacks", "Hold out until it is quiet", "The last bell is past the dry mile",
		"Hold out until it is quiet", "Head for the gate", "Bring it down", "Go through the gate"};

	private final Set<String> told = new HashSet<>();
	private String line = "";
	private float left, quiet = 1.5f, stuck, wait = PATIENCE, best, below, hiding;
	private int stage = -1, sacs, wasLeft;
	/** What the player has done without being told, and which kind of creature has hurt them. */
	boolean glided, dashed, threw;
	int hurtBy = -1;

	/** The line on screen, or nothing. */
	public String line() {
		return left > 0 ? line : "";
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

	void step(float dt, Game g, Audio audio) {
		Figure me = g.hero.figure;
		glided |= me.gliding;
		dashed |= me.dashing;
		if (g.moment() != 0) {
			left = 0;
			quiet = 0.8f;
			return;
		}
		left -= dt;
		if (left <= 0) quiet -= dt;
		if (g.stage != stage) {
			stage = g.stage;
			best = -999;
			stuck = sacs = 0;
			wait = PATIENCE;
			if (g.down() <= 0) say(stage == 0 && g.round > 0 ? "Round " + (g.round + 1) + ". They have got used to you" : GOALS[stage], 5);
			return;
		}
		if (g.down() > 0) {
			left = 0;
			return;
		}
		tips(dt, g, me);
		leftovers(dt, g, me, audio);
		nudge(dt, g, me, audio);
	}

	private void tips(float dt, Game g, Figure me) {
		Options o = Minecraft.getInstance().options;
		boolean calm = g.foes.all.isEmpty(), first = g.round == 0;
		float x = me.pos.x;
		if (g.dodgeAge < 1) once("dodge", true, "Clean dodge. Your next throw goes straight through");
		if (first && stage == 0) {
			if (once("glide", !glided && g.played > 5, "Jump twice, then hold " + key(o.keyJump) + " to glide")) return;
			if (once("stone", !threw && g.played > 14, key(o.keyUse) + " pulls up a stone, " + key(o.keyAttack).toLowerCase(java.util.Locale.ROOT) + " throws it")) return;
			if (once("dash", !dashed && !calm, key(o.keyShift) + " to dash. Nothing can touch you while you do")) return;
		}
		if (stage == 0) once("ring", calm && x > 92 && g.beside(0), "Hit the bell with a stone");
		once("hard", threw && stage >= 1 && calm, "Hold " + key(o.keyAttack).toLowerCase(java.util.Locale.ROOT) + " to throw harder");
		once("pit", stage == 2 && g.holeCooldown <= 0, "New: " + key(o.keyDrop) + " opens a pit in the air that drags things in");
		once("slow", stage == 4 && g.slowCooldown <= 0, "New: " + key(o.keySwapOffhand) + " slows everything except you");
		once("slam", stage == 6, "New: jump, look down and press " + key(o.keyShift) + " to slam");
		once("pieces", stage == 2 && calm && g.found == 0 && x > 125, "Pieces of home fell down here too. Listen for them");
		// About a creature: only after it has got somebody.
		once("spit", hurtBy == Foe.LOBBER, "You can catch what they spit. Thrown back it hits harder and heals you");
		once("shell", hurtBy == Foe.SHELLBACK, "Shields stop plain stones. Get behind them, or throw back a caught one");
		once("kite", hurtBy == Foe.KITE, "Dash as a flier dives and it hits the ground");
		once("burst", hurtBy == Foe.BURSTER, "The swollen ones burst. Hit them while they are near the others");
		once("bull", hurtBy == Foe.BULL, "Let the big one run into a wall, then get behind it");
		if (stage == 7 && g.foes.boss != null) {
			once("legs", g.foes.boss.state() == Walker.FIGHT, "Hit the swellings on its legs");
			once("belly", g.foes.boss.state() == Walker.KNEEL, "Now, the belly");
		}
		below = stage == 3 && me.pos.y < 84 ? below + dt : 0;
		once("draught", below > 5, "Glide into the rising dust to get back up");
	}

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
