package dev.matchpoint;

import com.google.gson.JsonParseException;
import dev.matchpoint.Recap.Column;
import dev.matchpoint.Recap.Down;
import dev.matchpoint.Recap.Part;
import dev.matchpoint.Recap.Person;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The summaries: makes one when a round ends, puts the rounds of a match or a night together, keeps the last few, and
 * shows them. With the mod that's a page of its own, without it a page of pictures with the same things on it.
 */
final class Recaps {
	static final String ROUND = "round", MATCH = "match", ALL = "all";
	/** How many rounds are kept to look back at. */
	private static final int KEPT = 40;

	private static final class Data {
		int next = 1;
		List<Recap> rounds = new ArrayList<>();
		Recap match;
	}

	private final Game game;
	private final Path file;
	private Data data = new Data();
	/** The first round played since the game started, for the summary of the whole evening. */
	private int evening;
	/** What happened in this round so far. */
	private final List<Down> downs = new ArrayList<>();
	/** The rounds of the match or the night that's going on, and which one that is. */
	private final List<Recap> together = new ArrayList<>();
	private Object of;
	/** The round that just ended, while it isn't complete yet. */
	private Recap fresh;
	/** Ticks until it opens for everyone, or 0. */
	private int openIn;
	/** What opens then. */
	private String opens = ROUND;

	/** What someone without the mod has open. */
	private static final class View {
		String tab = ROUND;
		int id;
		/** The server tick it closes at by itself, or 0. */
		int until;
		Consumer<Chest> page;
	}

	private final Map<UUID, View> views = new HashMap<>();

