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
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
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
		you = new YouPage(game, this);
		every = new SettingsPage(game, this);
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
		game.recaps.arranged(shared, settings);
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
		player.sendSystemMessage(Component.literal("You can use the Matchpoint menu! ").withStyle(ChatFormatting.AQUA).append(button("[Open it]", "main", "Or type /mp")));
	}

	void forget(ServerPlayer player) {
		previewing.remove(player.getUUID());
		invited.remove(player.getUUID());
		sentPresets.remove(player.getUUID());
		sentMaps.remove(player.getUUID());
		requests.remove(player.getUUID());
		hub.forget(player);
		every.forget(player);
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
		game.recaps.arranged(shared, after);
		shared = after;
		sharedChanged = true;
		if (Settings.OWNER_ONLY.stream().anyMatch(changes::has)) tellFriends();
		changes.entrySet().forEach(e -> pending.add(e.getKey(), e.getValue()));
		ServerPlayer owner = owner();
		if (owner == null) return;
		if (owner != player && news != null) {
			owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " " + news).withStyle(ChatFormatting.GRAY));
		} else if (owner != player) {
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
	final YouPage you;
	final SettingsPage every;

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

	// Loadouts

	static final int MOST_LOADOUTS = 60;

	/** A new one, from what someone wears and carries or made up on the spot. Everyone's panel gets to know it. */
	String addLoadout(ServerPlayer player, String name, boolean surprise) {
		begin(player);
		if (shared == null || !mayChange(player)) return ONLY_START;
		if (shared.loadouts.size() >= MOST_LOADOUTS) return "You have too many loadouts. Delete one first.";
		Loadout made = surprise ? Kits.surprise(player.registryAccess(), game.random()) : new Loadout();
		if (!surprise) {
			List<net.minecraft.world.item.ItemStack> mine = new ArrayList<>();
			for (int i = 0; i < Loadout.SLOTS; i++) mine.add(player.getInventory().getItem(i));
			made.write(mine, player.registryAccess());
			if (made.slots.isEmpty()) return "You aren't carrying anything.";
			made.name = Kits.name(mine);
		}
		if (!name.isBlank()) made.name = name.strip().replaceAll("\\s+", " ");
		if (made.name.length() > 24) made.name = made.name.substring(0, 24).strip();
		String free = made.name;
		for (int i = 2; taken(free); i++) free = made.name + " " + i;
		made.name = free;
		List<Loadout> all = new ArrayList<>(shared.loadouts);
		all.add(made);
		shared.loadouts = all;
		sharedChanged = true;
		// The owner's panel keeps its own list, so it hears about this one.
		List<Loadout> tell = brought == null ? new ArrayList<>() : new ArrayList<>(brought);
		tell.add(made);
		if (syncedBy != null) brought = tell;
		Settings now = settingsOf(player);
		if (all.size() == 1 || now.gatherMode != Settings.GatherMode.LOADOUT) change(player, c -> {
			c.gatherMode = Settings.GatherMode.LOADOUT;
			c.loadout = made.id;
		});
		player.sendSystemMessage(Component.literal("Saved the loadout ").withStyle(ChatFormatting.GREEN).append(Component.literal(made.name).withStyle(ChatFormatting.WHITE)));
		if (owner() != null) game.sendState(owner());
		return null;
	}

	private boolean taken(String name) {
		return shared.loadouts.stream().anyMatch(l -> l.name.equalsIgnoreCase(name));
	}

	/** An owner with the panel has their loadouts on their own computer, and throws them away there. */
	boolean mayThrowLoadouts(ServerPlayer player) {
		return game.mayControl(player) && !net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, Net.StateMessage.TYPE);
	}

	void throwLoadout(ServerPlayer player, String id) {
		if (shared == null || !mayThrowLoadouts(player)) return;
		List<Loadout> all = new ArrayList<>(shared.loadouts);
		if (!all.removeIf(l -> l.id.equals(id))) return;
		shared.loadouts = all;
		sharedChanged = true;
		if (id.equals(settingsOf(player).loadout)) change(player, c -> {
			c.loadout = all.isEmpty() ? "" : all.getFirst().id;
			if (all.isEmpty()) c.gatherMode = Settings.GatherMode.TIMER;
		});
	}

	// Presets

	/** Which version of the list everyone's panel has. */
	private final Map<UUID, Integer> sentPresets = new HashMap<>(), sentMaps = new HashMap<>();
	/** The map whose picture someone's panel asked for. */
	private OwnMaps.Own pictured;
	/** Loadouts that came with a preset, which the owner's panel doesn't have yet. */
	private List<Loadout> brought;
	private String copied;
	private UUID copiedFor;

	void presetState(ServerPlayer player, State state) {
		Presets presets = game.presets;
		if (sentPresets.getOrDefault(player.getUUID(), 0) != presets.version()) {
			sentPresets.put(player.getUUID(), presets.version());
			state.presets = presets.shown(player, game.mayControl(player));
		}
		OwnMaps maps = game.ownMaps;
		if (sentMaps.getOrDefault(player.getUUID(), 0) != maps.version()) {
			sentMaps.put(player.getUUID(), maps.version());
			state.maps = maps.shown(player, game.mayControl(player));
		}
		state.mapGone = game.mayControl(player) ? maps.gone() : "";
		if (pictured != null) {
			state.pictureOf = pictured.name + ":" + pictured.version;
			state.picture = OwnMaps.text(pictured);
			pictured = null;
		}
		state.tour = tourAsked.contains(player.getUUID());
		if (shared == null) return;
		Settings now = settingsOf(player);
		state.presetChanged = presets.changed(now);
		state.presetGone = game.mayControl(player) ? presets.gone() : "";
		if (copied != null && player.getUUID().equals(copiedFor)) {
			state.copied = copied;
			copied = null;
		}
		if (brought != null && player.getUUID().equals(syncedBy)) {
			state.loadouts = Settings.GSON.toJson(brought);
			brought = null;
		}
	}

	private static final String ONLY_START = "You can start games, but not change the settings.";

	/** Goes on with one of the presets. Gives back what went wrong, or null. */
	String usePreset(ServerPlayer player, String id) {
		if (shared == null || !mayChange(player)) return ONLY_START;
		Presets.Preset preset = game.presets.find(id);
		if (preset == null) return "That preset was deleted.";
		Settings before = settingsOf(player), after = Presets.use(preset, before);
		if (!hasOwn(player)) brought = new ArrayList<>(preset.read().loadouts);
		if (brought != null && brought.isEmpty()) brought = null;
		news = "chose the preset " + preset.name;
		changed(player, before, after);
		news = null;
		game.sendState(player);
		return null;
	}

	/** Keeps what someone has now, under a name. */
	Presets.Preset savePreset(ServerPlayer player, String name, String icon) {
		if (shared == null || !mayChange(player)) return null;
		Settings now = settingsOf(player).copy();
		now.loadouts = shared.loadouts;
		return remember(player, game.presets.add(player, name, icon, now));
	}

	/** From here on their settings are that preset. */
	private Presets.Preset remember(ServerPlayer player, Presets.Preset made) {
		if (made == null) return null;
		Settings before = settingsOf(player), after = before.copy();
		after.loadouts = before.loadouts;
		after.preset = made.id;
		news = "saved the preset " + made.name;
		changed(player, before, after);
		news = null;
		return made;
	}

	/** Said to the owner instead of a list of everything that changed. */
	private String news;

	/** Everything the panel and the pages without the mod do with presets. The words come from someone's computer. */
	void onPreset(ServerPlayer player, String data) {
		JsonObject json;
		try {
			json = Settings.GSON.fromJson(data, JsonObject.class);
		} catch (JsonParseException e) {
			return;
		}
		if (json == null) return;
		String problem = preset(player, word(json, "do"), word(json, "id"), word(json, "name"), word(json, "icon"), word(json, "settings"));
		if (problem != null) Mark.tell(player, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
		game.sendState(player);
	}

	private static String word(JsonObject json, String key) {
		JsonElement word = json.get(key);
		return word == null || !word.isJsonPrimitive() ? "" : word.getAsString();
	}

	String preset(ServerPlayer player, String what, String id, String name, String icon, String settings) {
		if (!mayOpen(player)) return "The owner hasn't given you the menu yet.";
		boolean owner = game.mayControl(player);
		if (what.equals("bring")) {
			if (owner) game.presets.bring(settings);
			return null;
		}
		if (!mayChange(player)) return ONLY_START;
		Presets presets = game.presets;
		switch (what) {
			case "save" -> {
				if (savePreset(player, name, icon) == null) return "You have too many presets. Delete one first.";
				return null;
			}
			case "add" -> {
				Settings s = Settings.fromJson(settings);
				Presets.Preset made = presets.add(player, name, icon, s);
				return made == null ? "You have too many presets. Delete one first." : usePreset(player, made.id);
			}
			case "back" -> {
				if (owner) presets.bringBack();
				return null;
			}
			default -> {
			}
		}
		Presets.Preset preset = presets.find(id);
		if (preset == null) return "That preset was deleted.";
		if (what.equals("use")) return usePreset(player, id);
		if (what.equals("text")) {
			copied = preset.settings.toString();
			copiedFor = player.getUUID();
			return null;
		}
		if (!presets.mine(player, preset, owner)) return "Only the owner or whoever made it can change it.";
		switch (what) {
			case "update" -> {
				Settings now = settingsOf(player).copy();
				now.loadouts = shared.loadouts;
				now.preset = preset.id;
				presets.update(preset, now);
				remember(player, preset);
			}
			case "rename" -> presets.rename(preset, name);
			case "icon" -> presets.icon(preset, icon);
			case "first" -> presets.move(preset, -presets.all().size());
			case "earlier" -> presets.move(preset, -1);
			case "later" -> presets.move(preset, 1);
			case "remove" -> presets.remove(preset);
			default -> {
			}
		}
		return null;
	}

	// Maps people build themselves

	/** What a panel does with them. */
	void onMap(ServerPlayer player, String data) {
		JsonObject json;
		try {
			json = Settings.GSON.fromJson(data, JsonObject.class);
		} catch (JsonParseException e) {
			return;
		}
		if (json == null) return;
		String what = word(json, "do"), name = word(json, "name"), to = word(json, "to");
		int size = word(json, "size").matches("[0-9]{1,3}") ? Integer.parseInt(word(json, "size")) : OwnMaps.USUAL;
		// Anyone who sees a vote sees the pictures in it.
		if (what.equals("picture")) {
			pictured = game.ownMaps.find(name);
			if (pictured != null) game.sendState(player);
			pictured = null;
			return;
		}
		String problem = map(player, what, name, to, size);
		if (problem != null) Mark.tell(player, Component.literal(problem).withStyle(ChatFormatting.YELLOW));
		if (!what.equals("edge")) game.sendState(player);
	}

	/** Does something with one of them. Gives back what went wrong, or null. */
	String map(ServerPlayer player, String what, String name, String to, int size) {
		if (shared == null || !mayOpen(player)) return "The owner hasn't given you the menu yet.";
		if (!mayChange(player)) return ONLY_START;
		OwnMaps maps = game.ownMaps;
		boolean owner = game.mayControl(player);
		switch (what) {
			case "edge" -> {
				maps.edge(player, size);
				return null;
			}
			case "save" -> {
				if (game.phase().running() || game.journal().isActive()) return "There's a game on. Save your map after it.";
				String called = OwnMaps.clean(name).isEmpty() ? maps.suggest() : OwnMaps.clean(name), problem = maps.save(player, size, called);
				if (problem != null) return problem;
				change(player, s -> use(s, maps.find(called)));
				Mark.tell(player, Component.literal("Saved " + called + ". ").withStyle(ChatFormatting.GREEN).append(mayStart(player) ? owner ? run("[Play on it]", "/mp go") : button("[Play on it]", "start", null) : Component.empty()));
				return null;
			}
			case "back" -> {
				if (owner) maps.bringBack();
				return null;
			}
			case "marks" -> {
				if (!player.isCreative()) return "Go into creative mode first.";
				BedOwn.marks().forEach(item -> Game.hand(player, item));
				return null;
			}
			default -> {
			}
		}
		OwnMaps.Own map = maps.find(name);
		if (map == null) return "That map was deleted.";
		if (what.equals("use")) {
			change(player, s -> use(s, map));
			return null;
		}
		if (!owner && !map.by.equals(player.getUUID())) return "Only the owner or whoever built it can change it.";
		boolean chosen = settingsOf(player).ownMap.equals(map.name), beds = settingsOf(player).bedMap.equals(map.name);
		if (what.equals("rename")) {
			String problem = maps.rename(map, to);
			if (problem != null) return problem;
			if (chosen) change(player, s -> s.place(Place.of(map)));
			if (beds) change(player, s -> s.bedMap = map.name);
		} else if (what.equals("delete")) {
			maps.delete(map);
			if (chosen) change(player, s -> s.place(Place.of(ArenaMap.RANDOM)));
			if (beds) change(player, s -> s.bedTheme = BedPlan.Theme.RANDOM);
		}
		return null;
	}

	/** Bed Wars has a map of its own, as long as there are beds on it. */
	private static void use(Settings s, OwnMaps.Own map) {
		if (s.goal == Settings.Goal.BEDWARS && BedOwn.beds(map) > 1) {
			s.bedTheme = BedPlan.Theme.OWN;
			s.bedMap = map.name;
		} else s.place(Place.of(map));
	}

	/** Without the mod: what a new map is called and how big it is. */
	void newMap(ServerPlayer player, int size) {
		show(player, "Save a new map", List.of(text("Stand in the middle of what you built.", ChatFormatting.WHITE)),
			List.of(new Input("name", new TextInput(WIDTH, Component.literal("Name"), true, game.ownMaps.suggest(), OwnMaps.LONGEST_NAME, Optional.empty())),
				new Input("size", new NumberRangeInput(WIDTH, Component.literal("Blocks to each side"), "options.generic_value", new NumberRangeInput.RangeInfo(OwnMaps.SMALLEST, OwnMaps.LARGEST, Optional.of((float) size), Optional.of(1f))))),
			List.of(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), null, BUTTON, "map:save"), action(Component.literal("Show the edge"), null, BUTTON, "map:edge")), action("Back", null, "main"));
	}

	void renameMap(ServerPlayer player, String name) {
		show(player, "Rename " + name, List.of(), List.of(new Input("name", new TextInput(WIDTH, Component.literal("Name"), true, name, OwnMaps.LONGEST_NAME, Optional.empty()))),
			List.of(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), null, BUTTON, "map:rename:" + name)), action("Back", null, "main"));
	}

	/** For /mp map. */
	String mapCommand(ServerPlayer player, String text) {
		begin(player);
		if (shared == null || !mayChange(player)) return ONLY_START;
		if (text.isBlank()) {
			newMap(player, OwnMaps.USUAL);
			return null;
		}
		OwnMaps.Own map = game.ownMaps.named(text);
		ArenaMap built = java.util.Arrays.stream(ArenaMap.choices()).filter(m -> m.label.toLowerCase(java.util.Locale.ROOT).startsWith(text.strip().toLowerCase(java.util.Locale.ROOT))).findFirst().orElse(null);
		if (map == null && built == null) return "There's no map called " + text + ".";
		Place place = map != null ? Place.of(map) : Place.of(built);
		change(player, s -> s.place(place));
		player.sendSystemMessage(Component.literal(place.label() + " it is. ").withStyle(ChatFormatting.GREEN).append(mayStart(player) ? game.mayControl(player) ? run("[Go!]", "/mp go") : button("[Go!]", "start", null) : Component.empty()));
		return null;
	}

	/** For /mp mode. */
	String pickMode(ServerPlayer player, String name) {
		if (shared == null || !mayChange(player)) return ONLY_START;
		String wanted = name.strip().toLowerCase(java.util.Locale.ROOT);
		Mode mode = Mode.ALL.stream().filter(m -> m.label().toLowerCase(java.util.Locale.ROOT).equals(wanted)).findFirst().orElse(null);
		if (mode == null) mode = Mode.ALL.stream().filter(m -> m.label().toLowerCase(java.util.Locale.ROOT).startsWith(wanted)).findFirst().orElse(null);
		if (mode == null) return "There's no game called " + name + ". You can pick from: " + String.join(", ", Mode.ALL.stream().map(Mode::label).toList()) + ".";
		replace(player, Mode.pick(settingsOf(player), mode.goal()));
		player.sendSystemMessage(Component.literal(mode.label() + " it is. ").withStyle(ChatFormatting.GREEN).append(mayStart(player) ? game.mayControl(player) ? run("[Go!]", "/mp go") : button("[Go!]", "start", null) : Component.empty()));
		return null;
	}

	/** For /mp bots: how many, how good, or both. */
	String botsCommand(ServerPlayer player, String text) {
		if (shared == null || !mayChange(player)) return ONLY_START;
		Settings now = settingsOf(player);
		int count = text.isBlank() ? now.bots > 0 ? 0 : 5 : now.bots;
		Settings.BotSkill skill = now.botSkill;
		for (String word : text.strip().toLowerCase(java.util.Locale.ROOT).split("\\s+")) {
			if (word.isEmpty()) continue;
			if (word.matches("[0-9]{1,3}")) count = Math.min(Bots.MOST, Integer.parseInt(word));
			else if (word.equals("off") || word.equals("none")) count = 0;
			else {
				skill = java.util.Arrays.stream(Settings.BotSkill.values()).filter(s -> s.name().toLowerCase(java.util.Locale.ROOT).startsWith(word)).findFirst().orElse(null);
				if (skill == null) return "Type a number and easy, normal, hard, insane or mixed. Like /mp bots 5 hard.";
				if (count == 0) count = 5;
			}
		}
		int many = count;
		Settings.BotSkill good = skill;
		change(player, s -> {
			s.bots = many;
			s.botSkill = good;
		});
		player.sendSystemMessage(Component.literal(many == 0 ? "No bots in the next game." : many + (many == 1 ? " bot" : " bots") + " in the next game, " + (good == Settings.BotSkill.MIXED ? "some better than others" : "on " + good.label.toLowerCase(java.util.Locale.ROOT)) + ". ").withStyle(ChatFormatting.GREEN)
			.append(many > 0 && mayStart(player) && !game.phase().running() ? game.mayControl(player) ? run("[Go!]", "/mp go") : button("[Go!]", "start", null) : Component.empty()));
		return null;
	}

	private static Component run(String label, String command) {
		return Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand(command)));
	}

	/** For /mp preset. */
	String presetCommand(ServerPlayer player, String name) {
		if (shared == null || !mayOpen(player)) return "The owner hasn't given you the menu yet.";
		List<Presets.Preset> all = game.presets.all();
		if (all.isEmpty()) return "No presets yet. Set up a game in the menu and save it there.";
		if (name.isBlank()) {
			player.sendSystemMessage(Component.literal(all.size() == 1 ? "One preset" : all.size() + " presets").withStyle(ChatFormatting.AQUA));
			for (Presets.Preset p : all) player.sendSystemMessage(Component.literal(p.name).withStyle(p.id.equals(settingsOf(player).preset) ? ChatFormatting.GREEN : ChatFormatting.WHITE).append(Component.literal("  " + p.look().summary()).withStyle(ChatFormatting.DARK_GRAY)).append("  ")
				.append(run("[Use]", "/mp preset " + p.name)).append(game.mayControl(player) ? Component.literal(" ").append(run("[Play]", "/mp go " + p.name)) : Component.empty()));
			return null;
		}
		Presets.Preset preset = game.presets.named(name);
		if (preset == null) return "There's no preset called " + name + ".";
		String problem = usePreset(player, preset.id);
		if (problem != null) return problem;
		player.sendSystemMessage(Component.literal(preset.name + " is ready. ").withStyle(ChatFormatting.GREEN).append(game.mayControl(player) ? run("[Go!]", "/mp go") : Component.empty()));
		return null;
	}

	/** For /mp savepreset. */
	String saveCommand(ServerPlayer player, String name) {
		Presets.Preset made = savePreset(player, name, "");
		if (made == null) return shared == null || !mayChange(player) ? ONLY_START : "You have too many presets. Delete one first.";
		player.sendSystemMessage(Component.literal("Saved as " + made.name + ". ").withStyle(ChatFormatting.GREEN).append(Component.literal("/mp preset " + made.name + " loads it.").withStyle(ChatFormatting.GRAY)));
		game.sendState(player);
		return null;
	}

	/** Everyone votes on what to play next. */
	void startPoll(ServerPlayer player) {
		String problem = game.poll.start(player);
		if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
	}

	/** Shows someone around again: in their panel when they have one, otherwise here. */
	void tour(ServerPlayer player) {
		boolean panel = net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, Net.StateMessage.TYPE) && mayChange(player) && mayStart(player);
		if (!panel) {
			game.tours.again(player);
			return;
		}
		tourAsked.add(player.getUUID());
		game.sendState(player);
		tourAsked.remove(player.getUUID());
	}

	private final Set<UUID> tourAsked = new HashSet<>();

	/** Without the mod: a small page to type a name on. */
	void namePreset(ServerPlayer player, Presets.Preset preset) {
		String now = preset != null ? preset.name : game.presets.suggest(settingsOf(player));
		show(player, preset == null ? "Save as a preset" : "A new name for " + preset.name, List.of(text(preset == null ? "Saves all your settings, so you can load them with one click. What's it called?" : "What's the new name?", ChatFormatting.WHITE)),
			List.of(new Input("name", new TextInput(WIDTH, Component.literal("Name"), true, now, Presets.LONGEST_NAME, Optional.empty()))),
			List.of(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), null, BUTTON, "preset:" + (preset == null ? "save" : "rename:" + preset.id))), action("Back", null, "main"));
	}

	/** Asks for the word to look for. */
	void askFind(ServerPlayer player) {
		show(player, "Find anything", List.of(text("Search for a map, game, twist or setting.", ChatFormatting.GRAY)),
			List.of(new Input("word", new TextInput(WIDTH, Component.literal("Search for"), true, "", 40, Optional.empty()))),
			List.of(action(Component.literal("Find").withStyle(ChatFormatting.GREEN), null, BUTTON, "find")), action("Back", null, "main"));
	}

	/** For /mp find: everything that has to do with a word. */
	String find(ServerPlayer player, String words) {
		begin(player);
		if (shared == null || !mayChange(player)) return ONLY_START;
		if (words.isBlank()) askFind(player);
		else hub.find(player, words.strip().length() > 40 ? words.strip().substring(0, 40) : words.strip());
		return null;
	}

	/** The same as a click on a button that goes there. */
	void click(ServerPlayer player, String to) {
		onClick(player, to(to));
	}

	/** The tabs this player has: the owner gets one more, unless they're looking at what friends see. */
	List<Page> pages(ServerPlayer player) {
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

	/** An owner without the mod has no panel to send its settings, so they start from the last game's. */
	void begin(ServerPlayer player) {
		if (shared != null || !game.mayControl(player)) return;
		shared = game.settings.copy();
		sharedChanged = true;
	}

	public void open(ServerPlayer player) {
		begin(player);
		if (shared == null || !mayOpen(player)) {
			me(player, new String[] {"me"});
			return;
		}
		main(player, null);
	}

	/** Closes whichever kind of page someone has open. */
	static void close(ServerPlayer player) {
		if (player.containerMenu instanceof Chest) player.closeContainer();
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
			if (to.startsWith("tab:") && !to.equals("tab:" + p)) everything.remove(player.getUUID());
			// Only say so when something really changed.
			if (to.equals("tab:" + p) && mayChange(player) && !was.equals(Settings.GSON.toJson(settingsOf(player)))) message = "Saved";
			parts = to.split(":", -1);
		}
		switch (parts[0]) {
			case "close" -> close(player);
			case "preview" -> open(player, true);
			case "arrange" -> {
				if (mayChange(player)) game.recaps.arrange(player, false);
				else main(player, "You can start games, but not change the settings.");
			}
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
					show(player, "Matchpoint: End this round?", List.of(text("The fight stops with no winner.", ChatFormatting.WHITE)), List.of(),
						List.of(action(Component.literal("Yes, end it").withStyle(ChatFormatting.RED), null, BUTTON, "control:surestop")), action("Back", null, "main"));
					return;
				}
				if (parts.length == 2 && parts[1].equals("surestop") && mayStop(player)) game.control(player, "stop");
				if (parts.length == 2 && mayStop(player) && Set.of("stop", "skip", "more", "pause", "reset").contains(parts[1])) game.control(player, parts[1]);
				if (parts.length == 2 && Set.of("more", "pause").contains(parts[1])) main(player, null);
				else close(player);
			}
			case "find" -> {
				String problem = find(player, data.getStringOr("word", ""));
				if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
			}
			case "preset" -> {
				String problem = parts.length < 2 ? null : preset(player, parts[1], parts.length > 2 ? parts[2] : "", data.getStringOr("name", ""), "", "");
				if (problem == null && parts.length > 1 && parts[1].equals("save")) hub.saved(player);
				else main(player, problem);
			}
			case "map" -> {
				String what = parts.length > 1 ? parts[1] : "";
				int size = (int) data.getFloatOr("size", OwnMaps.USUAL);
				if (what.equals("edge")) {
					close(player);
					map(player, "edge", "", "", size);
					player.sendSystemMessage(button("[Save this map]", "map:new:" + size, null));
				} else if (what.equals("new")) newMap(player, parts.length > 2 ? number(parts[2]) : size);
				else {
					close(player);
					String problem = what.equals("save") ? map(player, "save", data.getStringOr("name", ""), "", size) : what.equals("rename") && parts.length > 2 ? map(player, "rename", parts[2], data.getStringOr("name", ""), 0) : null;
					if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.YELLOW));
				}
			}
			case "resettab", "sureresettab" -> {
				int p = parts.length > 1 ? number(parts[1]) : -1;
				if (!mayChange(player) || p < 0 || p >= pages(player).size()) main(player, null);
				else if (parts[0].equals("sureresettab")) {
					resetTab(player, p);
					tab(player, p, "This page is back to normal");
				} else {
					show(player, "Matchpoint: Reset this page?", List.of(text("All settings on the " + pages(player).get(p).title() + " page go back to normal.", ChatFormatting.WHITE)), List.of(),
						List.of(action(Component.literal("Yes, reset it").withStyle(ChatFormatting.RED), null, BUTTON, "sureresettab:" + p)), action("Back", null, "tab:" + p));
				}
			}
			case "every" -> every.open(player, parts.length > 1 ? Math.max(0, number(parts[1])) : 0);
			case "tab", "more", "help", "twists", "settwists", "pick", "choose" -> {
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
			case "more" -> {
				if (!everything.remove(player.getUUID())) everything.add(player.getUUID());
				tab(player, p, message);
			}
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
	void resetTab(ServerPlayer player, int p) {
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
					else if (data.contains(key)) problem = option.label(before) + " needs a number";
				}
				case Options.Choice<?> choice -> data.getString(key).ifPresent(index -> choose(choice, after, number(index)));
				case Options.Items items -> {
					String text = data.getStringOr(key, null);
					// Untouched lists keep enchantments and names, which don't fit in the text.
					if (text == null || text.length() > LONGEST_LIST || text.equals(Stacks.text(items.get(before)))) continue;
					List<JsonElement> list = Stacks.parse(text);
					if (list == null) problem = option.label(before) + ": I don't know one of these items. Write it like 2 golden apple, 16 arrow";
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
			if (owner == null) problem = "The owner has to say yes first, but they aren't here.";
			else {
				String many = games.matches("[0-9]{1,2}") ? games : "5";
				owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " wants a Game Night. ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal("[Start " + many + " games]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand("/mp night " + many)))));
				owner.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1);
				player.sendSystemMessage(Component.literal("Asked the owner. It starts when they say yes.").withStyle(ChatFormatting.GRAY));
			}
		} else problem = game.startNight(player, games);
		if (problem != null) player.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.GRAY));
	}

	private void night(ServerPlayer player) {
		List<ActionButton> actions = new ArrayList<>();
		for (int games : new int[] {3, 5, 7, 10}) actions.add(action(games + " games", null, "night:" + games));
		show(player, "Matchpoint: Game Night", List.of(text("Party games in a row. You choose the next game by running to it. Win stars, and whoever has the most at the end gets the crown.", ChatFormatting.WHITE), text("How many games?", ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "main"));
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
			no.accept("A replay is on. You can start a game after it.");
			return;
		}
		if (game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds()) {
			no.accept("A game is already going on.");
			return;
		}
		ServerPlayer owner = owner();
		Settings settings = settingsOf(player).copy();
		if (shared.askFirst && !game.mayControl(player)) {
			if (owner == null) {
				no.accept("The owner has to say yes first, but they aren't here.");
				return;
			}
			close(player);
			player.sendSystemMessage(Component.literal("Asked the owner. It starts when they say yes.").withStyle(ChatFormatting.GRAY));
			if (requests.put(player.getUUID(), settings) != null) return;
			owner.sendSystemMessage(Component.literal(player.getPlainTextName() + " wants to start: ").withStyle(ChatFormatting.AQUA).append(Component.literal(settings.summary() + " ").withStyle(ChatFormatting.GRAY))
				.append(button("[Start]", "allow:" + player.getStringUUID(), null)).append(" ").append(button("[No]", "deny:" + player.getStringUUID(), null)));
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
			owner.sendSystemMessage(Component.literal("That request is too old.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (!yes) {
			player.sendSystemMessage(Component.literal("The owner said no.").withStyle(ChatFormatting.GRAY));
			return;
		}
		requests.clear();
		if (game.phase().running() || game.phase() == Phase.RESTORING) owner.sendSystemMessage(Component.literal("A game is already going on.").withStyle(ChatFormatting.GRAY));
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
			.withClickEvent(new ClickEvent.Custom(CLICK, Optional.of(to(to))))).withStyle(style -> Hints.hover(style, help));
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


	/** What /mp go starts with: the settings the menu shows, or the last game's. */
	Settings startSettings() {
		return shared != null ? shared.copy() : game.settings.copy();
	}

	/** The goal to explain: the one being played, or the one this player would start. */
	Settings.Goal goalFor(ServerPlayer player) {
		return shared == null || !mayOpen(player) ? game.settings.goal : settingsOf(player).goal;
	}

	/** Does one of the things in {@link YouPage#deeds}. Gives back what went wrong, or null. */
	String deed(ServerPlayer player, String[] parts) {
		String with = parts.length > 1 ? parts[1] : "";
		return switch (parts[0]) {
			case "ready" -> game.markReady(player);
			case "again" -> game.rematch(player);
			case "sameitems" -> game.sameItems(player);
			case "here" -> game.shareSpot(player);
			case "team" -> game.nextWish(player);
			case "join" -> game.askToJoin(player);
			case "clip" -> game.clip(player);
			case "next" -> game.watchNext(player);
			case "best" -> game.watchBest(player);
			case "auto" -> game.watchAuto(player);
			case "free" -> game.watchFree(player);
			case "vote" -> number(with) >= 0 ? game.vote(player, number(with) + 1) : null;
			case "loadout" -> number(with) >= 0 ? game.chooseLoadout(player, number(with) + 1) : null;
			case "teamchat" -> {
				game.toggleTeamChat(player);
				yield null;
			}
			case "sitout" -> {
				game.toggleSitOut(player);
				yield null;
			}
			default -> null;
		};
	}

	/** Everything that's only about this player, for whoever doesn't have the mod. */
	void me(ServerPlayer player, String[] parts) {
		String what = parts.length > 1 ? parts[1] : "";
		String message = what.isEmpty() ? null : deed(player, java.util.Arrays.copyOfRange(parts, 1, parts.length));
		switch (what) {
			case "again", "clip", "next", "free", "best", "auto" -> {
				if (message == null) {
					close(player);
					return;
				}
			}
			case "quiet" -> game.toggleQuiet(player);
			case "stats", "top" -> {
				game.openStats(player, what.equals("top") ? "" : player.getStringUUID(), what.equals("top") ? "" : "you");
				return;
			}
			case "summary" -> {
				message = game.recaps.open(player, Recaps.ROUND, 0, false);
				if (message == null) return;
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
				if (parts.length > 2) game.prefs.click(player, parts[2], 1);
				you.settings(player);
				return;
			}
			case "prefs" -> {
				you.settings(player);
				return;
			}
			case "info" -> {
				you.info(player);
				return;
			}
			default -> {
			}
		}
		// What worked shows on the page itself. Only what didn't needs words.
		if (message != null) player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GRAY));
		you.open(player);
	}

	/** What the bottom of the owner's panel says: the game going on, or what's chosen. */
	private void status(ServerPlayer player, Settings settings, List<DialogBody> body, String message) {
		if (message != null) body.add(text(message, message.equals("Saved") ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING;
		long playing = game.server.getPlayerList().getPlayers().stream().filter(p -> !settings.spectators.contains(p.getStringUUID())).count();
		String live = game.liveLine();
		body.add(text(game.replaying() ? "A replay is on. You can start a game after it." : game.isBetweenRounds() ? live.isEmpty() ? "The next round starts in a moment." : live : busy ? (game.isPaused() ? "Paused" : game.phase().label) + (live.isEmpty() || game.isPaused() ? "" : ", " + live) : playing + (playing == 1 ? " player" : " players") + ", " + settings.summary(), ChatFormatting.WHITE));
		if (mayChange(player) && !game.mayControl(player)) body.add(text(hasOwn(player) ? "These are your own settings." : "Everyone changes these settings together.", ChatFormatting.GRAY));
		if (previewing.contains(player.getUUID())) body.add(text("This is what your friends see.", ChatFormatting.GRAY));
		if (!settingsOf(player).returnItems) body.add(text("Nobody gets their items back after this game.", ChatFormatting.RED));
	}

	/** The same buttons as at the bottom of the owner's panel. */
	private void controls(ServerPlayer player, String save, List<ActionButton> actions) {
		boolean busy = game.phase().running() || game.phase() == Phase.RESTORING || game.isBetweenRounds();
		if (mayStart(player) && !busy && !game.replaying()) actions.add(action(Component.literal("Go!").withStyle(ChatFormatting.GREEN), shared.askFirst && !game.mayControl(player) ? "The owner has to say yes" : null, BUTTON, save + "start"));
		if (mayStart(player) && !busy && !game.replaying()) actions.add(action(Component.literal("Game Night...").withStyle(ChatFormatting.GOLD), "Party games in a row, one winner", BUTTON, save + "night"));
		if (!mayStop(player)) return;
		if (game.phase() == Phase.LOBBY && game.canExtend()) {
			actions.add(action("More time", null, save + "control:more"));
			actions.add(action("Start now", "The game with the most players", save + "control:skip"));
		} else if (game.canExtend()) actions.add(action("+1 minute", null, save + "control:more"));
		if (game.phase() == Phase.GATHER) actions.add(action("Fight now", null, save + "control:skip"));
		if (game.phase() == Phase.FIGHT) actions.add(action(game.isPaused() ? "Resume" : "Pause", null, save + "control:pause"));
		if (game.phase().running() || game.isBetweenRounds()) actions.add(action("Stop", null, save + "control:stop"));
		if (game.canReset()) actions.add(action("Reset", "Puts the world back", save + "control:reset"));
	}

	/** The games to pick from. Whatever there is to say goes in chat, where it stays to read. */
	private void main(ServerPlayer player, String message) {
		if (message != null) player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GRAY));
		hub.open(player);
	}

	/** Who wants to see everything on a page of settings, and not only what matters most. */
	final Set<UUID> everything = new HashSet<>();

	/** Everything friends can see on a page. */
	static List<Option> shown(Page page, Settings settings) {
		return page.sections().stream().flatMap(section -> options(section, settings).stream()).toList();
	}

	/** What a page shows before someone clicks More. */
	static List<Option> first(Page page, Settings settings) {
		return Options.first(shown(page, settings), Options.FIRST);
	}

	/** What friends can see of a section. Some things only make sense in the owner's panel. */
	static List<Option> options(Section section, Settings settings) {
		return section.shown(settings).stream().filter(o -> !(o instanceof Options.Special) || Set.of("loadout", "players", "handicaps", "items", "twists", "access", "powers", "replays", "seeMenu", "summary").contains(o.key)).toList();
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
		List<Option> all = shown(page, settings), first = first(page, settings), rest = new ArrayList<>(first);
		boolean whole = everything.contains(player.getUUID());
		if (whole) all.stream().filter(o -> !first.contains(o)).forEach(rest::add);
		for (Option option : rest) {
			String label = option.label(settings);
			explained |= option.help() != null || option instanceof Options.Choice<?>;
			switch (option) {
				case Options.Note note -> body.add(text(label, ChatFormatting.GRAY));
				case Options.Special special -> special(special.key, settings, inputs, extras, p);
				case Options.Toggle toggle -> inputs.add(new Input(option.key, new BooleanInput(Component.literal(label), toggle.on(settings), "true", "false")));
				case Options.Number number -> inputs.add(new Input(option.key, number(label, number, number.get(settings), number.stops(settings))));
				case Options.Choice<?> choice -> {
					if (choice.list) extras.add(action(label + ": " + choice.value(settings) + "...", Hints.of(choice, settings), save + "pick:" + p + ":" + option.key));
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
		List<ActionButton> actions = new ArrayList<>();
		for (int i = 0; i < pages.size(); i++) {
			Page other = pages.get(i);
			Component name = Component.literal((i == p ? "\u25B6 " : "") + other.title()).withStyle(i == p ? ChatFormatting.YELLOW : i >= Options.SHARED.size() ? ChatFormatting.GOLD : ChatFormatting.WHITE);
			actions.add(action(name, null, BUTTON, save + "tab:" + i));
		}
		// The owner without the mod gets the panel's Players and Everyone powers here.
		if (previewing.contains(player.getUUID())) actions.add(action(Component.literal("Back to my own").withStyle(ChatFormatting.GOLD), null, BUTTON, save + "back"));
		if (game.mayControl(player) && !previewing.contains(player.getUUID()) && p < Options.SHARED.size()) actions.add(action(Component.literal("Owner powers...").withStyle(ChatFormatting.GOLD), null, BUTTON, save + "powers"));
		actions.add(action(Component.literal("All games").withStyle(ChatFormatting.GREEN), null, BUTTON, save + "main"));
		actions.add(action(Component.literal("You...").withStyle(ChatFormatting.AQUA), null, BUTTON, save + "me"));
		actions.addAll(extras);
		actions.add(action(Component.literal("In pictures").withStyle(ChatFormatting.GREEN), "One click for each change", BUTTON, save + "every:" + p));
		if (first.size() < all.size()) actions.add(action(whole ? "Less" : "More", null, save + "more:" + p));
		if (explained) actions.add(action("What do these do?", null, save + "help:" + p));
		if (mayChange(player) && !inputs.isEmpty()) actions.add(action("Reset this page", null, save + "resettab:" + p));
		controls(player, save, actions);
		if (!inputs.isEmpty()) actions.add(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), null, BUTTON, save + "tab:" + p));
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
			case "powers" -> actions.add(action(Component.literal("Owner powers...").withStyle(ChatFormatting.GOLD), null, BUTTON, "save:" + p + ":powers"));
			case "replays" -> actions.add(action("Replays...", null, "save:" + p + ":replay"));
			case "summary" -> actions.add(action("What summaries show...", null, "save:" + p + ":arrange"));
			case "seeMenu" -> actions.add(action("See their menu", null, "save:" + p + ":preview"));
			case "loadout" -> {
				List<String> choices = loadoutChoices(settings);
				if (choices.isEmpty()) return;
				inputs.add(new Input("loadout", new SingleOptionInput(WIDTH, choices.stream().map(id -> entry(id, id.equals(Settings.RANDOM_LOADOUT) ? "Random" : id.equals(Settings.PLAYERS_CHOOSE) ? "Own choice"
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
		if (likeAll) entries.add(entry("like", "Same as everyone", like));
		entries.add(entry("cs", "Start games and change settings", !like && change && start));
		entries.add(entry("s", "Only start games", !like && !change && start));
		entries.add(entry("c", "Only change settings", !like && change && !start));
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
			actions.add(action(Component.literal((other == group ? "\u25B6 " : "") + other.label + (on > 0 ? " (" + on + ")" : "")).withStyle(other == group ? ChatFormatting.YELLOW : on > 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE), null, BUTTON, here + other.name()));
		}
		if (!settings.twists.isEmpty()) actions.add(action("All off", null, "settwists:" + p + ":none"));
		actions.add(action(Component.literal("3 random ones").withStyle(ChatFormatting.AQUA), null, BUTTON, "settwists:" + p + ":random"));
		actions.add(action(Component.literal("Save").withStyle(ChatFormatting.GREEN), null, BUTTON, here + "done"));
		String on = settings.twists.isEmpty() ? "No twists yet. Pick as many as you want." : "On: " + String.join(", ", settings.twists.stream().map(t -> t.label).toList());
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
			actions.add(action(name, Hints.value(value), BUTTON, "choose:" + p + ":" + choice.key + ":" + i));
		}
		show(player, choice.label(settings) + (group == null ? "" : ": " + group), List.of(text("Now: " + choice.value(settings), ChatFormatting.GRAY)), List.of(), actions, action("Back", null, "tab:" + p));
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
