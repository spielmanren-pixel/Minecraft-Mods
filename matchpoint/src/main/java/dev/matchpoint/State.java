package dev.matchpoint;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** What the panel shows about the running game. */
public class State {
	/** Whether this player may run rounds. The pause menu button only shows when true. */
	public boolean allowed;
	/** Isn't the owner, but the owner lets them use the menu for friends. */
	public boolean menu;
	/** A replay is playing, so the owner's key opens its controls. */
	public boolean replaying;
	/** How fast the owner made the game run: slow, normal or fast. */
	public String speed = "normal";
	/** Who owns a dedicated server, or empty. */
	public String owner = "";
	public Phase phase = Phase.IDLE;
	public boolean canReset;
	public int changedBlocks;
	/** Gathering is on a timer, so there is time to add. */
	public boolean canExtend;
	public boolean paused;
	/** Everyone's own presets, only when something about them changed since the last message. */
	public List<Presets.Shown> presets;
	/** The maps people built themselves, only when something about them changed since the last message. */
	public List<OwnMaps.Shown> maps;
	/** The last map that was deleted, to bring back. */
	public String mapGone = "";
	/** The picture of a map that this player's panel asked for, and which map that is. */
	public String picture, pictureOf;
	/** Something about the game was changed since the preset was picked. */
	public boolean presetChanged;
	/** The last preset that was thrown away, to bring back. */
	public String presetGone = "";
	/** Loadouts a preset brought along, for the owner's own collection. */
	public String loadouts;
	/** What this player can do right now. */
	public List<Deed> deeds = new ArrayList<>();
	/** What they set just for themselves, by the name of it. */
	public java.util.Map<String, String> prefs = new java.util.LinkedHashMap<>();
	/** They typed the command for a page, so the panel opens on it. */
	public String open;
	/** Whether they can set up a game from beginning to end, so it makes sense to show them how. */
	public boolean mayTour() {
		return allowed || menu && mayChange && mayStart;
	}

	/** They asked to be shown around once more. */
	public boolean tour;
	/** They've been shown around before. */
	public boolean toured = true;
	/** Everyone chooses the next map, or null. */
	public MapVote vote;

	/** They're alone in the pit and say how good the bot should be: what they said the last time, or null. */
	public String pit;
	/** How far the island and the places for maps are from each other. */
	public static final int AWAY = Lobby.AWAY;
	/** How far south of the island's middle its fountain is. */
	public static final int FOUNTAIN = LobbyMap.SQUARE_Z;
	/** The place all others are counted from, or null when a game is played in the world itself. See {@link Lobby#AWAY}. */
	public int[] spots;
	/** The owner goes through everything there is, and that's where they are. */
	public String walk;

	/** Which maps there are to vote on, and how it stands. */
	public static class MapVote {
		public List<String> maps = new ArrayList<>();
		/** Who voted for each of them. */
		public List<List<String>> voters = new ArrayList<>();
		/** The one this player voted for, or -1. */
		public int mine = -1;
		/** Isn't only watching. */
		public boolean canVote;
		/** There's nothing else to do right now, so the page can open by itself. */
		public boolean alone;
		public int seconds;
		/** They asked to see it, so it opens in any case. */
		public boolean asked;
	}

	/** Such as "Round 2 of 5", or empty outside a match. */
	public String match = "";
	/** A match is waiting to start its next round. */
	public boolean nextRound;
	public List<PlayerInfo> players = new ArrayList<>();
	/** Only for the owner: the last power they used that can be done again, such as "Launched Alex", or empty. */
	public String again = "";
	/** Where the game that's on is played, or empty. */
	public String map = "";
	/** How the round stands: time left, who's ready or still in. */
	public String live = "";
	/** Only for the owner: what they can make happen in this fight right now, by its key. */
	public List<String> events = new ArrayList<>();
	/** Only for the owner: up to three recent powers, newest first. */
	public List<String> recent = new ArrayList<>();
	/** Only for the owner: the recordings that the game has already. */
	public List<String> clips = List.of();

	/** Where the worldwide leaderboard is, so the rounds friends host themselves count on it too. */
	public String leaderboard = "";

	/** Only for the owner, while they have their powers open: everything they can do now, and to whom. */
	public String target = "";
	public List<PowerGroup> powers = new ArrayList<>();

	/** A few powers that belong together. */
	public static class PowerGroup {
		public String name, help;
		public List<Power> powers = new ArrayList<>();
	}

	/** One button: what it says, what it does, and whether it asks first. */
	public static class Power {
		public String label, help, what, text;
		public boolean sure;
	}

	/** All-time results in this world, one line per player. */

	/**
	 * For friends with the mod: the settings their panel shows, only when they changed since the last message.
	 * Owner-only parts are never in it.
	 */
	public String settings;
	/** What a friend may do in their panel. */
	public boolean mayChange, mayStart, mayStop;

	/** What friends changed in the menu since the last message, by the name of the setting. */
	public JsonObject changes;

	public static class PlayerInfo {
		public String id;
		public String name;
		/** Playing in the round that's going on. */
		public boolean in;
		public boolean frozen;
		public boolean safe;
		public boolean flying;
		public boolean glowing;
		/** -1 tiny, 0 normal, 1 giant. */
		public int size;
		/** Names of what the owner stopped them from doing, see {@link dev.matchpoint.Limit}. */
		public List<String> limits = new ArrayList<>();
		/** This one is the owner. */
		public boolean owner;
		/** Effects the owner gave them, see {@link dev.matchpoint.Owner}. */
		public List<String> boosts = new ArrayList<>();
		/** Slow-burn pranks on them, see {@link dev.matchpoint.Sneaky}. */
		public List<String> sneaky = new ArrayList<>();
		/** Which of the game's sounds they hear something else for, see {@link dev.matchpoint.SoundSwaps}. */
		public java.util.Map<String, String> sounds = java.util.Map.of();
		/** They have the mod, so they can. */
		public boolean hears;
		/** The owner watches through their eyes. */
		public boolean watched;
		/** Isn't in this round, but could be. */
		public boolean canJoin;
		/** Such as "7 of 10 hearts, 2 kills". */
		public String about = "";

		public PlayerInfo() {
		}

		public PlayerInfo(String id, String name) {
			this.id = id;
			this.name = name;
		}

		public String id() {
			return id;
		}

		public String name() {
			return name;
		}

		/** Everything that should make the panel draw itself again. */
		@Override
		public String toString() {
			return id + name + in + frozen + safe + flying + glowing + size + limits + owner + canJoin + boosts + watched + sneaky + sounds + hears;
		}
	}
}
