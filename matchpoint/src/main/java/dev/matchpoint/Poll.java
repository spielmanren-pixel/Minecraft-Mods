package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Everyone decides together what to play next. A page with up to seven games opens for everybody, with the mod or
 * without it, the votes pile up under them, and whatever wins starts by itself.
 */
final class Poll {
	static final int SECONDS = 20;
	private static final int MOST = 7;

	/** A game, or one of the presets when there's an id. */
	private record Choice(Settings.Goal goal, String preset, String label, String icon, String line) {
	}

	private final Game game;
	private List<Choice> choices = List.of();
	private final Map<UUID, Integer> votes = new HashMap<>();
	/** Who asked. The game starts in their name. */
	private UUID by;
	private int left;

	Poll(Game game) {
		this.game = game;
	}

	boolean open() {
		return !choices.isEmpty();
	}

	List<String> labels() {
		return choices.stream().map(Choice::label).toList();
	}

	/** Asks everyone. Gives back what went wrong, or null. */
	String start(ServerPlayer p) {
		if (open()) {
			show(p);
			return null;
		}
		if (game.phase() != Phase.IDLE && game.phase() != Phase.ENDED || game.night != null || game.isBetweenRounds() || game.replaying()) return "That works once this game is over.";
		game.menus.begin(p);
		if (!game.menus.mayChange(p) || !game.menus.mayStart(p)) return "Only whoever may set up and start games can ask everyone. Say what you'd like with /mp wish.";
		int here = (int) players().count();
		List<Choice> all = new ArrayList<>();
		// What people said they'd like comes first, then the presets that are played most, then whatever fits this many.
		Map<Settings.Goal, Integer> wanted = new HashMap<>();
		game.wishes.forEach((id, goal) -> wanted.merge(goal, 1, Integer::sum));
		wanted.entrySet().stream().sorted(Comparator.comparingInt(e -> -e.getValue())).limit(4).forEach(e -> all.add(of(Mode.of(e.getKey()))));
		game.presets.all().stream().filter(x -> x.played > 0).sorted(Comparator.comparingInt(x -> -x.played)).limit(2).forEach(x -> all.add(new Choice(null, x.id, x.name, x.picture(), x.look().summary().replace("  -  ", ", "))));
		List<Mode> others = new ArrayList<>(Mode.ALL.stream().filter(m -> m.goal() != Settings.Goal.RANDOM && m.least() <= Math.max(2, here) && !wanted.containsKey(m.goal())).toList());
		Collections.shuffle(others);
		for (Mode m : others) if (all.size() < MOST) all.add(of(m));
		choices = List.copyOf(all.subList(0, Math.min(MOST, all.size())));
		votes.clear();
		by = p.getUUID();
		left = SECONDS * 20;
		game.broadcast(Component.literal("What should we play? ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD).append(Component.literal("[Vote]")
			.withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp poll")))));
		game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f);
		players().forEach(this::show);
		return null;
	}

	private static Choice of(Mode m) {
		return new Choice(m.goal(), null, m.label(), m.icon(), m.line());
	}

	private java.util.stream.Stream<ServerPlayer> players() {
		return List.copyOf(game.server.getPlayerList().getPlayers()).stream().filter(game::plays);
	}

	void tick() {
		if (!open()) return;
		if (game.phase() != Phase.IDLE && game.phase() != Phase.ENDED) {
			// Somebody started a game in the meantime. The page would only be in the way.
			close();
			return;
		}
		left--;
		long here = players().count();
		if (here > 0 && votes.size() >= here && left > 40) left = 40;
		if (left > 0 && left <= 60 && left % 20 == 0) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.3f);
		if (left <= 0) finish();
	}

	private String title() {
		return "What should we play?";
	}

