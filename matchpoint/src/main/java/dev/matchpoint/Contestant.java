package dev.matchpoint;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Someone playing this round, and everything the round remembers about them. */
final class Contestant {
	/** Sides that a goal makes by itself. */
	enum Camp {
		SURVIVORS("Survivors", false), INFECTED("Infected", true), DEFENDERS("Everyone", false), RUNNERS("Runners", false), TAGGERS("Taggers", true),
		HIDERS("Hiders", false), SEEKERS("Seekers", true), INNOCENTS("Innocents", false), MURDERERS("The murderer", true);

		final String label;
		/** The side that goes after the other one. */
		final boolean hunts;

		Camp(String label, boolean hunts) {
			this.label = label;
			this.hunts = hunts;
		}

		ChatFormatting color() {
			return hunts ? ChatFormatting.RED : ChatFormatting.GREEN;
		}
	}

	final UUID id;
	final String name;
	int team = -1;
	int lives;
	int kills;
	/** Hearts taken with the heart steal twist this life. */
	int stolenHearts;
	int streak;
	/** Tick they were knocked out, or -1 while still in. */
	int outAt = -1;
	/** Just respawned, so nobody can hurt them until this tick. */
	int safeUntil;
	/** Help for being behind: hearts or percent, depending on the settings. */
	int help;
	/** Health a moment ago, so a killing blow counts for what it really took. */
	float health;
	int deaths;
	int bestStreak;
	/** Damage done to others this round, in half hearts. */
	float dealt;
	Camp camp;
	int infectedAt = -1;
	/** Weapons finished in an arms race. */
	int level;
	/** Kills with the current weapon in an arms race. */
	int levelKills;
	/** Kills since coming back, for the twist that makes you grow. */
	int grown;
	/** Hits taken since coming back, for the twist that makes you shrink. */
	int shrunk;
	/** When they last got golden hearts from the twist. */
	int lastGold;
	/** How many lucky blocks they've had this round. */
	int lucky;
	boolean king;
	/** Who this assassin is after. */
	UUID target;
	/** Who took them out last, for a revenge shout-out. */
	UUID nemesis;
	/** Watching until this tick before coming back, or 0. */
	int backAt;
	String loadout;
	List<ItemStack> gear = List.of();
	boolean ready;
	Vec3 spot;
	float yaw;
	Vec3 diedAt;
	/** Damage done to each other player since they last came back, for the recap when one of them gets you. */
	final java.util.Map<UUID, Float> dealtTo = new java.util.HashMap<>();
	/** Who hurt them, and when last, for assists. */
	final java.util.Map<UUID, Integer> hurtBy = new java.util.HashMap<>();
	int assists;
	// For the lifetime stats.
	float taken;
	/** Beds they broke, and players they took out for good, in Bed Wars. */
	int beds, finals;
	/** Goals in soccer, points on the bridge. */
	int goals;
	/** The furthest kill, in blocks, when it was from far. */
	int longest;
	/** When they last hit someone, or were hit. */
	int busyAt = -1000;
	int firsts, doubles, triples, close, hits;
	/** Blocks they ran, and where they were when that was last added up. */
	double walked;
	Vec3 walkedFrom;
	final java.util.Map<String, Integer> weapons = new java.util.HashMap<>();
	/** How much each player has hurt them since they last came back, for the recap when they go down. */
	final java.util.Map<UUID, Float> takenFrom = new java.util.HashMap<>();
	/** When they last got a kill, and how many came close together, for double and triple kills. */
	/** Hits in a row without being hit, when the last one was, and the longest row. */
	int combo, comboAt = -1000, bestCombo;
	int lastKillAt = -10000;
	int quickKills;
	/** Tick they lost their connection, or -1 while they're here. Their place is kept for a while. */
	int goneAt = -1;
	/** What they carried when they left, in case the world didn't remember it. */
	List<ItemStack> carried = List.of();
	/** Got their gear when the fight started. Someone who was gone just then gets it when they're back. */
	boolean started;
	/** How the game itself describes what just killed them, like "Friend fell from a high place". */
	net.minecraft.network.chat.Component deathNote;

	Contestant(UUID id, String name) {
		this.id = id;
		this.name = name;
	}

	Object side() {
		return camp != null ? camp : team >= 0 ? team : id;
	}

	boolean against(Contestant other) {
		return !side().equals(other.side());
	}

	/** In the round and not waiting to come back. */
	boolean in() {
		return lives > 0 && backAt == 0;
	}
}
