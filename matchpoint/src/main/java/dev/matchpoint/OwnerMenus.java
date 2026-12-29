package dev.matchpoint;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

/**
 * The owner's powers for an owner without the mod, in the game's own dialogs. The same powers as the Players and
 * Everyone tabs of the panel, split into short pages so no page is a wall of buttons.
 */
class OwnerMenus {
	private final Game game;
	private final Owner owner;

	OwnerMenus(Game game, Owner owner) {
		this.game = game;
		this.owner = owner;
	}

	/** One button: what it says, what it does, and whether it asks Sure? first. */
	private record Power(String label, String help, String what, String text, boolean sure) {
		static Power of(String label, String help, String what) {
			return new Power(label, help, what, "", false);
		}
	}

	private record Group(String name, String help, List<Power> powers) {
	}

	/** The same powers for the panel, so both menus always offer the same. Null when they aren't here any more. */
	List<State.PowerGroup> forPanel(ServerPlayer me, String target) {
		List<Group> groups;
		if (target.equals("all")) groups = everyone();
		else if (target.equals("world")) groups = List.of(world());
		else {
			ServerPlayer player = game.server.getPlayerList().getPlayers().stream().filter(p -> p.getStringUUID().equals(target)).findFirst().orElse(null);
			if (player == null) return List.of();
			groups = groups(me, player);
		}
		List<State.PowerGroup> all = new ArrayList<>();
		for (Group group : groups) {
			State.PowerGroup to = new State.PowerGroup();
			to.name = group.name();
			to.help = group.help();
			for (Power power : group.powers()) {
				State.Power p = new State.Power();
				p.label = power.label();
				p.help = power.help();
				p.what = power.what();
				p.text = power.text();
				p.sure = power.sure();
				to.powers.add(p);
			}
			all.add(to);
		}
		return all;
	}

	// Pages