	Recaps(Game game, Path file) {
		this.game = game;
		this.file = file;
		try {
			if (Files.exists(file)) {
				Data saved = Settings.GSON.fromJson(Files.readString(file), Data.class);
				if (saved != null && saved.rounds != null) {
					saved.rounds.removeIf(r -> r == null || !r.sound());
					if (saved.match != null && !saved.match.sound()) saved.match = null;
					data = saved;
				}
			}
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
		evening = data.next;
	}

	private void save() {
		try {
			Files.writeString(file, Settings.GSON.toJson(data));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** What the summaries show, as it was changed since the round began, or null. */
	private Settings arranged;

	/** What the summaries show and when they come. On a game night that's what the owner chose before it began. */
	private Settings settings() {
		return arranged != null ? arranged : game.night != null ? game.night.chosen() : game.settings;
	}

	/** The settings changed. A summary that's shown from now on goes by the new ones. */
	void arranged(Settings before, Settings now) {
		if (before != null && !before.sameSummaries(now)) arranged = now.copy();
	}

	boolean any() {
		return !data.rounds.isEmpty();
	}

	// While the round goes on

	void begin() {
		arranged = null;
		downs.clear();
		forget();
	}

	/** Someone went down. */
	void down(Contestant c, ServerPlayer killer, ItemStack weapon) {
		downs.add(new Down(game.clock / 20, c.id.toString(), killer == null || killer.getUUID().equals(c.id) ? "" : killer.getStringUUID(), weapon == null || weapon.isEmpty() ? "" : id(weapon), c.lives <= 0));
	}

	private static String id(ItemStack stack) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	/** How far everyone runs. Being thrown or brought somewhere doesn't count. */
	void tickFight() {
		if (game.clock % 10 != 0) return;
		game.eachFighter((c, p) -> {
			Vec3 now = p.position();
			if (c.walkedFrom != null) {
				double far = Math.hypot(now.x - c.walkedFrom.x, now.z - c.walkedFrom.z);
				if (far < 9) c.walked += far;
			}
			c.walkedFrom = now;
		});
	}

	// When it ends

	/** Everything about the round that just ended, while the round still knows it. */
	void round(Optional<Object> winner, String title, int color, boolean siege) {
		Settings s = game.settings;
		Recap r = new Recap();
		r.title = title;
		r.color = color;
		r.goal = s.goal.label;
		r.icon = Icons.value(s.goal);
		r.map = s.map == ArenaMap.MY_WORLD || s.goal.arena != null ? "" : s.map.label;
		r.line = r.goal + (r.map.isEmpty() ? "" : " on " + r.map);
		r.label = game.night != null ? game.night.label() : game.matchRunning() ? game.match.label() : "";
		r.seconds = game.clock / 20;
		r.when = System.currentTimeMillis();
		List<Contestant> order = new ArrayList<>(game.contestants.values());
		order.sort(Comparator.comparingLong((Contestant c) -> -game.rankOf(c, winner)).thenComparing(c -> -c.kills).thenComparing(c -> -c.dealt));
		r.sides = siege || s.teams > 0 || order.stream().anyMatch(c -> c.camp != null);
		for (int i = 0; i < order.size(); i++) {
			Contestant c = order.get(i);
			Person p = new Person();
			p.id = c.id.toString();
			p.name = c.name;
			ChatFormatting tone = c.camp != null ? c.camp.color() : s.teams > 0 && c.team >= 0 ? Game.TEAM_CHAT.get(c.team) : null;
			p.color = tone == null ? 0 : Hue.rgb(tone);
			p.side = c.camp != null ? c.camp.label : s.teams > 0 && c.team >= 0 ? Game.TEAM_NAMES.get(c.team) : "";
			p.place = r.sides ? 0 : i + 1;
			p.won = siege ? winner.isPresent() : game.hasWon(c, winner);
			p.score = game.scoreOf(c);
			p.kills = c.kills;
			p.deaths = c.deaths;
			p.assists = c.assists;
			p.streak = c.bestStreak;
			p.hits = c.hits;
			p.shot = c.longest;
			p.walked = (int) Math.round(c.walked);
			p.firsts = c.firsts;
			p.doubles = c.doubles;
			p.triples = c.triples;
			p.finals = c.finals;
			p.beds = c.beds;
			p.close = p.won ? c.close : 0;
			p.alive = Math.min(r.seconds, (c.infectedAt > 0 ? c.infectedAt : c.outAt >= 0 ? c.outAt : game.clock) / 20);
			p.dealt = c.dealt;
			p.taken = c.taken;
			p.weapon = c.weapons.entrySet().stream().filter(e -> !e.getKey().isEmpty()).max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
			int[] earned = game.stats.earned.get(p.id);
			if (earned != null) {
				p.before = earned[0];
				p.points = earned[1];
			}
			Stats.Line life = game.stats.of(p.id);
			if (life != null && life.rounds >= 4) {
				p.usualKills = (life.kills - c.kills) / (double) (life.rounds - 1);
				p.usualDamage = (life.damage - c.dealt / 2) / (life.rounds - 1);
			}
			p.total = game.totalOf(c);
			r.people.add(p);
		}
		r.winner = siege ? winner.isPresent() ? "Everyone" : "Nobody" : winner.isEmpty() ? "" : String.join(" and ", order.stream().filter(c -> game.hasWon(c, winner)).map(c -> c.name).limit(3).toList());
		if (r.sides && !siege && winner.isPresent()) r.winner = r.people.stream().filter(p -> p.won && !p.side.isEmpty()).map(p -> p.side).findFirst().orElse(r.winner);
		if (game.bracket() != null) r.ties.addAll(game.bracket().told());
		r.downs.addAll(downs);
		r.news.addAll(game.stats.news);
		downs.clear();
		fresh = r;
	}

	void news(String text) {
		if (fresh != null) fresh.news.add(text);
	}

	/**
	 * The round is over for good. Everyone's stars are in, and the best moment is known.
	 *
	 * @param champion who won the match with it, or null
	 * @param later whether something else is shown first
	 */
	void finished(String champion, String color, boolean later) {
		if (fresh == null) return;
		Recap r = fresh;
		fresh = null;
		String[] best = game.replays.bestMoment();
		if (best != null) {
			r.star = best[0];
			r.moment = best[1];
		}
		if (game.night != null) for (Person p : r.people) p.total = game.night.stars(UUID.fromString(p.id));
		r.id = data.next++;
		data.rounds.add(r);
		while (data.rounds.size() > KEPT) data.rounds.removeFirst();
		Object now = game.night != null ? game.night : game.match;
		if (of != now) together.clear();
		of = now;
		together.add(r);
		opens = ROUND;
		if (champion != null && together.size() > 1) {
			Bracket tree = game.lastBracket();
			data.match = Recap.whole(together, champion, tree == null ? game.match.label() : "A tournament of " + tree.sides().size(), game.match.unit(), true);
			if (tree != null) {
				data.match.ties.addAll(tree.told());
				data.match.placed(id -> tree.place(UUID.fromString(id)));
			}
			opens = MATCH;
		}
		save();
		// On a game night everyone goes on right away, so there it's only one click in chat.
		openIn = later || game.night != null ? 0 : 55;
	}

	/** The night is over: everything they played, with stars for a score. */
	void night(String champion) {
		if (together.isEmpty() || of != game.night) return;
		Recap all = Recap.whole(together, champion == null ? "Good night!" : champion + " wins the night!", together.size() + " games in one night", "stars", true);
		// The bell gives stars too.
		for (Person p : all.people) p.total = game.night.stars(UUID.fromString(p.id));
		all.order();
		data.match = all;
		opens = MATCH;
		save();
		openIn = 160;
	}

	/** Whatever was shown first is over. */
	void shown() {
		if (openIn == 0 && game.night == null && !data.rounds.isEmpty()) openIn = 8;
	}

	/** One click in chat, for everyone who'd rather look later. */
	MutableComponent buttons() {
		Settings s = settings();
		MutableComponent line = Component.empty();
		if (s.roundSummary != Settings.Summary.OFF) line.append(button("[Summary]", "/mp summary", "Everyone's numbers, awards and how it went.")).append("  ");
		if (opens.equals(MATCH) && s.matchSummary != Settings.Summary.OFF) line.append(button("[Match summary]", "/mp summary match", "The whole match, round by round.")).append("  ");
		return line;
	}

	private static MutableComponent button(String label, String command, String help) {
		return Component.literal(label).withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(help))));
	}

