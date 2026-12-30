package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * What someone can do right now, what they can look up, and what they set just for themselves, for whoever doesn't have
 * the mod. With it, all of that is in the panel. The clicks themselves are in {@link Menus#me}.
 */
final class YouPage {
	private final Game game;
	private final Menus menus;

	YouPage(Game game, Menus menus) {
		this.game = game;
		this.menus = menus;
	}

	/** A head with someone's own face. */
	static ItemStack face(ServerPlayer of) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		if (of != null) head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(of.getGameProfile()));
		return head;
	}

	private Runnable does(ServerPlayer p, String what) {
		return () -> menus.click(p, "me:" + what);
	}

	/** Fills a page from a slot on, one after the other, and keeps it inside the frame. */
	private static final class Row {
		final Chest page;
		int at;

		Row(Chest page, int from) {
			this.page = page;
			at = from;
		}

		void add(String icon, Component name, List<Component> about, Runnable click) {
			add(Chest.picture(icon, name, about), click);
		}

		void add(ItemStack picture, Runnable click) {
			if (at < 36) page.put(at++, picture, click);
		}

		/** The next one goes on a line of its own. */
		void line() {
			at = (at + 8) / 9 * 9;
		}
	}

	/** Everything they can do right now. The same list for the panel. */
	List<Deed> deeds(ServerPlayer p) {
		List<Deed> all = new ArrayList<>();
		UUID id = p.getUUID();
		Contestant c = game.contestants.get(id);
		Phase phase = game.phase();
		boolean watches = game.settings.spectators.contains(p.getStringUUID());
		if (game.isBetweenRounds() && c != null || phase == Phase.GATHER && c != null) {
			boolean ready = phase == Phase.GATHER ? c.ready : game.readyForNext(c.id);
			all.add(new Deed("ready", ready ? "lime_dye" : "gray_dye", "Ready").now(ready ? "Yes" : "No").on(ready));
		}
		if (game.mayVoteAgain(p)) all.add(new Deed("again", "respawn_anchor", "Play again"));
		if (c != null && game.canTakeSame(c.id)) all.add(new Deed("sameitems", "bundle", "Same items as last round"));
		if (phase == Phase.FIGHT && c != null && c.team >= 0 && c.lives > 0 && !p.isSpectator()) all.add(new Deed("here", "compass", "Show my team where I am"));
		if (phase.running() && c != null && c.team >= 0 && !game.settings.teamChatDefault) all.add(new Deed("teamchat", "writable_book", "Chat to").now(game.teamChatFor(c.id) ? "My team" : "Everyone"));
		if (game.canWish()) {
			int wish = game.teamWish(id);
			all.add(new Deed("team", wish < 0 ? "white_banner" : Hue.ALL.get(wish).id() + "_banner", "Team").now(wish < 0 ? "Any" : Game.TEAM_NAMES.get(wish)));
		}
		if (game.canPutIn(p) && !watches) all.add(new Deed("join", "oak_door", "Ask to join"));
		if (phase == Phase.FIGHT) all.add(new Deed("clip", "clock", "Clip that").tip("Puts it in the best moments"));
		if (p.isSpectator() && phase == Phase.FIGHT) {
			all.add(new Deed("next", "spyglass", "Watch the next player"));
			all.add(new Deed("best", "golden_helmet", "Watch the leader"));
			all.add(new Deed("auto", "blaze_powder", "Follow the action"));
			all.add(new Deed("free", "feather", "Fly free"));
		}
		if (!watches) {
			boolean out = game.sitsOut(id);
			all.add(new Deed("sitout", out ? "oak_stairs" : "iron_sword", "Playing").now(out ? "No, watching" : "Yes").on(!out));
		}
		List<Place> ballot = game.ballot();
		if (c != null) for (int i = 0; i < ballot.size(); i++) all.add(new Deed("vote:" + i, Icons.map(ballot.get(i).map()), ballot.get(i).label()).on(ballot.get(i).equals(game.votedFor(c.id))).of("map"));
		if (c != null && phase == Phase.GATHER && game.settings.gatherMode == Settings.GatherMode.LOADOUT) for (int i = 0; i < game.settings.loadouts.size(); i++) {
			Loadout l = game.settings.loadouts.get(i);
			all.add(new Deed("loadout:" + i, BuiltInRegistries.ITEM.getKey(Kits.face(l.read(game.server.registryAccess())).getItem()).getPath(), l.name).tip(game.loadoutContents(l)).on(l.id.equals(c.loadout)).of("loadout"));
		}
		if (game.takingBets()) {
			UUID on = game.betOf(id);
			for (Contestant o : game.contestants.values()) all.add(new Deed("bet:" + o.name, "head:" + o.id, o.name).now(game.chance(o) + "% to win").tip("+" + game.worth(o) + " points if they win").on(o.id.equals(on)).of("bet"));
		}
		return all;
	}

	private ItemStack picture(Deed deed) {
		Component name = Component.literal(deed.now.isEmpty() ? deed.name : deed.name + ": ").withStyle(deed.on && !deed.of.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.AQUA);
		if (!deed.now.isEmpty()) name = name.copy().append(Component.literal(deed.now).withStyle(deed.on ? ChatFormatting.GREEN : ChatFormatting.WHITE));
		List<Component> about = deed.tip.isEmpty() ? List.of() : Chest.wrap(deed.tip, ChatFormatting.GRAY);
		ItemStack made = deed.icon.startsWith("head:") ? Chest.picture(face(game.server.getPlayerList().getPlayer(UUID.fromString(deed.icon.substring(5)))), name, about) : Chest.picture(deed.icon, name, about);
		return deed.on && !deed.of.isEmpty() ? Chest.shining(made) : made;
	}

	// The first page

	void open(ServerPlayer p) {
		Chest.open(p, "Matchpoint", page -> you(p, page));
	}

	private void you(ServerPlayer p, Chest page) {
		page.put(4, Chest.picture(face(p), Component.literal(p.getPlainTextName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), about(p, game.contestants.get(p.getUUID()))), does(p, "stats"));
		Row now = new Row(page, 9);
		String last = "";
		for (Deed deed : deeds(p)) {
			if (!deed.of.equals(last)) now.line();
			last = deed.of;
			now.add(picture(deed), does(p, deed.what));
		}
		page.line(4, "cyan");
		page.put(45, back(menus.mayOpen(p) ? "Back" : "Close"), () -> menus.click(p, menus.mayOpen(p) ? "main" : "close"));
		page.put(47, Chest.picture("golden_helmet", Chest.text("My stats", ChatFormatting.GOLD), List.of()), does(p, "stats"));
		page.put(48, Chest.picture("ender_eye", Chest.text("Leaderboards", ChatFormatting.GOLD), List.of()), does(p, "top"));
		if (game.recaps.any()) page.put(49, Chest.picture("paper", Chest.text("The last round", ChatFormatting.AQUA), List.of()), does(p, "summary"));
		page.put(50, Chest.picture("knowledge_book", Chest.text("More info", ChatFormatting.AQUA), List.of()), does(p, "info"));
		page.put(51, Chest.picture("comparator", Chest.text("My settings", ChatFormatting.AQUA), List.of()), does(p, "prefs"));
		if (menus.mayChange(p) && menus.mayStart(p)) page.put(53, Chest.picture("spyglass", Chest.text("Tutorial", ChatFormatting.AQUA), List.of()), () -> menus.tour(p));
	}

	private static ItemStack back(String word) {
		return Chest.picture("arrow", Chest.text(word, ChatFormatting.WHITE), List.of());
	}

	/** How they're doing, and the game they're in. */
	private List<Component> about(ServerPlayer p, Contestant c) {
		List<Component> all = new ArrayList<>();
		Stats.Line line = game.stats.of(p.getStringUUID());
		if (line != null && line.rounds > 0) {
			all.add(Chest.text(line.wins + (line.wins == 1 ? " win" : " wins") + " in " + line.rounds + (line.rounds == 1 ? " round" : " rounds") + ", " + line.kills + (line.kills == 1 ? " kill" : " kills"), ChatFormatting.GRAY));
		}
		if (game.phase() == Phase.FIGHT && c != null) all.add(Chest.text("This round: " + game.standing(c), ChatFormatting.AQUA));
		String live = game.liveLine();
		if (!live.isEmpty()) all.add(Chest.text(live.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + live.substring(1), ChatFormatting.WHITE));
		if (!all.isEmpty()) all.add(Component.empty());
		Settings.Goal goal = goal(p);
		all.add(Chest.text(goal.label, ChatFormatting.GREEN));
		all.addAll(Chest.hint(Mode.of(goal).line()));
		return all;
	}

	private Settings.Goal goal(ServerPlayer p) {
		return game.phase().running() ? game.settings.goal : menus.goalFor(p);
	}

	// Look something up

	/** The answers are right there under the mouse. A click puts one in chat, to read at ease. */
	void info(ServerPlayer p) {
		Chest.open(p, "More info", page -> {
			Settings.Goal goal = goal(p);
			boolean running = game.phase().running();
			Row all = new Row(page, 10);
			all.add(Icons.value(goal), Chest.text("How to play", ChatFormatting.AQUA), more(Chest.wrap(goal == Settings.Goal.RANDOM ? "A different game every round." : goal.label + ": " + goal.help, ChatFormatting.GRAY)), does(p, "how"));
			if (running || game.phase() == Phase.ENDED || game.isBetweenRounds()) {
				List<Component> scores = new ArrayList<>();
				game.byScore().limit(10).forEach(c -> scores.add(Component.literal(c.name + "  ").withStyle(c.id.equals(p.getUUID()) ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(c.kills + (c.kills == 1 ? " kill" : " kills") + (c.lives <= 0 && running ? ", out" : "")).withStyle(ChatFormatting.GRAY))));
				all.add("iron_sword", Chest.text(running ? "This round so far" : "The last round", ChatFormatting.AQUA), more(scores), does(p, running ? "round" : "summary"));
			}
			if (running && !game.twistsThisRound().isEmpty()) all.add("nether_star", Chest.text("This round's twists", ChatFormatting.AQUA), more(Chest.wrap(game.twistsThisRound(), ChatFormatting.LIGHT_PURPLE)), does(p, "twists"));
			List<Component> here = new ArrayList<>();
			for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (here.size() < 12) here.add(Component.literal(o.getPlainTextName() + "  ").withStyle(o == p ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal(game.doing(o)).withStyle(ChatFormatting.GRAY)));
			all.add(Chest.picture(face(p), Chest.text("Who's here", ChatFormatting.AQUA), more(here)), does(p, "who"));
			all.add("filled_map", Chest.text("This game", ChatFormatting.AQUA), more(Chest.wrap((running ? game.settings : menus.startSettings()).summary(), ChatFormatting.GRAY)), does(p, "how"));
			all.add("gold_ingot", Chest.text("Records", ChatFormatting.AQUA), more(List.of()), does(p, "records"));
			all.add("name_tag", Chest.text("Commands", ChatFormatting.AQUA), more(List.of()), does(p, "commands"));
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
		});
	}

	private static List<Component> more(List<Component> answer) {
		List<Component> all = new ArrayList<>(answer);
		return all;
	}

	// Just for them

	static String icon(Prefs.Pref pref) {
		return switch (pref) {
			case SOUNDS -> "note_block";
			case MUSIC -> "music_disc_cat";
			case HITS -> "iron_sword";
			case TICK -> "bell";
			case NUMBERS -> "redstone";
			case REFILL -> "bundle";
			case HEARTBEAT -> "red_dye";
			case SUMMARY -> "paper";
			case TITLES -> "name_tag";
			case MOTION -> "feather";
		};
	}

	void settings(ServerPlayer p) {
		Chest.open(p, "My settings", page -> {
			page.put(4, Chest.picture(face(p), Chest.text("Only for you", ChatFormatting.GOLD), List.of()), (Chest.Click) null);
			int at = 18;
			for (Prefs.Pref pref : Prefs.Pref.values()) {
				String now = game.prefs.shown(p.getUUID(), pref);
				boolean off = now.equals("Off");
				List<Component> about = Chest.hint(Hints.value(pref));
				page.put(at++, Chest.picture(off ? "gray_dye" : icon(pref), Component.literal(pref.label + ": ").withStyle(ChatFormatting.AQUA).append(Component.literal(now).withStyle(off ? ChatFormatting.GRAY : ChatFormatting.GREEN)), about), (right, shift) -> game.prefs.click(p, pref.name(), right ? -1 : 1));
			}
			page.line(4, "cyan");
			page.put(45, back("Back"), () -> open(p));
		});
	}
}
