package dev.matchpoint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.matchpoint.Options.Option;
import dev.matchpoint.Options.Page;
import dev.matchpoint.Options.Section;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.BooleanInput;
import net.minecraft.server.dialog.input.InputControl;
import net.minecraft.server.dialog.input.NumberRangeInput;
import net.minecraft.server.dialog.input.SingleOptionInput;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * The menu for friends without the mod, made of the game's own dialogs. Every click comes back to the server, which
 * checks again whether that player may do it.
 */
public class Menus {
	public static final Identifier CLICK = Matchpoint.id("menu");
	static final int WIDTH = 300;
	/** Buttons side by side, like the tabs of the owner's panel. */
	private static final int COLUMNS = 3;
	static final int BUTTON = 98;
	/** As wide as a whole line of buttons. */
	static final int WIDE_BUTTON = 300;
	/** Numbers with a longer range than this are typed instead, because a slider couldn't hit them. */
	private static final int LONGEST_SLIDER = 150;
	private static final int LONGEST_LIST = 1000;

	private final Game game;
	private final Path file;
	/** The owner's settings as their panel last sent them, with what friends changed since. Null until then. */
	private Settings shared;
	private UUID syncedBy;
	/** What the owner's panel doesn't know yet. */
	private final JsonObject pending = new JsonObject();
	/** Settings of friends who have their own. */
	private final Map<String, JsonObject> own = new HashMap<>();
	private final Set<UUID> invited = new HashSet<>();
	/** Who asked to start, and with what. */
	private final Map<UUID, Settings> requests = new HashMap<>();

	/** The settings themselves, so an owner without the mod finds them the way they left them. */
	private final Path sharedFile;
	private boolean sharedChanged;