	// Showing it

	void tick() {
		if (openIn > 0 && --openIn == 0) openForAll();
		if (game.server.getTickCount() % 10 != 0) return;
		if (!later.isEmpty()) for (UUID id : List.copyOf(later)) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null && p.isDeadOrDying()) continue;
			later.remove(id);
			if (p != null) openFor(p);
		}
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			View view = views.get(p.getUUID());
			if (view != null && view.until > 0 && game.server.getTickCount() >= view.until && Chest.shows(p, view.page)) p.closeContainer();
		}
	}

	private void openForAll() {
		Settings s = settings();
		if ((opens.equals(MATCH) ? s.matchSummary : s.roundSummary) != Settings.Summary.OPEN) return;
		boolean any = false;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) any |= openFor(p);
		// Time to read it, also when the break is short.
		if (any) game.breakAtLeast(200);
	}

	/** They're still looking at "You died". It opens once they're back. */
	private final java.util.Set<UUID> later = new java.util.HashSet<>();

	private boolean openFor(ServerPlayer p) {
		// Whoever still has a card to pick does that first.
		if (!game.prefs.on(p.getUUID(), Prefs.Pref.SUMMARY) || game.perks.waiting(p.getUUID())) return false;
		if (p.isDeadOrDying()) {
			later.add(p.getUUID());
			return true;
		}
		return open(p, opens, 0, true) == null;
	}

	/** They picked their card, so now there's time for this. */
	void afterCard(ServerPlayer p) {
		if (openIn == 0 && !data.rounds.isEmpty() && settings().roundSummary == Settings.Summary.OPEN && game.breakLeft() > 100) openFor(p);
	}

	/** Something else begins, so nobody has to look at the last round any more. */
	void forget() {
		openIn = 0;
		later.clear();
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			View view = views.remove(p.getUUID());
			if (view == null) continue;
			if (view.page != null) {
				if (Chest.shows(p, view.page)) p.closeContainer();
			} else if (ServerPlayNetworking.canSend(p, Net.RecapMessage.TYPE)) ServerPlayNetworking.send(p, new Net.RecapMessage(""));
		}
		views.clear();
	}

	void leave(ServerPlayer p) {
		views.remove(p.getUUID());
	}

	/** For /mp summary and what comes after it. Gives back what's wrong, or null. */
	String command(ServerPlayer p, String text) {
		String what = text.strip().toLowerCase(java.util.Locale.ROOT);
		if (what.matches("[0-9]{1,6}")) return open(p, ROUND, data.rounds.isEmpty() ? 0 : data.rounds.get(Math.floorMod(data.rounds.size() - Integer.parseInt(what), data.rounds.size())).id, false);
		return switch (what) {
			case "" -> open(p, ROUND, 0, false);
			case "round", "match", "all" -> open(p, what, 0, false);
			case "copy" -> {
				Recap r = find(ROUND, 0);
				if (r == null) yield "No round has been finished yet.";
				p.sendSystemMessage(copied(r));
				yield null;
			}
			default -> "Type /mp summary, or add match, all, copy, or a number: 2 is the round before the last one.";
		};
	}

	/** Which one that is: the last round, one of those before it, the match, or all of this evening. */
	private Recap find(String tab, int id) {
		if (tab.equals(MATCH)) return data.match;
		if (tab.equals(ALL)) {
			List<Recap> all = data.rounds.stream().filter(r -> r.id >= evening).toList();
			if (all.size() < 2) return null;
			Recap whole = Recap.whole(all, "", all.size() + " rounds so far", "wins", false);
			Person best = whole.people.getFirst();
			long same = whole.people.stream().filter(p -> p.total == best.total).count();
			whole.title = best.total == 0 ? "Nobody has won yet" : same > 1 ? "It's a tie!" : best.name + " leads the evening";
			return whole;
		}
		for (Recap r : data.rounds) if (r.id == id) return r;
		return id == 0 && !data.rounds.isEmpty() ? data.rounds.getLast() : null;
	}

	/** Shows someone a summary. Gives back what's wrong, or null. */
	String open(ServerPlayer p, String tab, int id, boolean byItself) {
		Recap r = find(tab, id);
		if (r == null) return tab.equals(MATCH) ? "No match has been finished yet. A match is more than one round: choose that on the Goal page." : tab.equals(ALL) ? "There's nothing to add up yet. Play another round first." : "No round has been finished yet.";
		View view = views.computeIfAbsent(p.getUUID(), i -> new View());
		view.tab = tab;
		view.id = r.id;
		int seconds = byItself ? settings().summarySeconds : 0;
		if (ServerPlayNetworking.canSend(p, Net.RecapMessage.TYPE)) {
			view.page = null;
			RecapInfo info = info(p, r, tab);
			info.seconds = seconds;
			info.byItself = byItself;
			ServerPlayNetworking.send(p, new Net.RecapMessage(Settings.GSON.toJson(info)));
			return null;
		}
		// They're busy with something else, like the shop or a chest of their own.
		if (byItself && p.containerMenu != p.inventoryMenu && !(p.containerMenu instanceof Chest)) return "busy";
		view.until = seconds == 0 ? 0 : game.server.getTickCount() + seconds * 20;
		view.page = page -> draw(p, view, page);
		Chest.open(p, "Summary", view.page);
		return null;
	}

	/** The panel asks for another one: "round:12", "match" or "all". */
	void onAction(ServerPlayer p, String what) {
		String[] parts = what.split(":", 2);
		int id = 0;
		try {
			if (parts.length > 1) id = Integer.parseInt(parts[1]);
		} catch (NumberFormatException e) {
			return;
		}
		if (parts[0].equals("gg")) game.sayGg(p);
		if (!List.of(ROUND, MATCH, ALL).contains(parts[0])) return;
		String problem = open(p, parts[0], id, false);
		if (problem != null) p.sendSystemMessage(gray(problem));
	}

	private List<Recap.Award> awards(Recap r) {
		Settings s = settings();
		return Recap.awards(r, s.summaryAwards, s.sillyAwards, s.awardForAll);
	}

	private RecapInfo info(ServerPlayer p, Recap r, String tab) {
		Settings s = settings();
		RecapInfo info = new RecapInfo();
		info.recap = r;
		info.awards = awards(r);
		info.me = p.getStringUUID();
		info.parts = List.copyOf(r.whole ? s.matchParts : s.roundParts);
		info.columns = List.copyOf(s.summaryColumns);
		info.tab = tab;
		info.index = data.rounds.indexOf(r);
		info.count = data.rounds.size();
		info.match = data.match != null;
		info.all = data.rounds.stream().filter(o -> o.id >= evening).count() >= 2;
		boolean latest = r.whole || r == data.rounds.getLast();
		info.next = game.breakLeft();
		info.ready = latest && info.next > 60 && game.waitsFor(p.getUUID()) && !game.readyForNext(p.getUUID());
		info.again = latest && game.mayVoteAgain(p);
		info.gg = latest && game.maySayGg(p);
		info.now = game.mayControl(p) && info.next > 60;
		info.watch = game.mayControl(p) && latest && info.next == 0 && game.phase() == Phase.ENDED && !r.moment.isEmpty() && !game.replaying();
		info.ids = data.rounds.stream().map(o -> o.id).toList();
		return info;
	}

	/** A line in chat that puts everything in their clipboard, to paste somewhere else. */
	private Component copied(Recap r) {
		String text = r.copied(awards(r));
		return Component.literal(r.title + "  ").withStyle(ChatFormatting.GRAY).append(Component.literal("[Copy it]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent.CopyToClipboard(text)).withHoverEvent(new HoverEvent.ShowText(Component.literal(text)))));
	}

	// Without the mod

	private static Component gray(String text) {
		return Chest.text(text, ChatFormatting.GRAY);
	}

	private static Component value(String what, String value) {
		return Component.literal(what + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE));
	}

	private void draw(ServerPlayer p, View view, Chest page) {
		Recap r = find(view.tab, view.id);
		if (r == null) return;
		RecapInfo info = info(p, r, view.tab);
		List<Part> parts = info.parts;
		Person me = r.of(info.me);
		// Which one this is, and the ones around it.
		tab(p, view, page, 0, "paper", "Round", ROUND, true);
		if (info.match) tab(p, view, page, 1, "golden_helmet", "Match", MATCH, true);
		if (info.all) tab(p, view, page, 2, "clock", "This evening", ALL, true);
		if (view.tab.equals(ROUND)) {
			int at = info.index;
			if (at > 0) page.put(6, Chest.picture("arrow", Chest.text("The round before", ChatFormatting.WHITE), List.of(gray(data.rounds.get(at - 1).title))), () -> go(p, view, data.rounds.get(at - 1).id));
			if (at < data.rounds.size() - 1) page.put(7, Chest.picture("spectral_arrow", Chest.text("The round after", ChatFormatting.WHITE), List.of(gray(data.rounds.get(at + 1).title))), () -> go(p, view, data.rounds.get(at + 1).id));
		}
		List<Component> about = new ArrayList<>(List.of(gray(r.line), gray((r.label.isEmpty() ? "" : r.label + ", ") + Recap.time(r.seconds) + " long")));
		if (parts.contains(Part.MOMENT) && !r.moment.isEmpty()) {
			about.add(Component.empty());
			about.add(value("Best moment", r.star));
			about.add(Chest.text(r.moment, ChatFormatting.LIGHT_PURPLE));
		}
		page.put(4, Chest.shining(Chest.picture(r.icon, Component.literal(r.title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), about)), (Chest.Click) null);
		// Everyone, best first.
		if (parts.contains(Part.TABLE) || parts.contains(Part.PODIUM)) for (int i = 0; i < Math.min(r.people.size(), 18); i++) page.put(9 + i, person(r, r.people.get(i), info), (Chest.Click) null);
		if (parts.contains(Part.AWARDS)) for (int i = 0; i < Math.min(9, info.awards.size()); i++) {
			Recap.Award a = info.awards.get(i);
			page.put(27 + i, Chest.picture(a.icon, Chest.text(a.title, a.id.equals(info.me) ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE), List.of(Chest.text(a.who, ChatFormatting.WHITE), gray(a.why))), (Chest.Click) null);
		}
		int at = 36;
		if (parts.contains(Part.YOU) && me != null) page.put(at++, Chest.shining(Chest.picture(game.menus.you.head(p), Chest.text("Your own round", ChatFormatting.GREEN), mine(r, me))), () -> game.openStats(p, p.getStringUUID(), "you"));
		if (parts.contains(Part.BRACKET) && !r.ties.isEmpty()) page.put(at++, Chest.picture("oak_sapling", Chest.text("Tournament tree", ChatFormatting.AQUA), tree(r)), () -> {
			String problem = game.showBracket(p);
			if (problem != null) p.sendSystemMessage(gray(problem));
		});
		if (parts.contains(Part.STORY)) page.put(at++, Chest.picture("clock", Chest.text("How it went", ChatFormatting.AQUA), r.whole ? race(r) : story(r)), (Chest.Click) null);
		if (parts.contains(Part.ROUNDS) && r.whole) page.put(at++, Chest.picture("filled_map", Chest.text("Round by round", ChatFormatting.AQUA), rounds(r)), (Chest.Click) null);
		if (parts.contains(Part.DUELS) && !r.duels().isEmpty()) page.put(at++, Chest.picture("iron_sword", Chest.text("Who got whom", ChatFormatting.AQUA), r.duels().stream().limit(10).map(d -> (Component) Component.literal(d.a().name + "  ").withStyle(ChatFormatting.WHITE)
			.append(Component.literal(d.won() + " to " + d.lost()).withStyle(ChatFormatting.YELLOW)).append(Component.literal("  " + d.b().name).withStyle(ChatFormatting.WHITE))).toList()), (Chest.Click) null);
		if (parts.contains(Part.TEAMS) && !r.teams().isEmpty()) page.put(at++, Chest.picture("white_banner", Chest.text("Teams", ChatFormatting.AQUA), r.teams().stream().map(t -> (Component) Component.literal(t.name + (t.won ? " \u2605" : "") + "  ").withStyle(st -> st.withColor(t.color))
			.append(gray(Recap.many(t.kills, "kill") + ", " + Recap.half(t.dealt) + " hearts of damage"))).toList()), (Chest.Click) null);
		if (parts.contains(Part.NEWS) && !r.news.isEmpty()) page.put(at++, Chest.picture("experience_bottle", Chest.text("New records and badges", ChatFormatting.AQUA), r.news.stream().limit(12).map(Recaps::gray).toList()), (Chest.Click) null);
		page.put(44, Chest.picture("writable_book", Chest.text("Copy it", ChatFormatting.AQUA), Chest.wrap("Puts a button in chat that copies everything as text, to paste to your friends.", ChatFormatting.GRAY)), () -> {
			p.closeContainer();
			p.sendSystemMessage(copied(r));
		});
		// What's next.
		int slot = 45;
		page.put(slot++, Chest.picture("arrow", Chest.text("Close", ChatFormatting.WHITE), List.of()), () -> p.closeContainer());
		if (info.gg) page.put(slot++, Chest.picture("cake", Chest.text("Say gg", ChatFormatting.AQUA), List.of(gray("Tells everyone: good game."))), () -> game.sayGg(p));
		if (game.mayControl(p) || game.menus.mayOpen(p) && game.menus.mayChange(p)) page.put(slot, Chest.picture("comparator", Chest.text("What's on this page", ChatFormatting.AQUA), Chest.wrap("Choose what a summary shows and in which order.", ChatFormatting.GRAY)), () -> arrange(p, r.whole));
		page.put(8, Chest.picture("bell", Chest.text(game.prefs.on(p.getUUID(), Prefs.Pref.SUMMARY) ? "Opens by itself" : "Only when you ask", ChatFormatting.WHITE), Chest.wrap(game.prefs.on(p.getUUID(), Prefs.Pref.SUMMARY) ? "Click to keep it closed after a round, just for you. /mp summary still opens it." : "Click to have it open by itself after every round.", ChatFormatting.GRAY)), () -> game.prefs.click(p, "SUMMARY", 1));
		if (info.now) page.put(52, Chest.picture("respawn_anchor", Chest.text("Next round now", ChatFormatting.GOLD), List.of(gray("Only you have this."))), () -> game.control(p, "skip"));
		if (info.next > 0) page.put(53, Chest.picture(info.ready ? "lime_concrete" : "clock", Chest.text(info.ready ? "I'm ready" : "Next round in " + Game.clockText(info.next), ChatFormatting.GREEN), List.of(gray(info.ready ? "Next round in " + Game.clockText(info.next) + ", or once everyone is ready." : "It starts by itself."))), info.ready ? () -> game.markReady(p) : null);
		else if (info.again) page.put(53, Chest.picture("lime_concrete", Chest.text("Play again", ChatFormatting.GREEN), List.of(gray("It starts once everyone wants it."))), () -> {
			p.closeContainer();
			game.rematch(p);
		});
	}

	private void tab(ServerPlayer p, View view, Chest page, int slot, String icon, String name, String tab, boolean shown) {
		if (!shown) return;
		boolean here = view.tab.equals(tab);
		ItemStack picture = Chest.picture(icon, Chest.text(name, here ? ChatFormatting.GREEN : ChatFormatting.WHITE), List.of());
		page.put(slot, here ? Chest.shining(picture) : picture, () -> {
			view.tab = tab;
			go(p, view, data.rounds.isEmpty() ? 0 : data.rounds.getLast().id);
		});
	}

	private void go(ServerPlayer p, View view, int id) {
		view.id = id;
		// They're reading, so it stays open.
		view.until = 0;
	}

	private ItemStack person(Recap r, Person o, RecapInfo info) {
		List<Component> lines = new ArrayList<>();
		if (!o.side.isEmpty()) lines.add(Component.literal(o.side).withStyle(st -> st.withColor(o.color)));
		if (r.whole) lines.add(value(Game.capital(r.unit), String.valueOf(o.total)));
		for (Column column : info.columns) if (!(column == Column.SCORE && (r.whole || o.score.isEmpty()))) lines.add(value(column.label, column.text(o)));
		for (Recap.Award a : info.awards) if (a.id.equals(o.id)) lines.add(Chest.text("\u2605 " + a.title, ChatFormatting.LIGHT_PURPLE));
		ServerPlayer here = game.server.getPlayerList().getPlayer(UUID.fromString(o.id));
		ItemStack head = game.menus.you.head(here);
		String place = o.place > 0 ? o.place + ".  " : o.won ? "\u2605 " : "";
		ItemStack picture = Chest.picture(head, Component.literal(place + o.name).withStyle(o.place == 1 || o.won ? ChatFormatting.GOLD : o.id.equals(info.me) ? ChatFormatting.GREEN : ChatFormatting.WHITE), lines);
		return o.id.equals(info.me) ? Chest.shining(picture) : picture;
	}

	private List<Component> mine(Recap r, Person me) {
		List<Component> lines = new ArrayList<>();
		lines.add(Chest.text(me.won ? r.whole ? "You won it!" : "You won this round!" : me.place > 0 ? "You came " + Game.ordinal(me.place) + " of " + r.people.size() : "Not this time", me.won ? ChatFormatting.GOLD : ChatFormatting.WHITE));
		lines.add(gray(Recap.many(me.kills, "kill") + ", " + Recap.many(me.deaths, "death") + ", " + Recap.half(me.dealt) + " hearts of damage"));
		if (me.usualKills >= 0) lines.add(gray("You usually get " + Stats.oneDecimal(me.usualKills) + (me.usualKills == 1 ? " kill" : " kills")));
		if (!me.weapon.isEmpty()) lines.add(value("Used most", new ItemStack(Play.item(me.weapon)).getHoverName().getString()));
		if (me.points > 0) {
			int level = Stats.levelAt(me.before + me.points);
			lines.add(Component.empty());
			lines.add(Component.literal("Level " + level + "  ").withStyle(ChatFormatting.AQUA).append(StatsPage.progress((me.before + me.points - Stats.needed(level)) / (double) (Stats.needed(level + 1) - Stats.needed(level)))).append(Component.literal("  +" + me.points).withStyle(ChatFormatting.GREEN)));
		}
		lines.add(Component.empty());
		lines.add(Chest.text("Click for your lifetime stats", ChatFormatting.YELLOW));
		return lines;
	}

	private static List<Component> tree(Recap r) {
		List<Component> lines = new ArrayList<>();
		for (Recap.Tie t : r.ties) {
			if (t.a.isEmpty() || t.b.isEmpty()) continue;
			lines.add(Component.literal(t.label + "  ").withStyle(t.next ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY).append(Component.literal(t.a).withStyle(t.winner == 1 ? ChatFormatting.GOLD : ChatFormatting.GRAY))
				.append(gray(t.winsA + t.winsB > 0 ? "  " + t.winsA + " : " + t.winsB + "  " : "  against  ")).append(Component.literal(t.b).withStyle(t.winner == 2 ? ChatFormatting.GOLD : ChatFormatting.GRAY)));
		}
		return lines.size() > 16 ? lines.subList(lines.size() - 16, lines.size()) : lines;
	}

	private static List<Component> story(Recap r) {
		List<Component> lines = new ArrayList<>();
		int from = Math.max(0, r.downs.size() - 14);
		if (from > 0) lines.add(gray("..."));
		for (Down d : r.downs.subList(from, r.downs.size())) {
			Person who = r.of(d.who), by = r.of(d.by);
			if (who == null) continue;
			lines.add(Component.literal(Recap.time(d.at) + "  ").withStyle(ChatFormatting.DARK_GRAY).append(Component.literal(by == null ? who.name + " went down" : by.name + " got " + who.name).withStyle(d.last ? ChatFormatting.RED : ChatFormatting.GRAY)));
		}
		return lines.isEmpty() ? List.of(gray("Nobody went down.")) : lines;
	}

	private static List<Component> race(Recap r) {
		List<Component> lines = new ArrayList<>();
		for (Person p : r.people.subList(0, Math.min(10, r.people.size()))) lines.add(Component.literal(p.name + "  ").withStyle(ChatFormatting.WHITE).append(gray(String.join(" ", p.path.stream().map(String::valueOf).toList()))));
		return lines;
	}

	private static List<Component> rounds(Recap r) {
		return r.rounds.stream().limit(16).map(o -> (Component) Component.literal(o.number + ".  ").withStyle(ChatFormatting.DARK_GRAY).append(Component.literal(o.winner.isEmpty() ? "A draw" : o.winner).withStyle(ChatFormatting.WHITE)).append(gray("  " + o.goal + (o.map.isEmpty() ? "" : ", " + o.map)))).toList();
	}

	// Choosing what's on it, without the mod

	/** Every part, in its order. A click turns one on or off, a right click moves it to the front. */
	void arrange(ServerPlayer p, boolean whole) {
		Chest.open(p, whole ? "On the match summary" : "On the round summary", page -> {
			Settings s = game.menus.settingsOf(p);
			page.put(0, tabbed(Chest.picture("paper", Chest.text("After a round", whole ? ChatFormatting.WHITE : ChatFormatting.GREEN), List.of()), !whole), () -> arrange(p, false));
			page.put(1, tabbed(Chest.picture("golden_helmet", Chest.text("After a match", whole ? ChatFormatting.GREEN : ChatFormatting.WHITE), List.of()), whole), () -> arrange(p, true));
			page.put(4, Chest.picture("comparator", Chest.text("What a summary shows", ChatFormatting.GOLD), Chest.wrap("Click something to turn it on or off. Right-click to move it one place to the front.", ChatFormatting.GRAY)), (Chest.Click) null);
			page.put(8, Chest.picture("water_bucket", Chest.text("Back to how it was", ChatFormatting.WHITE), List.of()), () -> change(p, c -> {
				Settings start = new Settings();
				if (whole) c.matchParts = start.matchParts;
				else c.roundParts = start.roundParts;
				c.summaryColumns = start.summaryColumns;
			}));
			List<Part> on = whole ? s.matchParts : s.roundParts;
			List<Part> all = new ArrayList<>(on);
			for (Part part : Part.values()) if (part.fits(whole) && !on.contains(part)) all.add(part);
			for (int i = 0; i < Math.min(all.size(), 18); i++) {
				Part part = all.get(i);
				page.put(9 + i, chosen(part.icon, part.label, part.help, on.contains(part)), (right, shift) -> change(p, c -> flip(whole ? c.matchParts : c.roundParts, part, right)));
			}
			List<Column> columns = new ArrayList<>(s.summaryColumns);
			for (Column column : Column.values()) if (!columns.contains(column)) columns.add(column);
			for (int i = 0; i < Math.min(columns.size(), 18); i++) {
				Column column = columns.get(i);
				page.put(27 + i, chosen(column.icon, "Number: " + column.label, column.help, s.summaryColumns.contains(column)), (right, shift) -> change(p, c -> flip(c.summaryColumns, column, right)));
			}
			page.put(49, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> {
				if (data.rounds.isEmpty()) game.menus.click(p, "tab:" + Options.page("Display"));
				else open(p, whole && data.match != null ? MATCH : ROUND, 0, false);
			});
		});
	}

	private static ItemStack tabbed(ItemStack picture, boolean here) {
		return here ? Chest.shining(picture) : picture;
	}

	private static ItemStack chosen(String icon, String name, String help, boolean on) {
		List<Component> lines = new ArrayList<>(Chest.wrap(help, ChatFormatting.GRAY));
		lines.add(Component.empty());
		lines.add(Chest.text(on ? "On. Click to turn it off" : "Off. Click to turn it on", ChatFormatting.YELLOW));
		if (on) lines.add(Chest.text("Right-click: one place to the front", ChatFormatting.DARK_GRAY));
		return Chest.picture(on ? icon : "gray_dye", Chest.text(name, on ? ChatFormatting.GREEN : ChatFormatting.GRAY), lines);
	}

	/** On or off, or one place further to the front. */
	static <T> void flip(List<T> of, T what, boolean front) {
		int at = of.indexOf(what);
		if (front && at > 0) java.util.Collections.swap(of, at, at - 1);
		else if (!front && at >= 0) of.remove(at);
		else if (!front) of.add(what);
	}

	private void change(ServerPlayer p, Consumer<Settings> what) {
		if (game.menus.mayChange(p)) game.menus.change(p, what);
		else p.sendSystemMessage(gray("Only whoever may change the settings can do that."));
	}
}