	/** Everyone who's here, and the pages for everyone at once and the whole world. */
	void list(ServerPlayer me, String message) {
		List<DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, ChatFormatting.GREEN));
		body.add(Menus.text("Pick someone, or everyone at once.", ChatFormatting.GRAY));
		List<ActionButton> actions = new ArrayList<>();
		List<String> recent = owner.recentLabels();
		for (int i = 0; i < recent.size(); i++) actions.add(Menus.action(Component.literal("Again: " + recent.get(i)).withStyle(i == 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GREEN), i == 0 ? "Does your last power once more, the same way." : "One of your recent powers, once more.", Menus.WIDE_BUTTON, "powers:again:" + i));
		actions.add(Menus.action(Component.literal("Everyone").withStyle(ChatFormatting.GOLD), "Powers for everyone at once.", Menus.BUTTON, "powers:all"));
		actions.add(Menus.action(Component.literal("The world").withStyle(ChatFormatting.AQUA), "Game speed, day and night, the weather.", Menus.BUTTON, "powers:world"));
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			String name = player.getPlainTextName() + (owner.isOwner(player) ? " (you)" : "");
			actions.add(Menus.action(Component.literal(name), about(player), Menus.BUTTON, "powers:p:" + player.getStringUUID()));
		}
		Menus.show(me, "Matchpoint: Owner powers", body, List.of(), actions, Menus.action("Back", null, "main"), false);
	}

	/** For /mp powers <name>: straight to one player's page. Only for the owner. */
	void openFor(ServerPlayer me, ServerPlayer player) {
		if (!game.mayControl(me)) return;
		player(me, player, null);
	}

	/** One player: what's going on with them, and a button for each kind of power. */
	private void player(ServerPlayer me, ServerPlayer player, String message) {
		String id = player.getStringUUID();
		List<DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, ChatFormatting.GREEN));
		body.add(Menus.text(about(player), ChatFormatting.WHITE));
		List<ActionButton> actions = new ArrayList<>();
		for (Group group : groups(me, player)) actions.add(Menus.action(group.name() + "...", group.help(), "powers:p:" + id + ":open:" + group.name()));
		Menus.show(me, "Matchpoint: " + player.getPlainTextName(), body, List.of(), actions, Menus.action("Back", null, "powers"), false);
	}

	private void group(ServerPlayer me, String where, String title, Group group, String message, String back) {
		List<DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, ChatFormatting.GREEN));
		body.add(Menus.text(group.help(), ChatFormatting.GRAY));
		List<ActionButton> actions = new ArrayList<>();
		for (Power power : group.powers()) {
			String to = where + ":" + (power.sure() ? "sure:" : "do:") + group.name() + ":" + power.what() + ":" + power.text();
			actions.add(Menus.action(power.label(), power.help(), to));
		}
		List<net.minecraft.server.dialog.Input> inputs = new ArrayList<>();
		if (group.name().equals("Message")) {
			inputs.add(new Input("message", new TextInput(Menus.WIDTH, Component.literal("Message (such as Pizza is here!)"), true, "", 100, Optional.empty())));
		}
		Menus.show(me, "Matchpoint: " + title + ": " + group.name(), body, inputs, actions, Menus.action("Back", null, back), false);
	}

	private void sure(ServerPlayer me, String where, String title, Group group, Power power) {
		List<DialogBody> body = List.of(Menus.text(power.help(), ChatFormatting.WHITE));
		List<ActionButton> actions = List.of(Menus.action(Component.literal("Yes, " + power.label().toLowerCase()).withStyle(ChatFormatting.RED), null, Menus.BUTTON,
			where + ":do:" + group.name() + ":" + power.what() + ":" + power.text()));
		Menus.show(me, "Matchpoint: " + title + ": Sure?", body, List.of(), actions, Menus.action("Back", null, where + ":open:" + group.name()), false);
	}

	// What's on each page

	private List<Group> groups(ServerPlayer me, ServerPlayer player) {
		boolean self = player == me;
		List<Group> groups = new ArrayList<>();
		List<Power> move = new ArrayList<>();
		if (!self) {
			move.add(Power.of("Bring here", "Moves them to you.", "bring"));
			move.add(Power.of("Go there", "Moves you to them.", "goto"));
			move.add(Power.of("Swap with me", "You and they trade places.", "swapme"));
			Contestant there = game.contestants.get(player.getUUID());
			if (game.phase() == Phase.FIGHT && there != null && there.in() && there.spot != null) move.add(Power.of("Back to start", "To where they started this round.", "start"));
			move.add(Power.of(owner.isFrozen(player) ? "Unfreeze" : "Freeze", "They can't move or do anything. Ends by itself after the round.", "freeze"));
			boolean watching = player.getUUID().equals(owner.watched());
			move.add(Power.of(watching ? "Stop watching" : "Watch them", watching ? "Puts you back where you were." : "See through their eyes in spectator mode. Click again to come back.", "watch"));
		}
		move.add(Power.of(owner.isFlying(player) ? "Stop flying" : "Let fly", "Fly by pressing jump twice, like in creative.", "fly"));
		groups.add(new Group("Move", self ? "Flying." : "Moving, freezing, flying and watching.", move));

		List<Power> help = new ArrayList<>();
		help.add(Power.of("Heal", "Full health and food, and no bad effects.", "heal"));
		help.add(Power.of(owner.isSafe(player) ? "Unprotect" : "Protect", "Nothing can hurt them, except falling out of the world.", "protect"));
		Contestant c = game.contestants.get(player.getUUID());
		if (game.phase() == Phase.FIGHT && c != null && c.in() && game.settings.usesLives()) help.add(Power.of("Extra life", "One more try before they're out.", "life"));
		if (game.phase() == Phase.FIGHT && c != null && c.lives > 1 && game.settings.usesLives()) help.add(Power.of("Take a life", "One try less. It can't take their last one.", "lesslife"));
		help.add(Power.of("Repair items", "Everything they carry is as good as new.", "repair"));
		int more = owner.hearts(player);
		help.add(new Power("More hearts" + (more > 0 ? ": +" + more : ""), "Two hearts on top, up to 100. It stays until you undo it.", "hearts", "more", false));
		help.add(new Power("Fewer hearts" + (more < 0 ? ": " + more : ""), "Two hearts less.", "hearts", "less", false));
		if (more != 0) help.add(new Power("Normal hearts", "Back to what everyone has.", "hearts", "normal", false));
		for (var boost : Owner.BOOSTS.keySet()) {
			boolean on = owner.boosts(player).contains(boost);
			help.add(new Power(Owner.BOOST_NAMES.get(boost) + (on ? ": On" : ": Off"), "Stays on until you turn it off, also after dying.", "boost", boost, false));
		}
		groups.add(new Group("Help and boosts", "Healing, protecting, and speed, strength, jumping or being invisible.", help));

		int size = owner.size(player);
		groups.add(new Group("Just for fun", "Launching, lightning, glowing and size.", List.of(
			Power.of("Launch", "Up into the air, and gently back down.", "launch"),
			Power.of("Lightning", "A harmless bolt right where they stand.", "lightning"),
			Power.of("Fireworks", "Three rockets above them.", "fireworks"),
			Power.of(owner.isGlowing(player) ? "Stop glowing" : "Glow", "An outline everyone can see through walls.", "glow"),
			new Power("Size: " + (size < 0 ? "Tiny" : size > 0 ? "Giant" : "Normal"), "Click for the next size: tiny, normal or giant.", "size", size == 0 ? "giant" : size > 0 ? "tiny" : "normal", false))));

		if (!self) groups.addAll(trolls("Harmless pranks, only for them.", List.of(player)));

		if (!self) {
			List<Power> stop = new ArrayList<>();
			for (Limit limit : Limit.values()) {
				boolean stopped = owner.blocks(player, limit);
				stop.add(new Power(limit.label + (stopped ? ": Stopped" : ": Allowed"), stopped ? "They can't do this. Click to allow it again." : "Click so they can't do this: " + limit.what + ".", "limit", limit.name(), false));
			}
			groups.add(new Group("Stop them from", "Building, opening chests, using items, fighting or chatting. It stays until you allow it again.", stop));
			groups.add(new Group("Give them", "A copy of what you hold.", List.of(Power.of("What I hold", "A copy of the item in your hand.", "givehand"),
				Power.of("A surprise", "One random item.", "surprise"))));
		}

		if (!self) groups.add(new Group("Message", "A message on just their screen, and in their chat.", List.of(Power.of("Send", "Sends what you typed above to them only.", "tell"))));

		List<Power> round = new ArrayList<>();
		if (game.phase() == Phase.FIGHT && c != null && c.in()) round.add(Power.of("Take out", "They watch the rest of the round. Nobody gets the kill.", "out"));
		if (game.canPutIn(player)) round.add(Power.of("Put in", "Lets them play in this round, with the same gear as someone else.", "in"));
		round.add(new Power("Empty items", "Takes away everything they carry.", "empty", "", true));
		if (!self) round.add(new Power("Kick", "Takes them out of your world. They can join again.", "kick", "", true));
		groups.add(new Group("This round", "Taking out, putting in, emptying items and kicking.", round));
		return groups;
	}

	private List<Group> everyone() {
		List<ServerPlayer> others = game.server.getPlayerList().getPlayers().stream().filter(p -> !owner.isOwner(p)).toList();
		List<ServerPlayer> all = game.server.getPlayerList().getPlayers();
		List<Group> groups = new ArrayList<>();
		if (!others.isEmpty()) {
			groups.add(new Group("Everyone but you", "Moving, freezing, launching, glowing, lightning and giving.", List.of(
				Power.of("Bring all", "Moves everyone to you.", "bring"),
				Power.of(allOf(others, owner::isFrozen) ? "Unfreeze all" : "Freeze all", "Nobody can move or do anything. Ends by itself after the round.", "freeze"),
				Power.of("Launch all", "Everyone up into the air, and gently back down.", "launch"),
				Power.of(allOf(others, owner::isGlowing) ? "Stop all glowing" : "Glow all", "An outline everyone can see through walls.", "glow"),
				Power.of("Lightning", "A harmless bolt on everyone but you.", "lightning"),
				Power.of("Give what I hold", "Everyone gets a copy of the item in your hand.", "givehand"),
				Power.of("A surprise for all", "Everyone gets a random item, each their own.", "surprise"),
				Power.of("Fireworks", "Three rockets above everyone.", "fireworks"))));
		}
		if (!others.isEmpty()) groups.addAll(trolls("Harmless pranks on everyone but you.", others));
		List<Power> you = new ArrayList<>();
		you.add(Power.of("Heal all", "Full health and food for everyone.", "heal"));
		you.add(Power.of("Repair all", "Everything everyone carries is as good as new.", "repair"));
		you.add(Power.of(allOf(all, owner::isFlying) ? "Stop flying" : "Let all fly", "Fly by pressing jump twice, like in creative.", "fly"));
		for (var boost : Owner.BOOSTS.keySet()) {
			boolean on = allOf(all, p -> owner.boosts(p).contains(boost));
			you.add(new Power(Owner.BOOST_NAMES.get(boost) + (on ? ": On" : ": Off"), "For everyone, until you turn it off.", "boost", boost, false));
		}
		you.add(new Power("Undo all my powers", "Unfreezes, stops flying, glowing, boosts, sizes, protection and every prank, for everyone. What you stopped people from doing stays.", "undoall", "", true));
		groups.add(new Group("Everyone, you too", "Healing, flying and boosts for all, and undoing all your powers at once.", you));
		if (!others.isEmpty()) {
			List<Power> stop = new ArrayList<>();
			for (Limit limit : Limit.values()) {
				boolean stopped = allOf(others, p -> owner.blocks(p, limit));
				stop.add(new Power(limit.label + (stopped ? ": Stopped" : ": Allowed"), stopped ? "Nobody but you can do this. Click to allow it again." : "Click so nobody but you can do this: " + limit.what + ".", "limit", limit.name(), false));
			}
			stop.add(new Power("Allow everything", "Lets everyone do everything again, also who isn't here right now.", "unlimit", "", true));
			groups.add(new Group("Stop all friends from", "Building, opening chests, using items, fighting or chatting.", stop));
		}
		if (game.phase() == Phase.FIGHT) {
			groups.add(new Group("During the fight", "Supply drops, monsters, swapping places, sudden death and ending the round.", List.of(
				Power.of("Supply drop", "A chest with loot, right now.", "supplies"),
				Power.of("Monsters", "A wave of monsters, right now.", "wave"),
				Power.of("Swap places", "Everyone who's playing swaps places.", "swap"),
				Power.of("Swap two", "Two players, picked at random, trade places.", "swaptwo"),
				Power.of("Back to the start", "Everyone goes back to where they started.", "start"),
				Power.of("Add a twist", "A random twist on top, right now.", "twist"),
				Power.of("Loot for all", "Three random items for everyone.", "loot"),
				Power.of("Show everyone", "Everyone is outlined for 10 seconds.", "reveal"),
				new Power("One more minute", "On top of the time that's left.", "minute", "more", false),
				new Power("One minute less", "Off the time that's left.", "minute", "less", false),
				new Power("Sudden death", "Outlines everyone, stops healing and closes the border.", "sudden", "", true),
				new Power("End round", "Whoever is ahead now wins.", "finish", "", true))));
			List<Power> sudden = new ArrayList<>();
			sudden.add(new Power("Surprise me", "Any of these, by chance.", "event", "random", false));
			for (Events.Event e : Events.ALL) if (game.events.can(e)) sudden.add(new Power(e.label(), e.about(), "event", e.key(), false));
			if (sudden.size() > 1) groups.add(new Group("Make something happen", "Meteors, a swap, moon gravity, whatever this map has up its sleeve.", sudden));
		}
		groups.add(new Group("On the big screen", "A countdown, a coin flip, a random name, fireworks.", List.of(
			new Power("Count down from 3", "Big numbers on everyone's screen, then GO!", "countdown", "3", false),
			new Power("Count down from 10", "The same, but longer.", "countdown", "10", false),
			Power.of("Flip a coin", "Heads or tails, for everyone to see.", "flip"),
			Power.of("Roll a die", "A number from 1 to 6, for everyone to see.", "dice"),
			Power.of("Pick someone", "The names spin by and one comes out.", "pick"),
			Power.of("Fireworks show", "10 seconds of rockets all around.", "show"))));
		groups.add(new Group("Message", "A message on everyone's screen and in chat.", List.of(Power.of("Show", "Shows what you typed above.", "say"))));
		return groups;
	}

	/** The pranks, one page for each kind, and the slow-burn ones that stay on. */
	private List<Group> trolls(String about, List<ServerPlayer> who) {
		List<Group> groups = new ArrayList<>();
		List<Power> slow = new ArrayList<>();
		for (Sneaky.Troll t : Sneaky.ALL) {
			boolean on = allOf(who, p -> owner.sneaky.has(p, t.key()));
			slow.add(new Power(t.name() + (on ? ": On" : ": Off"), t.help() + " Stays on until you turn it off.", "sneaky", t.key(), false));
		}
		List<Power> quick = new ArrayList<>(List.of(new Power("Random prank", "One of the small ones, picked for you.", "troll", "random", false)));
		if (who.size() > 1) quick.add(Power.of("Prank machine: " + (owner.machine() ? "On" : "Off"), "Every few minutes a small random prank on a random friend, until you turn it off. You get a word about each one.", "machine"));
		groups.add(new Group("Surprise pranks", "A random one now, or one every few minutes by itself.", quick));
		groups.add(new Group("Slow burn", "Sneaky pranks that stay on until you turn them off, and do something small now and then.", slow));
		for (String name : Trolls.GROUPS) {
			List<Power> powers = Trolls.ALL.stream().filter(t -> t.group().equals(name)).map(t -> new Power(t.name(), t.help(), "troll", t.key(), false)).toList();
			groups.add(new Group(name, about + " " + String.join(", ", powers.stream().map(Power::label).toList()) + ".", powers));
		}
		return groups;
	}

	private Group world() {
		String speed = owner.speed();
		String next = speed.equals("normal") ? "slow" : speed.equals("slow") ? "fast" : "normal";
		return new Group("The world", "It's back to normal speed after the round.", List.of(
			new Power("Speed: " + Character.toUpperCase(speed.charAt(0)) + speed.substring(1), "Click for slow motion, then fast, then normal again.", "speed", next, false),
			Power.of("Day", "Morning, right now.", "day"),
			Power.of("Night", "Nightfall, right now.", "night"),
			Power.of("Clear sky", "No more rain.", "clear"),
			Power.of("Rain", "A rain shower.", "rain"),
			Power.of("Storm", "Thunder and rain.", "storm")));
	}

	private static boolean allOf(List<ServerPlayer> players, Predicate<ServerPlayer> test) {
		return !players.isEmpty() && players.stream().allMatch(test);
	}

	/** What's going on with them, in one line. */
	private String about(ServerPlayer player) {
		List<String> flags = new ArrayList<>();
		if (owner.isFrozen(player)) flags.add("frozen");
		if (owner.isSafe(player)) flags.add("protected");
		if (owner.isFlying(player)) flags.add("can fly");
		if (owner.isGlowing(player)) flags.add("glowing");
		long stopped = java.util.Arrays.stream(Limit.values()).filter(l -> owner.blocks(player, l)).count();
		if (stopped > 0) flags.add(stopped == 1 ? "1 thing stopped" : stopped + " things stopped");
		int boosts = owner.boosts(player).size();
		if (boosts > 0) flags.add(boosts == 1 ? "1 boost" : boosts + " boosts");
		if (player.getUUID().equals(owner.watched())) flags.add("you're watching");
		String health = Game.hearts(player.getHealth());
		return player.getPlainTextName() + ": " + health + (flags.isEmpty() ? "" : ", " + String.join(", ", flags));
	}

	// Clicks

	/**
	 * powers, powers:all, powers:world or powers:p:id, then :open:group, :sure:group:what:text or :do:group:what:text.
	 * Everything comes from the owner's computer, so it's all checked again.
	 */
	void click(ServerPlayer me, String[] parts, CompoundTag data) {
		if (parts.length < 2) {
			list(me, null);
			return;
		}
		String where;
		String title;
		ServerPlayer player = null;
		int i;
		List<Group> groups;
		if (parts[1].equals("p") && parts.length > 2) {
			try {
				player = game.server.getPlayerList().getPlayer(UUID.fromString(parts[2]));
			} catch (IllegalArgumentException e) {
				player = null;
			}
			if (player == null) {
				list(me, "They aren't here any more.");
				return;
			}
			where = "powers:p:" + parts[2];
			title = player.getPlainTextName();
			groups = groups(me, player);
			i = 3;
		} else if (parts[1].equals("all")) {
			where = "powers:all";
			title = "Everyone";
			groups = everyone();
			i = 2;
		} else if (parts[1].equals("again")) {
			String which = parts.length > 2 && parts[2].matches("[0-2]") ? parts[2] : "0";
			List<String> recent = owner.recentLabels();
			String label = Integer.parseInt(which) < recent.size() ? recent.get(Integer.parseInt(which)) : "";
			do_(me, "again", which, null);
			list(me, label.isEmpty() ? null : "Again: " + label);
			return;
		} else if (parts[1].equals("world")) {
			where = "powers:world";
			title = "The world";
			groups = List.of(world());
			i = 2;
		} else {
			list(me, null);
			return;
		}
		String back = player != null ? where : groups.size() == 1 ? "powers" : "powers:all";
		if (parts.length <= i) {
			if (player != null) player(me, player, null);
			else if (groups.size() == 1) group(me, where, title, groups.getFirst(), null, "powers");
			else everyonePage(me, groups, null);
			return;
		}
		String kind = parts[i];
		Group group = parts.length > i + 1 ? groups.stream().filter(g -> g.name().equals(parts[i + 1])).findFirst().orElse(null) : null;
		if (group == null) {
			if (player != null) player(me, player, null);
			else list(me, null);
			return;
		}
		if (kind.equals("open") || parts.length < i + 4) {
			group(me, where, title, group, null, back);
			return;
		}
		String what = parts[i + 2], text = parts[i + 3];
		Power power = group.powers().stream().filter(p -> p.what().equals(what) && p.text().equals(text)).findFirst().orElse(null);
		// Only what the page really offers, so an old or made-up click does nothing.
		if (power == null) {
			group(me, where, title, group, null, back);
			return;
		}
		if (kind.equals("sure")) {
			sure(me, where, title, group, power);
			return;
		}
		if (what.equals("say") || what.equals("tell")) {
			String typed = data.getStringOr("message", "").strip();
			if (typed.isEmpty()) {
				group(me, where, title, group, null, back);
				return;
			}
			do_(me, what, typed, what.equals("tell") ? player : null);
		} else {
			do_(me, what, text, player);
		}
		// What really happened, also when nothing did.
		String done = owner.result() == null ? power.label() : owner.result();
		if (what.equals("kick") && player != null) {
			list(me, "Kicked " + title);
			return;
		}
		// The page again, with the buttons as they are now.
		List<Group> now = player != null ? groups(me, player) : parts[1].equals("world") ? List.of(world()) : everyone();
		Group again = now.stream().filter(g -> g.name().equals(group.name())).findFirst().orElse(null);
		if (again == null) {
			if (player != null) player(me, player, done);
			else list(me, done);
			return;
		}
		// Watching puts the owner in someone else's view, so the menu gets out of the way.
		if (what.equals("watch")) {
			Menus.close(me);
			return;
		}
		group(me, where, title, again, done, back);
	}

	private void everyonePage(ServerPlayer me, List<Group> groups, String message) {
		List<DialogBody> body = new ArrayList<>();
		if (message != null) body.add(Menus.text(message, ChatFormatting.GREEN));
		body.add(Menus.text("Powers for everyone at once.", ChatFormatting.GRAY));
		List<ActionButton> actions = new ArrayList<>();
		for (Group group : groups) actions.add(Menus.action(group.name() + "...", group.help(), "powers:all:open:" + group.name()));
		Menus.show(me, "Matchpoint: Everyone", body, List.of(), actions, Menus.action("Back", null, "powers"), false);
	}

	private void do_(ServerPlayer me, String what, String text, ServerPlayer player) {
		JsonObject json = new JsonObject();
		json.addProperty("do", what);
		if (!text.isEmpty()) json.addProperty("text", text);
		if (player != null) json.addProperty("player", player.getStringUUID());
		owner.act(me, Settings.GSON.toJson(json));
	}
}