	private void show(ServerPlayer p) {
		Chest.open(p, title(), page -> {
			if (!open()) {
				page.put(22, Chest.picture("clock", Chest.text("The vote is over", ChatFormatting.WHITE), List.of()), (Runnable) null);
				return;
			}
			int seconds = (left + 19) / 20, from = 22 - choices.size() / 2;
			Integer mine = votes.get(p.getUUID());
			page.put(4, Chest.picture("clock", Chest.text(seconds + (seconds == 1 ? " second left" : " seconds left"), seconds <= 5 ? ChatFormatting.RED : ChatFormatting.YELLOW),
				Chest.wrap(mine == null ? "Click what you want to play. Most votes wins, and it starts right away." : "You can still change your mind.", ChatFormatting.GRAY)), (Runnable) null);
			for (int i = 0; i < choices.size(); i++) {
				Choice c = choices.get(i);
				int number = i;
				boolean on = mine != null && mine == i;
				List<String> who = votes.entrySet().stream().filter(e -> e.getValue() == number).map(e -> game.server.getPlayerList().getPlayer(e.getKey())).filter(java.util.Objects::nonNull).map(ServerPlayer::getPlainTextName).toList();
				List<Component> about = new ArrayList<>(Chest.wrap(c.line, ChatFormatting.WHITE));
				if (c.goal != null) {
					about.add(Component.empty());
					about.addAll(Chest.wrap(c.goal.help, ChatFormatting.GRAY));
				}
				about.add(Component.empty());
				about.addAll(Chest.wrap(who.isEmpty() ? "No votes yet" : String.join(", ", who), ChatFormatting.GREEN));
				ItemStack picture = Chest.picture(c.icon, Component.literal(c.label).withStyle(on ? ChatFormatting.GREEN : c.preset != null ? ChatFormatting.GOLD : ChatFormatting.AQUA, ChatFormatting.BOLD), about);
				page.put(from + i, on ? Chest.shining(picture) : picture, () -> vote(p, number));
				page.put(from + i + 9, Chest.picture(new ItemStack(Play.item(who.isEmpty() ? "gray_stained_glass_pane" : on ? "lime_stained_glass_pane" : "light_blue_stained_glass_pane"), Math.max(1, who.size())),
					Chest.text(who.isEmpty() ? "No votes yet" : who.size() == 1 ? "1 vote" : who.size() + " votes", who.isEmpty() ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN), List.of()), () -> vote(p, number));
			}
			if (!p.getUUID().equals(by) && !game.mayControl(p)) return;
			page.put(48, Chest.picture("lime_dye", Chest.text("That's enough", ChatFormatting.GREEN), Chest.wrap("Whatever has the most votes now starts.", ChatFormatting.GRAY)), () -> left = Math.min(left, 1));
			page.put(50, Chest.picture("barrier", Chest.text("Never mind", ChatFormatting.RED), Chest.wrap("Ends the vote, and nothing starts.", ChatFormatting.GRAY)), () -> {
				close();
				game.broadcast(Component.literal(p.getPlainTextName() + " ended the vote").withStyle(ChatFormatting.GRAY));
			});
		});
	}

	void vote(ServerPlayer p, int number) {
		if (!open() || number < 0 || number >= choices.size() || !game.plays(p)) return;
		if (Integer.valueOf(number).equals(votes.put(p.getUUID(), number))) return;
		players().forEach(o -> Game.soundFor(o, SoundEvents.NOTE_BLOCK_PLING.value(), 1 + votes.size() * 0.08f));
	}

	/** Someone left, and their vote with them. */
	void forget(ServerPlayer p) {
		votes.remove(p.getUUID());
	}

	private boolean can(ServerPlayer p) {
		return p != null && game.menus.mayChange(p) && game.menus.mayStart(p);
	}

	private void close() {
		choices = List.of();
		for (ServerPlayer p : List.copyOf(game.server.getPlayerList().getPlayers())) if (Chest.titled(p, title())) p.closeContainer();
	}

	private void finish() {
		List<Choice> asked = choices;
		close();
		ServerPlayer starter = game.server.getPlayerList().getPlayer(by);
		if (votes.isEmpty()) {
			game.broadcast(Component.literal("Nobody voted, so nothing starts.").withStyle(ChatFormatting.GRAY));
			return;
		}
		int[] count = new int[asked.size()];
		votes.values().forEach(i -> count[i]++);
		int most = java.util.Arrays.stream(count).max().orElse(0);
		List<Choice> best = new ArrayList<>();
		for (int i = 0; i < count.length; i++) if (count[i] == most) best.add(asked.get(i));
		Choice won = best.get(game.random().nextInt(best.size()));
		game.title(Component.literal(won.label + "!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), Component.literal(best.size() > 1 ? "It was a tie, so luck decided" : most + " of " + votes.size() + " voted for it").withStyle(ChatFormatting.GRAY), 50);
		game.broadcast(Component.literal("Next up: ").withStyle(ChatFormatting.GRAY).append(Component.literal(won.label).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
		game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1.3f);
		// Whoever asked may have left. Then it starts for someone else who can.
		if (!can(starter)) starter = game.server.getPlayerList().getPlayers().stream().filter(this::can).findFirst().orElse(null);
		if (starter == null) {
			game.broadcast(Component.literal("Nobody who's here may start it, so it has to wait for the owner.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (won.preset != null) game.menus.usePreset(starter, won.preset);
		else game.menus.replace(starter, Mode.pick(game.menus.settingsOf(starter), won.goal));
		game.menus.click(starter, "start");
	}
}