	Menus(Game game, Path file) {
		this.game = game;
		this.file = file;
		hub = new Hub(game, this);
		stats = new StatsPage(game, this);
		sharedFile = file.resolveSibling("matchpoint-settings.json");
		try {
			if (Files.exists(sharedFile)) shared = Settings.fromJson(Files.readString(sharedFile));
		} catch (IOException | RuntimeException e) {
			Matchpoint.LOGGER.warn("Could not read {}", sharedFile, e);
		}
		try {
			if (!Files.exists(file)) return;
			JsonObject saved = Settings.GSON.fromJson(Files.readString(file), JsonObject.class);
			if (saved != null) saved.entrySet().stream().filter(e -> e.getValue().isJsonObject()).forEach(e -> own.put(e.getKey(), e.getValue().getAsJsonObject()));
		} catch (IOException | JsonParseException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	// Who may do what

	boolean mayChange(ServerPlayer player) {
		return game.mayControl(player) || shared != null && shared.mayChange(player.getStringUUID());
	}

	boolean mayStart(ServerPlayer player) {
		return game.mayControl(player) || shared != null && shared.mayStart(player.getStringUUID());
	}

	boolean mayStop(ServerPlayer player) {
		return game.mayControl(player) || mayStart(player) && shared.startersStop;
	}

	boolean mayOpen(ServerPlayer player) {
		return mayChange(player) || mayStart(player);
	}

	// The panel for friends who have the mod

	boolean friendMayChange(ServerPlayer player) {
		return shared != null && mayChange(player);
	}

	boolean friendMayStart(ServerPlayer player) {
		return shared != null && mayStart(player);
	}

	boolean friendMayStop(ServerPlayer player) {
		return shared != null && mayStop(player);
	}

	/** What their panel shows. */
	Settings viewFor(ServerPlayer player) {
		return shared == null ? null : settingsOf(player);
	}

	/** Their panel changed something. Only what friends may change is kept. */
	void changeFromPanel(ServerPlayer player, Settings after) {
		if (shared == null || after == null || !mayChange(player) || game.mayControl(player)) return;
		Settings before = settingsOf(player);
		// Loadouts are always the owner's.
		after.loadouts = before.loadouts;
		changed(player, before.copy(), after);
	}

	void startFromPanel(ServerPlayer player) {
		if (shared == null || game.mayControl(player)) return;
		askToStart(player, true);
	}

	/** The panel's Stop, Fight now, +1 minute, Pause and Reset. */
	void controlFromPanel(ServerPlayer player, String what) {
		if (shared == null || game.mayControl(player) || !mayStop(player) || !Set.of("stop", "skip", "more", "pause", "reset").contains(what)) return;
		game.control(player, what);
	}

	private boolean hasOwn(ServerPlayer player) {
		return shared.menuKind == Settings.MenuKind.OWN && !game.mayControl(player);
	}

	// Staying the same as the owner's panel

	/** The owner's panel sent its settings. */
	void sync(ServerPlayer owner, Settings settings) {
		shared = settings;
		sharedChanged = true;
		syncedBy = owner.getUUID();
		if (!pending.isEmpty()) shared = merge(shared, pending);
		tellFriends();
	}

	/** Friends hear it when they get the menu, and with the mod their Esc menu gets the button. */
	private void tellFriends() {
		for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
			boolean before = invited.contains(player.getUUID());
			if (mayOpen(player)) invite(player);
			else invited.remove(player.getUUID());
			// Friends with the mod get the button in their Esc menu.
			if (before != invited.contains(player.getUUID())) game.sendState(player);
		}
	}

	/** Tells someone that they have a menu, once. */
	void invite(ServerPlayer player) {
		if (shared == null || game.mayControl(player) || !mayOpen(player) || !invited.add(player.getUUID())) return;
		player.sendSystemMessage(Component.literal("You can use the Matchpoint menu! ").withStyle(ChatFormatting.AQUA).append(button("[Open it]", "main", "Or type /matchpoint, or press the Quick Actions key (G unless you changed it)")));
	}

	void forget(ServerPlayer player) {
		previewing.remove(player.getUUID());
		invited.remove(player.getUUID());
		requests.remove(player.getUUID());
		hub.forget(player);
		stats.forget(player);
	}

	/** What friends changed since the last time, for the owner's panel. Null when there's nothing. */
	JsonObject takeChanges(ServerPlayer owner) {
		if (pending.isEmpty() || !owner.getUUID().equals(syncedBy)) return null;
		JsonObject changes = pending.deepCopy();
		List.copyOf(pending.keySet()).forEach(pending::remove);
		return changes;
	}

	/** The same settings with some of them replaced. */
	public static Settings merge(Settings settings, JsonObject changes) {
		JsonObject all = Settings.GSON.fromJson(settings.toJson(), JsonObject.class);
		changes.entrySet().forEach(e -> all.add(e.getKey(), e.getValue()));
		return Settings.fromJson(all.toString());
	}

	Settings settingsOf(ServerPlayer player) {
		if (!hasOwn(player)) return shared;
		JsonObject saved = own.get(player.getStringUUID());
		Settings settings = saved == null ? shared.copy() : Settings.fromJson(saved.toString()).keepOwner(shared);
		// Only the owner can make loadouts, so they are always the owner's.
		settings.loadouts = shared.loadouts;
		return settings;
	}

	/** Keeps what someone changed. */
	private void changed(ServerPlayer player, Settings before, Settings after) {
		after.clamp();
		// Who may use the menu is only the owner's to say.
		if (!game.mayControl(player)) after.keepOwner(shared);
		JsonObject old = Settings.GSON.fromJson(before.toJson(), JsonObject.class);
		JsonObject now = Settings.GSON.fromJson(after.toJson(), JsonObject.class);
		JsonObject changes = new JsonObject();
		for (Map.Entry<String, JsonElement> e : now.entrySet()) {
			if (!e.getKey().equals("loadouts") && !e.getValue().equals(old.get(e.getKey()))) changes.add(e.getKey(), e.getValue());
		}
		if (changes.isEmpty()) return;
		if (hasOwn(player)) {
			now.remove("loadouts");
			own.put(player.getStringUUID(), now);
			save();
			return;
		}
		shared = after;
		sharedChanged = true;
		if (Settings.OWNER_ONLY.stream().anyMatch(changes::has)) tellFriends();
		changes.entrySet().forEach(e -> pending.add(e.getKey(), e.getValue()));
		ServerPlayer owner = owner();
		if (owner == null) return;
		if (owner != player) {
			List<String> what = new ArrayList<>(Options.all().stream().filter(o -> !(o instanceof Options.Special) && changes.has(o.key) && o.shown(after)).map(o -> o.label(after) + ": " + o.value(after)).distinct().limit(4).toList());
			if (changes.has("twists")) what.add("Twists: " + (after.twists.isEmpty() ? "None" : String.join(" + ", after.twists.stream().map(t -> t.label).toList())));
			if (changes.has("items")) what.add("Item list");
			owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " changed " + (what.isEmpty() ? "the settings" : String.join(", ", what))).withStyle(ChatFormatting.GRAY));
		}
		game.sendState(owner);
	}

	/** With the world, so changing something doesn't write to disk every time. */
	void saveShared() {
		if (!sharedChanged || shared == null) return;
		sharedChanged = false;
		try {
			Files.writeString(sharedFile, shared.toJson());
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", sharedFile, e);
		}
	}

	private void save() {
		try {
			Files.writeString(file, Settings.GSON.toJson(own));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Whoever's panel these settings come from, or null when they aren't here. */
	private ServerPlayer owner() {
		return syncedBy == null ? null : game.server.getPlayerList().getPlayer(syncedBy);
	}

	/** The first pages, made of pictures to click. */
	final Hub hub;
	final StatsPage stats;

	boolean powers(ServerPlayer player) {
		return game.mayControl(player) && !previewing.contains(player.getUUID());
	}

	boolean previews(ServerPlayer player) {
		return previewing.contains(player.getUUID());
	}

	boolean asksFirst(ServerPlayer player) {
		return shared.askFirst && !game.mayControl(player);
	}

	/** Changes something for someone who may, and keeps it. */
	void change(ServerPlayer player, java.util.function.Consumer<Settings> how) {
		if (shared == null || !mayChange(player)) return;
		Settings before = settingsOf(player), after = before.copy();
		after.loadouts = before.loadouts;
		how.accept(after);
		changed(player, before, after);
	}

	void replace(ServerPlayer player, Settings after) {
		if (shared == null || !mayChange(player)) return;
		Settings before = settingsOf(player);
		after.loadouts = before.loadouts;
		if (after != before) changed(player, before, after);
	}

	/** The same as a click on a button that goes there. */
	void click(ServerPlayer player, String to) {
		onClick(player, to(to));
	}

	/** The tabs this player has: the owner gets one more, unless they're looking at what friends see. */
	private List<Page> pages(ServerPlayer player) {
		return game.mayControl(player) && !previewing.contains(player.getUUID()) ? Options.PAGES : Options.SHARED;
	}

	// Clicks

	/** The owner looking at what friends get, so nothing only the owner has is in it. */
	private final Set<UUID> previewing = new java.util.HashSet<>();

	public void open(ServerPlayer player, boolean preview) {
		if (preview && game.mayControl(player)) previewing.add(player.getUUID());
		else previewing.remove(player.getUUID());
		open(player);
	}

	public void open(ServerPlayer player) {
		// An owner without the mod has no panel to send its settings, so they start from the last game's.
		if (shared == null && game.mayControl(player)) {
			shared = game.settings.copy();
			sharedChanged = true;
		}
		if (shared == null || !mayOpen(player)) {
			String owner = game.ownerName();
			player.sendSystemMessage(Component.literal((owner.isEmpty() ? "The owner" : owner + ", the owner,") + " hasn't turned on the Matchpoint menu for you. They can, in the Friends part of their Owner page. Your own page is open instead.").withStyle(ChatFormatting.GRAY));
			me(player, new String[] {"me"});
			return;
		}
		main(player, null);
	}

	static void close(ServerPlayer player) {
		player.connection.send(ClientboundClearDialogPacket.INSTANCE);
	}

	/**
	 * Someone clicked something. The data may be anything, because it comes from their computer.
	 * "save:1:..." first keeps what was filled in on tab 1, then does the rest, so switching tabs never loses anything.
	 */
	public void onClick(ServerPlayer player, Tag payload) {
		CompoundTag data = payload instanceof CompoundTag tag ? tag : new CompoundTag();
		String to = data.getStringOr("to", "main");
		String[] parts = to.split(":", -1);
		// The replay controls are only ever the owner's.
		if (parts[0].equals("replay")) {
			if (parts.length == 1 && game.mayControl(player)) {
				game.replays.open(player, null);
				return;
			}
			if (game.mayControl(player)) game.replays.click(player, parts);
			return;
		}
		if (parts[0].equals("powers")) {
			if (game.mayControl(player)) game.ownerMenus.click(player, parts, data);
			return;
		}
		if (parts[0].equals("hero")) {
			close(player);
			String problem = parts.length == 2 ? game.heroes.pick(player, parts[1]) : null;
			if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
			return;
		}
		if (parts[0].equals("card")) {
			String problem = parts.length == 2 ? game.pickCard(player, number(parts[1])) : null;
			if (problem != null) {
				close(player);
				player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
			}
			return;
		}
		// Everyone's own page: nothing on it changes the game for others.
		if (parts[0].equals("me")) {
			me(player, parts);
			return;
		}
		if (parts[0].equals("allow") || parts[0].equals("deny")) {
			if (game.mayControl(player) && parts.length == 2) answer(player, parts[1], parts[0].equals("allow"));
			return;
		}
		if (shared == null || !mayOpen(player)) {
			open(player);
			return;
		}
		String message = null;
		if (parts[0].equals("save")) {
			String[] save = to.split(":", 3);
			int p = save.length > 1 ? number(save[1]) : -1;
			if (p < 0 || p >= pages(player).size()) {
				main(player, null);
				return;
			}
			String was = Settings.GSON.toJson(settingsOf(player));
			if (mayChange(player)) {
				String problem = save(player, p, data);
				if (problem != null) {
					tab(player, p, problem);
					return;
				}
			}
			to = save.length > 2 ? save[2] : "tab:" + p;
			// Only say so when something really changed.
			if (to.equals("tab:" + p) && mayChange(player) && !was.equals(Settings.GSON.toJson(settingsOf(player)))) message = "Saved";
			parts = to.split(":", -1);
		}
		switch (parts[0]) {
			case "close" -> close(player);
			case "preview" -> open(player, true);
			case "back" -> open(player, false);
			case "replay" -> {
				if (game.mayControl(player)) game.replays.open(player, null);
				else main(player, null);
			}
			case "me" -> me(player, parts);
			case "powers" -> {
				if (game.mayControl(player)) game.ownerMenus.list(player, null);
				else main(player, null);
			}
			case "start" -> askToStart(player);
			case "night" -> {
				if (parts.length < 2 || !mayStart(player)) {
					if (mayStart(player)) night(player);
					else main(player, "You can change the settings, but not start games.");
				} else {
					close(player);
					askForNight(player, parts[1]);
				}
			}
			case "control" -> {
				// Ending a fight halfway can't be taken back, so that one asks once more, like the panel does.
				if (parts.length == 2 && parts[1].equals("stop") && mayStop(player) && game.phase() == Phase.FIGHT) {
					show(player, "Matchpoint: End this round?", List.of(text("The fight stops right away, without a winner. Reset puts everything back after.", ChatFormatting.WHITE)), List.of(),
						List.of(action(Component.literal("Yes, end it").withStyle(ChatFormatting.RED), null, BUTTON, "control:surestop")), action("Back", null, "main"));
					return;
				}
				if (parts.length == 2 && parts[1].equals("surestop") && mayStop(player)) game.control(player, "stop");
				if (parts.length == 2 && mayStop(player) && Set.of("stop", "skip", "more", "pause", "reset").contains(parts[1])) game.control(player, parts[1]);
				if (parts.length == 2 && Set.of("more", "pause").contains(parts[1])) main(player, null);
				else close(player);
			}
			case "resettab", "sureresettab" -> {
				int p = parts.length > 1 ? number(parts[1]) : -1;
				if (!mayChange(player) || p < 0 || p >= pages(player).size()) main(player, null);
				else if (parts[0].equals("sureresettab")) {
					resetTab(player, p);
					tab(player, p, "Everything on this page is back to how it starts");
				} else {
					show(player, "Matchpoint: Reset this page?", List.of(text("Every setting on the " + pages(player).get(p).title() + " page goes back to how it starts.", ChatFormatting.WHITE)), List.of(),
						List.of(action(Component.literal("Yes, reset it").withStyle(ChatFormatting.RED), null, BUTTON, "sureresettab:" + p)), action("Back", null, "tab:" + p));
				}
			}
			case "tab", "help", "twists", "settwists", "pick", "choose" -> {
				int p = parts.length > 1 ? number(parts[1]) : -1;
				if (!mayChange(player)) main(player, "You can start games, but not change the settings.");
				else if (p < 0 || p >= pages(player).size()) main(player, null);
				else tabClick(player, p, parts, data, message);
			}
			default -> main(player, message);
		}
	}

	private void tabClick(ServerPlayer player, int p, String[] parts, CompoundTag data, String message) {
		switch (parts[0]) {
			case "help" -> help(player, p);
			case "twists" -> twists(player, p);
			case "settwists" -> {
				Settings before = settingsOf(player);
				Settings after = before.copy();
				// New ones last, so they win from an opposite that was on already.
				for (Twist twist : Twist.values()) if (after.twists.contains(twist) && !data.getBooleanOr("twist_" + twist.name(), true)) after.twists.remove(twist);
				for (Twist twist : Twist.values()) if (!after.twists.contains(twist) && data.getBooleanOr("twist_" + twist.name(), false)) Twist.toggle(after.twists, twist);
				String how = parts.length > 2 ? parts[2] : "";
				if (how.equals("none")) after.twists.clear();
				if (how.equals("random")) randomTwists(after);
				changed(player, before, after);
				Twist.Group next = how.equals("none") || how.equals("random") ? Twist.Group.MOVING : parts.length > 3 ? groupNamed(parts[3]) : null;
				if (next != null) twists(player, p, next);
				else tab(player, p, null);
			}
			case "pick" -> {
				Settings settings = settingsOf(player);
				if (parts.length > 2 && find(player, p, parts[2], settings) instanceof Options.Choice<?> choice) pick(player, p, choice, settings, parts.length > 3 && number(parts[3]) >= 0 && number(parts[3]) < choice.groups().size() ? choice.groups().get(number(parts[3])) : null);
				else tab(player, p, null);
			}
			case "choose" -> {
				Settings before = settingsOf(player);
				Settings after = before.copy();
				if (parts.length > 3 && find(player, p, parts[2], before) instanceof Options.Choice<?> choice) choose(choice, after, number(parts[3]));
				changed(player, before, after);
				tab(player, p, null);
			}
			default -> tab(player, p, message);
		}
	}

	/** Three that go together. */
	static void randomTwists(Settings settings) {
		settings.twists.clear();
		List<Twist> all = new ArrayList<>(List.of(Twist.values()));
		java.util.Collections.shuffle(all);
		for (Twist twist : all) if (settings.twists.size() < 3 && (twist.opposite() == null || !settings.twists.contains(twist.opposite()))) settings.twists.add(twist);
	}

	static int number(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** Keeps everything filled in on a tab. Returns what's wrong with it, or null. */
	private String save(ServerPlayer player, int p, CompoundTag data) {
		Settings before = settingsOf(player);
		Settings after = before.copy();
		String problem = null;
		for (Section section : pages(player).get(p).sections()) {
			String found = read(player, section, before, after, data);
			if (problem == null) problem = found;
		}
		changed(player, before, after);
		return problem;
	}

	/** Every simple setting on this tab back to how it starts, the same as Reset this tab in the panel. */
	private void resetTab(ServerPlayer player, int p) {
		Settings before = settingsOf(player);
		Settings after = before.copy();
		Settings start = new Settings();
		for (Section section : pages(player).get(p).sections()) {
			for (Option option : section.options()) {
				if (!(option instanceof Options.Toggle || option instanceof Options.Number || option instanceof Options.Choice<?>)) continue;
				try {
					option.write(after, option.read(start));
				} catch (RuntimeException | AssertionError e) {
					Matchpoint.LOGGER.debug("Could not reset {}", option.key, e);
				}
			}
		}
		changed(player, before, after);
	}

	private static <T> void choose(Options.Choice<T> choice, Settings settings, int index) {
		if (index >= 0 && index < choice.values.size()) choice.set(settings, choice.values.get(index));
	}

	/** An option that friends can see on this tab right now. */
	private Option find(ServerPlayer player, int p, String key, Settings settings) {
		return pages(player).get(p).sections().stream().flatMap(s -> options(s, settings).stream()).filter(o -> o.key.equals(key)).findFirst().orElse(null);
	}

	/** Takes over what was filled in. Returns what's wrong with it, or null. */
	private String read(ServerPlayer player, Section section, Settings before, Settings after, CompoundTag data) {
		String problem = null;
		for (Option option : section.shown(before)) {
			String key = option.key;
			switch (option) {
				case Options.Special special -> readSpecial(special.key, before, after, data);
				case Options.Toggle toggle -> data.getBoolean(key).ifPresent(on -> toggle.set(after, on));
				case Options.Number number -> {
					Integer value = numberIn(data, key);
					if (value != null) number.set(after, value);
					else if (data.contains(key)) problem = option.label(before) + " has to be a number";
				}
				case Options.Choice<?> choice -> data.getString(key).ifPresent(index -> choose(choice, after, number(index)));
				case Options.Items items -> {
					String text = data.getStringOr(key, null);
					// Untouched lists keep enchantments and names, which don't fit in the text.
					if (text == null || text.length() > LONGEST_LIST || text.equals(Stacks.text(items.get(before)))) continue;
					List<JsonElement> list = Stacks.parse(text);
					if (list == null) problem = option.label(before) + ": there is an item I don't know. Write it like 2 golden apple, 16 arrow";
					else items.set(after, list);
				}
				default -> {
				}
			}
		}
		return problem;
	}

	private static Integer numberIn(CompoundTag data, String key) {
		if (data.getFloat(key).isPresent()) return Math.round(data.getFloat(key).get());
		try {
			return data.getString(key).isPresent() ? Integer.valueOf(data.getString(key).get().trim()) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Names of inputs can't have dashes. */
	private static String plain(ServerPlayer player) {
		return player.getStringUUID().replace("-", "");
	}

	private void readSpecial(String key, Settings before, Settings after, CompoundTag data) {
		switch (key) {
			case "loadout" -> {
				String loadout = data.getStringOr("loadout", "");
				if (loadoutChoices(after).contains(loadout)) after.loadout = loadout;
			}
			case "access" -> {
				String all = data.getStringOr("access_all", "");
				if (!all.isEmpty()) {
					after.allMayChange = all.contains("c");
					after.allMayStart = all.contains("s");
				}
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
					String id = player.getStringUUID(), choice = data.getStringOr("access_" + plain(player), "");
					if (choice.isEmpty()) continue;
					if (choice.equals("like")) {
						after.mayChange.remove(id);
						after.mayStart.remove(id);
					} else {
						after.mayChange.put(id, choice.contains("c"));
						after.mayStart.put(id, choice.contains("s"));
					}
				}
			}
			case "players" -> {
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
					String id = player.getStringUUID();
					String choice = data.getStringOr("play_" + plain(player), "");
					if (choice.isEmpty()) continue;
					if (choice.equals("watch")) after.spectators.add(id);
					else after.spectators.remove(id);
					if (choice.equals("play")) after.teamPicks.remove(id);
					int team = number(choice);
					if (team >= 0 && team < before.teamCount()) after.teamPicks.put(id, team);
				}
			}
			case "handicaps" -> {
				for (ServerPlayer player : game.server.getPlayerList().getPlayers()) {
					Integer hearts = numberIn(data, "hearts_" + plain(player)), damage = numberIn(data, "damage_" + plain(player));
					if (hearts != null) after.handicaps.put(player.getStringUUID(), hearts);
					if (damage != null) after.damageHandicaps.put(player.getStringUUID(), damage);
				}
			}
			case "items" -> {
				for (int i = 0; i < ItemGroups.ALL.size(); i++) {
					ItemGroups.Group group = ItemGroups.ALL.get(i);
					List<String> ids = ItemGroups.items(group).stream().map(ItemGroups::id).toList();
					Optional<Boolean> marked = data.getBoolean("group_" + i);
					if (marked.isEmpty() || marked.get() == before.items.containsAll(ids)) continue;
					if (marked.get()) after.items.addAll(ids);
					else ItemGroups.unmark(group, after.items);
				}
			}
			default -> {
			}
		}
	}

	static List<String> loadoutChoices(Settings settings) {
		List<String> choices = new ArrayList<>(settings.loadouts.stream().map(l -> l.id).toList());
		if (choices.size() > 1) choices.addAll(List.of(Settings.RANDOM_LOADOUT, Settings.PLAYERS_CHOOSE));
		return choices;
	}

	// Starting

	private void askToStart(ServerPlayer player) {
		askToStart(player, false);
	}

	/** A friend wants a game night. When the owner has to agree first, they get a button for it. */
	void askForNight(ServerPlayer player, String games) {
		String problem = null;
		if (shared == null || !mayStart(player)) problem = "You can't start games here.";
		else if (shared.askFirst && !game.mayControl(player)) {
			ServerPlayer owner = owner();
			if (owner == null) problem = "The owner has to agree first, but they aren't here.";
			else {
				String many = games.matches("[0-9]{1,2}") ? games : "5";
				owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " wants a game night. ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal("[Start " + many + " games]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand("/mp night " + many)))));
				owner.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1);
				player.sendSystemMessage(Component.literal("Asked the owner. It starts when they agree.").withStyle(ChatFormatting.GRAY));
			}
		} else problem = game.startNight(player, games);
		if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
	}

	private void night(ServerPlayer player) {
		List<ActionButton> actions = new ArrayList<>();
		for (int games : new int[] {3, 5, 7, 10}) actions.add(action(games + " games", null, "night:" + games));
		show(player, "Matchpoint: Game Night", List.of(text("Party games in a row. Everyone meets on an island in the sky, runs to the game they want next, and wins stars. At the end, someone gets the crown.", ChatFormatting.WHITE), text("How many games?", ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "main"));
	}

	/** From the panel, a reason goes in chat, so the panel isn't replaced by this menu. */
	private void askToStart(ServerPlayer player, boolean panel) {
		java.util.function.Consumer<String> no = text -> {
			if (panel) player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY));
			else main(player, text);
		};
		if (!mayStart(player)) {
			no.accept("You can change the settings, but not start games.");
			return;
		}
		if (game.replaying()) {
			no.accept("A replay is playing. Games can start once the owner stops it.");
			return;
		}
		if (game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds()) {
			no.accept("There is a game going on already.");
			return;
		}
		ServerPlayer owner = owner();
		Settings settings = settingsOf(player).copy();
		if (shared.askFirst && !game.mayControl(player)) {
			if (owner == null) {
				no.accept("The owner has to agree first, but they aren't here.");
				return;
			}
			close(player);
			player.sendSystemMessage(Component.literal("Asked the owner. The game starts when they agree.").withStyle(ChatFormatting.GRAY));
			if (requests.put(player.getUUID(), settings) != null) return;
			owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " wants to start: ").withStyle(ChatFormatting.AQUA).append(Component.literal(settings.summary() + " ").withStyle(ChatFormatting.GRAY))
				.append(button("[Start]", "allow:" + player.getStringUUID(), "Start this game now")).append(" ").append(button("[No]", "deny:" + player.getStringUUID(), "Don't start it")));
			owner.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1);
			return;
		}
		close(player);
		start(player, settings);
	}

	private void start(ServerPlayer player, Settings settings) {
		ServerPlayer owner = owner();
		game.start(owner == null ? player : owner, settings, player);
		// Only once it really began.
		if (game.phase().running() || game.phase() == Phase.RESTORING) game.broadcast(Component.literal(player.getPlainTextName() + " started a game").withStyle(ChatFormatting.AQUA));
	}

	private void answer(ServerPlayer owner, String id, boolean yes) {
		ServerPlayer player = game.server.getPlayerList().getPlayers().stream().filter(p -> p.getStringUUID().equals(id)).findFirst().orElse(null);
		Settings settings = player == null ? null : requests.remove(player.getUUID());
		if (settings == null) {
			owner.sendSystemMessage(Component.literal("That request is gone.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (!yes) {
			player.sendSystemMessage(Component.literal("The owner said no to starting a game.").withStyle(ChatFormatting.GRAY));
			return;
		}
		requests.clear();
		if (game.phase().running() || game.phase() == Phase.RESTORING) owner.sendSystemMessage(Component.literal("There is a game going on already.").withStyle(ChatFormatting.GRAY));
		else start(player, settings);
	}

	// Drawing

	private static CompoundTag to(String to) {
		CompoundTag tag = new CompoundTag();
		tag.putString("to", to);
		return tag;
	}

	/** Something to click in chat. */
	private static MutableComponent button(String text, String to, String help) {
		return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.GREEN).withUnderlined(true)
			.withClickEvent(new ClickEvent.Custom(CLICK, Optional.of(to(to)))).withHoverEvent(new HoverEvent.ShowText(Component.literal(help))));
	}

	static ActionButton action(Component text, String help, int width, String to) {
		return new ActionButton(new CommonButtonData(text, Optional.ofNullable(help).filter(h -> !h.isEmpty()).map(Component::literal), width), Optional.of(new CustomAll(CLICK, Optional.of(to(to)))));
	}

	static ActionButton action(String text, String help, String to) {
		return action(Component.literal(text), help, BUTTON, to);
	}

	static DialogBody text(String text, ChatFormatting color) {
		return new PlainMessage(Component.literal(text).withStyle(color), WIDTH);
	}

	private static void show(ServerPlayer player, String title, List<DialogBody> body, List<Input> inputs, List<ActionButton> actions, ActionButton exit) {
		show(player, title, body, inputs, actions, exit, false);
	}

	/** Without pausing, the game goes on behind it, as a replay has to. */
	static void show(ServerPlayer player, String title, List<DialogBody> body, List<Input> inputs, List<ActionButton> actions, ActionButton exit, boolean pause) {
		show(player, title, body, inputs, actions, exit, pause, COLUMNS);
	}

	static void show(ServerPlayer player, String title, List<DialogBody> body, List<Input> inputs, List<ActionButton> actions, ActionButton exit, boolean pause, int columns) {
		Component name = Component.literal(title);
		// The page stays up after a click until the next one replaces it, or the server closes it. Waiting for an
		// answer instead left people on a "waiting for the server" screen for seconds after Close.
		CommonDialogData common = new CommonDialogData(name, Optional.empty(), true, pause, DialogAction.NONE, body, inputs);
		Dialog dialog = new MultiActionDialog(common, actions, Optional.ofNullable(exit), columns);
		if (player.containerMenu instanceof Chest) player.closeContainer();
		player.openDialog(Holder.direct(dialog));
	}

	private static final String YOU_HELP = "Just for you: how to play, your sounds, getting ready, watching someone, your records.";

	/** What /mp go starts with: the settings the menu shows, or the last game's. */
	Settings startSettings() {
		return shared != null ? shared.copy() : game.settings.copy();
	}

	/** The goal to explain: the one being played, or the one this player would start. */
	Settings.Goal goalFor(ServerPlayer player) {
		return shared == null || !mayOpen(player) ? game.settings.goal : settingsOf(player).goal;
	}

	/**
	 * Everything that's only about this player, on one page: how to play, sounds, getting ready, watching, a
	 * rematch, records. The same for the owner, friends with the mod and friends without it.
	 */
	void me(ServerPlayer player, String[] parts) {
		String message = null;
		String what = parts.length > 1 ? parts[1] : "";
		Contestant c = game.contestants.get(player.getUUID());
		switch (what) {
			case "quiet" -> game.toggleQuiet(player);
			case "ready" -> message = game.markReady(player);
			case "again" -> message = game.rematch(player);
			case "next", "free", "best", "auto" -> {
				message = what.equals("next") ? game.watchNext(player) : what.equals("best") ? game.watchBest(player) : what.equals("auto") ? game.watchAuto(player) : game.watchFree(player);
				if (message == null) {
					close(player);
					return;
				}
			}
			case "join" -> message = game.askToJoin(player);
			case "vote" -> message = parts.length > 2 && number(parts[2]) >= 0 ? game.vote(player, number(parts[2]) + 1) : null;
			case "loadout" -> message = parts.length > 2 && number(parts[2]) >= 0 ? game.chooseLoadout(player, number(parts[2]) + 1) : null;
			case "bet" -> message = parts.length > 2 ? game.bet(player, parts[2]) : null;
			case "teamchat" -> game.toggleTeamChat(player);
			case "team" -> message = game.nextWish(player);
			case "sitout" -> game.toggleSitOut(player);
			case "sameitems" -> message = game.sameItems(player) == null ? "Your items from last round are back" : "You can do this while gathering items";
			case "here" -> message = game.shareSpot(player) == null ? "Your team can see where you are" : "You can share where you are once you're on a team";
			case "gg" -> message = game.sayGg(player) == null ? "You said gg" : "You already said gg this round";
			case "stats", "top" -> {
				close(player);
				game.openStats(player, what.equals("top") ? "" : player.getStringUUID(), what.equals("top") ? "" : "you");
				return;
			}
			case "records", "commands", "round", "who", "twists", "how" -> {
				switch (what) {
					case "records" -> game.tellRecords(player);
					case "round" -> game.tellRound(player);
					case "who" -> game.tellWho(player);
					case "twists" -> game.tellTwists(player);
					case "how" -> game.tellHow(player);
					default -> game.help(player);
				}
				close(player);
				return;
			}
			case "pref" -> {
				if (parts.length > 2) game.prefs.click(player, parts[2]);
				mySettings(player);
				return;
			}
			case "prefs" -> {
				mySettings(player);
				return;
			}
			case "info" -> {
				info(player);
				return;
			}
			default -> {
			}
		}
		if (message == null && what.equals("quiet")) message = Game.QUIET.contains(player.getUUID()) ? "Sounds are off for you" : "Sounds are on";
		if (message == null && what.equals("ready") && c != null) {
			boolean set = game.isBetweenRounds() ? game.readyForNext(c.id) : c.ready;
			message = set ? "You're ready" : "You're not ready any more";
		}
		if (message == null && what.equals("again")) message = "You asked to play again";
		List<DialogBody> body = new ArrayList<>();
		if (message != null) body.add(text(message, ChatFormatting.GREEN));
		Settings.Goal goal = game.phase().running() ? game.settings.goal : goalFor(player);
		body.add(text(goal == Settings.Goal.RANDOM ? "Surprise me: a different goal every round. Everyone hears how it works when it starts." : goal.label + ": " + goal.help, ChatFormatting.WHITE));
		if (game.phase().running()) body.add(text("This round: " + game.settings.summary(), ChatFormatting.GRAY));
		String live = game.liveLine();
		if (!live.isEmpty()) body.add(text(live, ChatFormatting.GRAY));
		if (game.phase() == Phase.FIGHT && c != null) body.add(text("You: " + game.standing(c), ChatFormatting.AQUA));
		else {
			// Outside a fight, how they've done so far.
			Stats.Line line = game.stats.of(player.getStringUUID());
			if (line != null && line.rounds > 0) body.add(text("Level " + line.level() + " " + line.title() + ": " + line.wins + (line.wins == 1 ? " win" : " wins") + " in " + line.rounds + (line.rounds == 1 ? " round" : " rounds") + ", " + line.kills + (line.kills == 1 ? " kill" : " kills"), ChatFormatting.GRAY));
		}
		List<ActionButton> actions = new ArrayList<>();
		if (game.isBetweenRounds() && c != null) actions.add(action(Component.literal(game.readyForNext(c.id) ? "Not ready yet" : "Ready for the next round").withStyle(ChatFormatting.GREEN), "Once everyone is, the next round starts right away.", BUTTON, "me:ready"));
		if (game.phase() == Phase.GATHER && c != null) actions.add(action(Component.literal(c.ready ? "Not ready" : "I'm ready").withStyle(c.ready ? ChatFormatting.YELLOW : ChatFormatting.GREEN), "The fight starts early once everyone is ready.", BUTTON, "me:ready"));
		if (c != null && game.canTakeSame(c.id)) actions.add(action("Same items as last round", "Puts back what you took into the last fight. Anything banned now stays out.", "me:sameitems"));
		if (game.phase() == Phase.FIGHT && c != null && c.team >= 0 && c.lives > 0 && !player.isSpectator()) actions.add(action("Show my team where I am", "Your team gets your position in chat, and how far that is from each of them. /here does it too.", "me:here"));
		if (game.phase().running() && c != null && c.team >= 0 && !game.settings.teamChatDefault) {
			boolean on = game.teamChatFor(c.id);
			actions.add(action(Component.literal("Chat to: ").append(Component.literal(on ? "My team" : "Everyone").withStyle(on ? ChatFormatting.AQUA : ChatFormatting.WHITE)), "Where what you type in chat goes. /t does the same.", BUTTON, "me:teamchat"));
		}
		if (game.canWish()) {
			int wish = game.teamWish(player.getUUID());
			actions.add(action(Component.literal("Team: ").append(Component.literal(wish < 0 ? "Any" : Game.TEAM_NAMES.get(wish)).withStyle(wish < 0 ? ChatFormatting.WHITE : Game.TEAM_CHAT.get(wish))), "The team you'd like to be on. Teams stay the same size, so first come, first served.", BUTTON, "me:team"));
		}
		// The choices that are otherwise only clicks in chat.
		List<ArenaMap> ballot = game.ballot();
		if (c != null) for (int i = 0; i < ballot.size(); i++) {
			boolean mine = ballot.get(i) == game.votedFor(c.id);
			actions.add(action(Component.literal((mine ? "\u2714 " : "Vote: ") + ballot.get(i).label).withStyle(mine ? ChatFormatting.GREEN : ChatFormatting.WHITE), "Vote for this map. " + ballot.get(i).description, BUTTON, "me:vote:" + i));
		}
		if (c != null && game.phase() == Phase.GATHER && game.settings.gatherMode == Settings.GatherMode.LOADOUT) {
			for (int i = 0; i < game.settings.loadouts.size(); i++) {
				Loadout l = game.settings.loadouts.get(i);
				boolean mine = l.id.equals(c.loadout);
				actions.add(action(Component.literal((mine ? "\u2714 " : "") + l.name).withStyle(mine ? ChatFormatting.GREEN : ChatFormatting.WHITE), "Play with this loadout:\n" + game.loadoutContents(l), BUTTON, "me:loadout:" + i));
			}
		}
		if (game.takingBets()) {
			UUID on = game.betOf(player.getUUID());
			for (Contestant o : game.contestants.values()) actions.add(action(Component.literal((o.id.equals(on) ? "\u2714 Bet: " : "Bet: ") + o.name).withStyle(o.id.equals(on) ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY), "Guess who wins.", BUTTON, "me:bet:" + o.name));
		}
		if (game.canPutIn(player) && !game.settings.spectators.contains(player.getStringUUID())) actions.add(action(Component.literal("Ask to join").withStyle(ChatFormatting.GREEN), "Asks the owner to let you play in this round. /mp join does it too.", BUTTON, "me:join"));
		if (player.isSpectator() && game.phase() == Phase.FIGHT) {
			actions.add(action("Watch the next one", "See through the eyes of the next player who's still in.", "me:next"));
			actions.add(action("Watch the leader", "See through the eyes of whoever has the most kills. /watch best does it too.", "me:best"));
			actions.add(action("Watch the action", "Always wherever the most is going on, by itself. /watch auto does it too.", "me:auto"));
			actions.add(action("Fly free", "Stop watching someone and fly around on your own.", "me:free"));
		}
		if (game.phase() == Phase.ENDED && game.settings.rematch) actions.add(action(Component.literal("Play again").withStyle(ChatFormatting.GREEN), "It starts once everyone wants it.", BUTTON, "me:again"));
		if (game.isBetweenRounds() || game.phase() == Phase.IDLE && game.playedOnce()) actions.add(action("Say gg", "Tells everyone: good game. Once a round.", "me:gg"));
		if (!game.settings.spectators.contains(player.getStringUUID())) {
			boolean out = game.sitsOut(player.getUUID());
			actions.add(action(Component.literal(out ? "Play in the next game" : "Sit out the next games").withStyle(out ? ChatFormatting.GREEN : ChatFormatting.WHITE), out ? "You're watching for now. Click to play again." : "Watch instead of playing, until you click again. /mp sitout does it too.", BUTTON, "me:sitout"));
		}
		actions.add(action(Component.literal("My stats...").withStyle(ChatFormatting.GOLD), "Your level, badges and everything you ever did, and the leaderboards. /mp stats does it too.", BUTTON, "me:stats"));
		actions.add(action(Component.literal("Look something up...").withStyle(ChatFormatting.AQUA), "This round, who's here, the twists, records and every command.", BUTTON, "me:info"));
		actions.add(action(Component.literal("My settings...").withStyle(ChatFormatting.AQUA), "Sounds, hints and your own kill effect. Only for you.", BUTTON, "me:prefs"));
		boolean menu = shared != null && mayOpen(player);
		show(player, "Matchpoint: You", body, List.of(), actions, action(menu ? "Back" : "Close", null, menu ? "main" : "close"));
	}

	/** Everything there is to know, in chat, so it stays there to read. */
	private void info(ServerPlayer player) {
		List<ActionButton> actions = new ArrayList<>();
		if (game.phase().running()) actions.add(action("This round so far", "Everyone's kills, damage and lives.", "me:round"));
		else if (game.phase() == Phase.ENDED || game.isBetweenRounds()) actions.add(action("The last round", "Everyone's kills, assists, deaths and damage.", "me:round"));
		actions.add(action("How to play", "How this goal works.", "me:how"));
		if (game.phase().running() && !game.twistsThisRound().isEmpty()) actions.add(action("This round's twists", game.twistsThisRound(), "me:twists"));
		actions.add(action("Who's here", "Everyone here and how they're doing.", "me:who"));
		actions.add(action("Records", "The best in this world, and where you stand.", "me:records"));
		actions.add(action("Commands", "Everything you can type.", "me:commands"));
		show(player, "Matchpoint: Look something up", List.of(text("The answer comes in chat, so you can keep it on screen.", ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "me"));
	}

	/** What everyone can set just for themselves, with or without the mod. */
	private void mySettings(ServerPlayer player) {
		List<ActionButton> actions = new ArrayList<>();
		for (Prefs.Pref pref : Prefs.Pref.values()) {
			String now = game.prefs.shown(player.getUUID(), pref);
			boolean off = now.equals("Off");
			actions.add(action(Component.literal(pref.label + ": ").append(Component.literal(now).withStyle(off ? ChatFormatting.GRAY : ChatFormatting.GREEN)), pref.help, WIDE_BUTTON, "me:pref:" + pref.name()));
		}
		show(player, "Matchpoint: My settings", List.of(text("Only for you, in this world. Click one to change it.", ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "me"), false, 1);
	}

	/** What the bottom of the owner's panel says: the game going on, or what's chosen. */
	private void status(ServerPlayer player, Settings settings, List<DialogBody> body, String message) {
		if (message != null) body.add(text(message, message.equals("Saved") ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING;
		long playing = game.server.getPlayerList().getPlayers().stream().filter(p -> !settings.spectators.contains(p.getStringUUID())).count();
		String live = game.liveLine();
		body.add(text(game.replaying() ? "A replay is playing. Games can start once the owner stops it." : game.isBetweenRounds() ? live.isEmpty() ? "The next round starts in a moment." : live : busy ? (game.isPaused() ? "Paused" : game.phase().label) + (live.isEmpty() || game.isPaused() ? "" : "  -  " + live) : playing + (playing == 1 ? " player" : " players") + "  -  " + settings.summary(), ChatFormatting.WHITE));
		if (mayChange(player) && !game.mayControl(player)) body.add(text(hasOwn(player) ? "These settings are your own." : "Everyone shares these settings.", ChatFormatting.GRAY));
		if (previewing.contains(player.getUUID())) body.add(text("This is what friends see. Your own powers aren't in it.", ChatFormatting.GRAY));
	}

	/** The same buttons as at the bottom of the owner's panel. */
	private void controls(ServerPlayer player, String save, List<ActionButton> actions) {
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds();
		if (mayStart(player) && !busy && !game.replaying()) actions.add(action(Component.literal(game.phase() == Phase.ENDED ? "Play again" : "Go!").withStyle(ChatFormatting.GREEN), shared.askFirst && !game.mayControl(player) ? "The owner has to agree first." : "Start the game.", BUTTON, save + "start"));
		if (mayStart(player) && !busy && !game.replaying()) actions.add(action(Component.literal("Game Night...").withStyle(ChatFormatting.GOLD), "Party games in a row, with stars and a crown at the end.", BUTTON, save + "night"));
		if (!mayStop(player)) return;
		if (game.phase() == Phase.LOBBY && game.canExtend()) {
			actions.add(action("More time", "30 seconds more to choose the next game.", save + "control:more"));
			actions.add(action("Start now", "Whatever has the most people on it.", save + "control:skip"));
		} else if (game.canExtend()) actions.add(action("+1 minute", "Give everyone more time.", save + "control:more"));
		if (game.phase() == Phase.GATHER) actions.add(action("Fight now", "End gathering early.", save + "control:skip"));
		if (game.phase() == Phase.FIGHT) actions.add(action(game.isPaused() ? "Resume" : "Pause", "Freeze everything while someone takes a break.", save + "control:pause"));
		if (game.phase().running() || game.isBetweenRounds()) actions.add(action("Stop", "End the game without a winner.", save + "control:stop"));
		if (game.canReset()) actions.add(action("Reset", "Puts everything back to how it was before the game.", save + "control:reset"));
	}

	/** The games to pick from. Whatever there is to say goes in chat, where it stays to read. */
	private void main(ServerPlayer player, String message) {
		if (message != null) player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GRAY));
		hub.open(player);
	}

	/** What friends can see of a section. Some things only make sense in the owner's panel. */
	private static List<Option> options(Section section, Settings settings) {
		return section.shown(settings).stream().filter(o -> !(o instanceof Options.Special) || Set.of("loadout", "players", "handicaps", "items", "twists", "access", "powers", "replays", "seeMenu").contains(o.key)).toList();
	}

	private static String contents(Page page, Settings settings) {
		return String.join(", ", page.sections().stream().filter(s -> !options(s, settings).isEmpty()).map(Section::title).toList());
	}

	/**
	 * One tab of the owner's panel, made of the game's own dialog: the tabs, everything on this tab, and the same
	 * buttons as at the bottom of the panel. Plain Minecraft puts a dialog's buttons below what's filled in.
	 */
	private void tab(ServerPlayer player, int p, String message) {
		List<Page> pages = pages(player);
		Page page = pages.get(p);
		Settings settings = settingsOf(player);
		String save = "save:" + p + ":";
		List<DialogBody> body = new ArrayList<>();
		status(player, settings, body, message);
		List<Input> inputs = new ArrayList<>();
		List<ActionButton> extras = new ArrayList<>();
		boolean explained = false;
		for (Section section : page.sections()) {
			for (Option option : options(section, settings)) {
				String label = option.label(settings);
				explained |= option.help() != null || option instanceof Options.Choice<?>;
				switch (option) {
					case Options.Note note -> body.add(text(label, ChatFormatting.GRAY));
					case Options.Special special -> special(special.key, settings, inputs, extras, p);
					case Options.Toggle toggle -> inputs.add(new Input(option.key, new BooleanInput(Component.literal(label), toggle.on(settings), "true", "false")));
					case Options.Number number -> inputs.add(new Input(option.key, number(label, number, number.get(settings), number.stops(settings))));
					case Options.Choice<?> choice -> {
						if (choice.list) extras.add(action(label + ": " + choice.value(settings) + "...", "Choose from a list.", save + "pick:" + p + ":" + option.key));
						else inputs.add(new Input(option.key, choice(label, choice, settings)));
					}
					case Options.Items items -> {
						String text = Stacks.text(items.get(settings));
						inputs.add(new Input(option.key, new TextInput(WIDTH, Component.literal(label + " (such as 2 golden apple, 16 arrow)"), true, text, Math.max(LONGEST_LIST, text.length()), Optional.empty())));
					}
					default -> {
					}
				}
			}
		}
		List<ActionButton> actions = new ArrayList<>();
		for (int i = 0; i < pages.size(); i++) {
			Page other = pages.get(i);
			Component name = Component.literal((i == p ? "\u25B6 " : "") + other.title()).withStyle(i == p ? ChatFormatting.YELLOW : i >= Options.SHARED.size() ? ChatFormatting.GOLD : ChatFormatting.WHITE);
			actions.add(action(name, i == p ? "You're here: " + contents(other, settings) : contents(other, settings), BUTTON, save + "tab:" + i));
		}
		// The owner without the mod gets the panel's Players and Everyone powers here.
		if (previewing.contains(player.getUUID())) actions.add(action(Component.literal("Back to my own").withStyle(ChatFormatting.GOLD), "Your menu again, with the Owner page.", BUTTON, save + "back"));
		if (game.mayControl(player) && !previewing.contains(player.getUUID()) && p < Options.SHARED.size()) actions.add(action(Component.literal("Owner powers...").withStyle(ChatFormatting.GOLD), "Freeze, boost, watch, stop someone from building, change the weather and more.", BUTTON, save + "powers"));
		actions.add(action(Component.literal("All games").withStyle(ChatFormatting.GREEN), "Back to the games to pick from.", BUTTON, save + "main"));
		actions.add(action(Component.literal("You...").withStyle(ChatFormatting.AQUA), YOU_HELP, BUTTON, save + "me"));
		actions.addAll(extras);
		if (explained) actions.add(action("What do these do?", null, save + "help:" + p));
		if (mayChange(player) && !inputs.isEmpty()) actions.add(action("Reset this page", "Puts every setting on this page back to how it starts. Asks first.", save + "resettab:" + p));
		controls(player, save, actions);
		if (!inputs.isEmpty()) actions.add(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), "More settings can appear after this.", BUTTON, save + "tab:" + p));
		body.add(text(page.about(), ChatFormatting.GRAY));
		// The title says which tab this is, like the highlighted tab in the owner's panel.
		show(player, "Matchpoint: " + page.title(), body, inputs, actions, action(inputs.isEmpty() ? "Done" : "Save and close", null, save + "close"));
	}

	private static InputControl number(String label, Options.Number option, int value, List<Integer> stops) {
		int min = stops.getFirst(), max = stops.getLast();
		int now = Math.clamp(value, min, max);
		String unit = option.unit();
		if (max - min > LONGEST_SLIDER) {
			return new TextInput(WIDTH, Component.literal(label + " (" + (unit.isEmpty() ? "" : unit + ", ") + min + " to " + max + ")"), true, "" + now, 6, Optional.empty());
		}
		Component name = Component.literal(label + (unit.isEmpty() ? "" : " (" + unit + ")"));
		return new NumberRangeInput(WIDTH, name, "options.generic_value", new NumberRangeInput.RangeInfo(min, max, Optional.of((float) now), Optional.of(1f)));
	}

	private static <T> InputControl choice(String label, Options.Choice<T> choice, Settings settings) {
		T now = choice.get(settings);
		List<SingleOptionInput.Entry> entries = new ArrayList<>();
		for (int i = 0; i < choice.values.size(); i++) entries.add(new SingleOptionInput.Entry("" + i, Optional.of(Component.literal(choice.name(choice.values.get(i)))), choice.values.get(i).equals(now)));
		return new SingleOptionInput(WIDTH, entries, Component.literal(label), true);
	}

	private static SingleOptionInput.Entry entry(String id, String name, boolean now) {
		return new SingleOptionInput.Entry(id, Optional.of(Component.literal(name)), now);
	}

	private void special(String key, Settings settings, List<Input> inputs, List<ActionButton> actions, int p) {
		List<ServerPlayer> players = game.server.getPlayerList().getPlayers();
		switch (key) {
			case "twists" -> actions.add(action("Choose twists (" + settings.twists.size() + " on)...", String.join(", ", settings.twists.stream().map(t -> t.label).toList()), "save:" + p + ":twists:" + p));
			case "access" -> {
				inputs.add(new Input("access_all", access("Friends can", settings.allMayChange, settings.allMayStart, false, false)));
				for (ServerPlayer player : players) {
					if (game.mayControl(player)) continue;
					String id = player.getStringUUID();
					boolean like = !settings.mayChange.containsKey(id) && !settings.mayStart.containsKey(id);
					inputs.add(new Input("access_" + plain(player), access(player.getPlainTextName(), settings.mayChange.getOrDefault(id, settings.allMayChange), settings.mayStart.getOrDefault(id, settings.allMayStart), true, like)));
				}
			}
			case "powers" -> actions.add(action(Component.literal("Owner powers...").withStyle(ChatFormatting.GOLD), "Everyone here, and what you can do to them, for them and with the world.", BUTTON, "save:" + p + ":powers"));
			case "replays" -> actions.add(action("Replays...", "Watch the last match again, or one you saved.", "save:" + p + ":replay"));
			case "seeMenu" -> actions.add(action("See their menu", "What friends get when they open the menu.", "save:" + p + ":preview"));
			case "loadout" -> {
				List<String> choices = loadoutChoices(settings);
				if (choices.isEmpty()) return;
				inputs.add(new Input("loadout", new SingleOptionInput(WIDTH, choices.stream().map(id -> entry(id, id.equals(Settings.RANDOM_LOADOUT) ? "Surprise" : id.equals(Settings.PLAYERS_CHOOSE) ? "Own choice"
					: settings.loadouts.stream().filter(l -> l.id.equals(id)).findFirst().orElseThrow().name, id.equals(settings.loadout))).toList(), Component.literal("Everyone gets"), true)));
			}
			case "players" -> {
				int teams = settings.teamCount();
				for (ServerPlayer player : players) {
					String id = player.getStringUUID();
					boolean watching = settings.spectators.contains(id);
					int team = watching ? -1 : settings.teamPicks.getOrDefault(id, -1);
					if (team >= teams) team = -1;
					List<SingleOptionInput.Entry> entries = new ArrayList<>();
					entries.add(entry("play", teams > 0 ? "Any team" : "Playing", !watching && team < 0));
					for (int i = 0; i < teams; i++) entries.add(entry("" + i, Game.TEAM_NAMES.get(i), i == team));
					entries.add(entry("watch", "Watching", watching));
					inputs.add(new Input("play_" + plain(player), new SingleOptionInput(WIDTH, entries, Component.literal(player.getPlainTextName()), true)));
				}
			}
			case "handicaps" -> {
				for (ServerPlayer player : players) {
					String id = player.getStringUUID(), name = player.getPlainTextName();
					if (settings.useHandicaps) inputs.add(new Input("hearts_" + plain(player), number(name + " extra hearts", Options.HANDICAP, settings.handicaps.getOrDefault(id, 0), Options.HANDICAP.stops(settings))));
					if (settings.useDamageHandicaps) inputs.add(new Input("damage_" + plain(player), number(name + " extra damage", Options.DAMAGE_HANDICAP, settings.damageHandicaps.getOrDefault(id, 0), Options.DAMAGE_HANDICAP.stops(settings))));
				}
			}
			case "items" -> {
				for (int i = 0; i < ItemGroups.ALL.size(); i++) {
					ItemGroups.Group group = ItemGroups.ALL.get(i);
					boolean marked = settings.items.containsAll(ItemGroups.items(group).stream().map(ItemGroups::id).toList());
					inputs.add(new Input("group_" + i, new BooleanInput(Component.literal(group.name()), marked, "true", "false")));
				}
			}
			default -> {
			}
		}
	}

	/** What someone may do in the menu, as one choice. The letters say which: c for changing, s for starting. */
	private static SingleOptionInput access(String label, boolean change, boolean start, boolean likeAll, boolean like) {
		List<SingleOptionInput.Entry> entries = new ArrayList<>();
		if (likeAll) entries.add(entry("like", "Like everyone", like));
		entries.add(entry("cs", "Start and change", !like && change && start));
		entries.add(entry("s", "Only start", !like && !change && start));
		entries.add(entry("c", "Only change", !like && change && !start));
		entries.add(entry("no", "Nothing", !like && !change && !start));
		return new SingleOptionInput(WIDTH, entries, Component.literal(label), true);
	}

	private void twists(ServerPlayer player, int p) {
		twists(player, p, Twist.Group.MOVING);
	}

	/** One kind of twist at a time. Going to another kind keeps what's ticked here. */
	private void twists(ServerPlayer player, int p, Twist.Group group) {
		Settings settings = settingsOf(player);
		String here = "settwists:" + p + ":" + group.name() + ":";
		List<Input> inputs = new ArrayList<>();
		for (Twist twist : Twist.in(group)) inputs.add(new Input("twist_" + twist.name(), new BooleanInput(Component.literal(twist.label + ": " + twist.description), settings.twists.contains(twist), "true", "false")));
		List<ActionButton> actions = new ArrayList<>();
		for (Twist.Group other : Twist.Group.values()) {
			long on = Twist.in(other).stream().filter(settings.twists::contains).count();
			actions.add(action(Component.literal((other == group ? "\u25B6 " : "") + other.label + (on > 0 ? " (" + on + ")" : "")).withStyle(other == group ? ChatFormatting.YELLOW : on > 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE), String.join(", ", Twist.in(other).stream().map(t -> t.label).toList()), BUTTON, here + other.name()));
		}
		if (!settings.twists.isEmpty()) actions.add(action("All off", "No twists at all.", "settwists:" + p + ":none"));
		actions.add(action(Component.literal("Surprise me").withStyle(ChatFormatting.LIGHT_PURPLE), "Three random ones that go together.", BUTTON, "settwists:" + p + ":random"));
		actions.add(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), "Back to the page, with these on.", BUTTON, here + "done"));
		String on = settings.twists.isEmpty() ? "None on yet. Pick as many as you like." : "On: " + String.join(", ", settings.twists.stream().map(t -> t.label).toList());
		show(player, "Twists: " + group.label, List.of(text(on, settings.twists.isEmpty() ? ChatFormatting.GRAY : ChatFormatting.GREEN)), inputs, actions, action("Back without saving", null, "tab:" + p));
	}

	private static Twist.Group groupNamed(String name) {
		for (Twist.Group group : Twist.Group.values()) if (group.name().equals(name)) return group;
		return null;
	}

	private <T> void pick(ServerPlayer player, int p, Options.Choice<T> choice, Settings settings, String wanted) {
		List<ActionButton> actions = new ArrayList<>();
		// Long lists come with headings: one click shows what's under another one.
		List<String> groups = choice.groups();
		String group = groups.isEmpty() ? null : groups.contains(wanted) ? wanted : choice.group.apply(choice.get(settings));
		for (int i = 0; i < groups.size(); i++) {
			String other = groups.get(i);
			String names = String.join(", ", choice.values.stream().filter(v -> choice.group.apply(v).equals(other)).map(choice::name).toList());
			actions.add(action(Component.literal((other.equals(group) ? "▶ " : "") + other).withStyle(other.equals(group) ? ChatFormatting.YELLOW : ChatFormatting.AQUA), names, BUTTON, "pick:" + p + ":" + choice.key + ":" + i));
		}
		if (groups.size() % 2 == 1) actions.add(action(Component.literal(" "), null, BUTTON, "pick:" + p + ":" + choice.key + ":" + groups.indexOf(group)));
		for (int i = 0; i < choice.values.size(); i++) {
			T value = choice.values.get(i);
			if (group != null && !choice.group.apply(value).equals(group)) continue;
			Component name = Component.literal(choice.name(value)).withStyle(value.equals(choice.get(settings)) ? ChatFormatting.GREEN : ChatFormatting.WHITE);
			actions.add(action(name, choice.about(value), BUTTON, "choose:" + p + ":" + choice.key + ":" + i));
		}
		show(player, choice.label(settings) + (group == null ? "" : ": " + group), List.of(text("Point at one to read about it." + (group == null ? "" : " Now: " + choice.value(settings) + "."), ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "tab:" + p));
	}

	private void help(ServerPlayer player, int p) {
		Settings settings = settingsOf(player);
		List<DialogBody> body = new ArrayList<>();
		for (Section section : pages(player).get(p).sections()) {
			List<Option> shown = options(section, settings).stream().filter(o -> o instanceof Options.Choice<?> || o.help() != null).toList();
			if (shown.isEmpty()) continue;
			body.add(text(section.title(), ChatFormatting.AQUA));
			for (Option option : shown) {
				String help = option instanceof Options.Choice<?> choice ? about(choice, settings) : option.help();
				if (help != null) body.add(new PlainMessage(Component.literal(option.label(settings) + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(help).withStyle(ChatFormatting.GRAY)), WIDTH));
			}
		}
		show(player, "What do these do?", body, List.of(), List.of(action("Back", null, "tab:" + p)), null);
	}

	private static <T> String about(Options.Choice<T> choice, Settings settings) {
		String about = choice.about(choice.get(settings));
		return about == null ? null : choice.value(settings) + ". " + about;
	}
}
