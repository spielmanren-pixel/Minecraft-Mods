package dev.matchpoint;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Shows someone around the very first time, by doing instead of reading. Whoever sets up the games clicks their first
 * one together, in {@link Hub} or in the panel. Everyone else picks how their wins and kills look and says what they'd
 * like to play. Once, ever, for everyone, unless they ask for it again.
 */
public final class Tours {
	/** For the tests, which would run into it everywhere. */
	public static boolean off;

	private final Game game;
	private final Path file;
	private final Set<String> seen = new HashSet<>();
	/** Who just came in for the first time, and when to begin. */
	private final Map<UUID, Integer> soon = new HashMap<>();

	Tours(Game game, Path folder) {
		this.game = game;
		file = folder.resolve("matchpoint").resolve("shown-around.json");
		try {
			if (!Files.exists(file)) return;
			String[] ids = Settings.GSON.fromJson(Files.readString(file), String[].class);
			if (ids != null) seen.addAll(List.of(ids));
		} catch (IOException | JsonParseException | NullPointerException e) {
			Matchpoint.LOGGER.warn("Could not read {}", file, e);
		}
	}

	boolean needs(ServerPlayer p) {
		return !off && !seen.contains(p.getStringUUID());
	}

	void done(ServerPlayer p) {
		soon.remove(p.getUUID());
		if (seen.add(p.getStringUUID())) save();
	}

	/** They want to see it once more. */
	void again(ServerPlayer p) {
		if (seen.remove(p.getStringUUID())) save();
		begin(p);
	}

	private void save() {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, Settings.GSON.toJson(new ArrayList<>(seen)));
		} catch (IOException e) {
			Matchpoint.LOGGER.warn("Could not save {}", file, e);
		}
	}

	void onJoin(ServerPlayer p) {
		if (needs(p)) soon.put(p.getUUID(), game.server.getTickCount() + 60);
	}

	void forget(ServerPlayer p) {
		soon.remove(p.getUUID());
	}

	void tick() {
		if (soon.isEmpty() || game.server.getTickCount() % 10 != 0) return;
		for (UUID id : List.copyOf(soon.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p == null) {
				soon.remove(id);
				continue;
			}
			// Never over a game, or over something they opened themselves.
			if (game.server.getTickCount() < soon.get(id) || game.phase() != Phase.IDLE || game.replaying() || p.containerMenu != p.inventoryMenu) continue;
			soon.remove(id);
			if (!needs(p)) continue;
			if (!game.menus.mayChange(p) || !game.menus.mayStart(p)) {
				begin(p);
				continue;
			}
			// Whoever sets up the games is shown around in the menu itself, so all they need is the way there.
			boolean panel = ServerPlayNetworking.canSend(p, Net.StateMessage.TYPE);
			game.titleFor(p, (panel ? Component.literal("Press ").append(Component.keybind("key.matchpoint.open")) : Component.literal("Type /mp")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.literal("Your first game is four clicks away").withStyle(ChatFormatting.WHITE), 120);
		}
	}

	private void begin(ServerPlayer p) {
		if (game.menus.mayChange(p) && game.menus.mayStart(p)) game.menus.hub.around(p);
		else looks(p, Prefs.Pref.WIN);
	}

	// For whoever comes to play

	private static Component step(int n, String text) {
		return Component.literal(n + "/3  " + text);
	}

	/** One and two: what everyone sees when they win, and when they take someone out. A click shows it for real. */
	private void looks(ServerPlayer p, Prefs.Pref pref) {
		boolean win = pref == Prefs.Pref.WIN;
		boolean[] tried = new boolean[1];
		Chest.open(p, step(win ? 1 : 2, win ? "You win! What happens?" : "And when you get a kill?").getString(), page -> {
			String now = game.prefs.shown(p.getUUID(), pref);
			List<String> all = pref.choices.stream().filter(c -> !c.equals("Off")).toList();
			int at = all.size() > 7 ? 19 : 28 - all.size() / 2 - 6;
			for (int i = 0; i < all.size(); i++) {
				String choice = all.get(i);
				boolean on = tried[0] && choice.equals(now);
				var picture = Chest.picture(LOOKS.getOrDefault(choice, "firework_rocket"), Chest.text(choice, on ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of(Chest.text(on ? "This one's yours" : "Click to try it", ChatFormatting.YELLOW)));
				page.put(all.size() > 7 && i >= 7 ? 29 + i - 7 : at + i, on ? Chest.shining(picture) : picture, () -> {
					tried[0] = true;
					game.prefs.set(p.getUUID(), pref, choice);
					game.showEffect(p, pref);
				});
			}
			if (tried[0]) page.put(49, Chest.shining(Chest.picture("lime_concrete", Chest.text("That's me!", ChatFormatting.GREEN), List.of(Chest.text("On to the next one", ChatFormatting.GRAY)))), () -> {
				Game.soundFor(p, SoundEvents.EXPERIENCE_ORB_PICKUP, win ? 1 : 1.2f);
				if (win) looks(p, Prefs.Pref.KILL);
				else wish(p, true);
			});
			page.put(53, Chest.picture("feather", Chest.text("Skip", ChatFormatting.DARK_GRAY), List.of()), () -> end(p));
			page.line(4, "light_blue");
		});
		// Opening it counts: whoever closes it doesn't get it again every time they join.
		done(p);
	}

	private static final Map<String, String> LOOKS = Map.ofEntries(Map.entry("Fireworks", "firework_rocket"), Map.entry("Confetti", "cake"), Map.entry("Hearts", "poppy"), Map.entry("Notes", "note_block"), Map.entry("Petals", "cherry_sapling"),
		Map.entry("Lightning", "lightning_rod"), Map.entry("Souls", "soul_lantern"), Map.entry("Sparks", "blaze_rod"), Map.entry("Embers", "magma_cream"), Map.entry("Magic", "enchanted_book"), Map.entry("Snow", "snowball"));

	/** Three: what they'd like to play. Whoever sets up the games sees it on that game. Also on everyone's own page. */
	void wish(ServerPlayer p, boolean first) {
		Chest.open(p, first ? step(3, "What should we play?").getString() : "What do you want to play?", page -> {
			Settings.Goal mine = game.wishes.get(p.getUUID());
			int at = 0;
			for (Mode mode : Mode.ALL) {
				if (at >= 36) break;
				boolean on = mode.goal() == mine;
				List<Component> about = new ArrayList<>(List.of(Chest.text(mode.line(), ChatFormatting.WHITE), Component.empty()));
				about.addAll(Chest.wrap(mode.goal().help, ChatFormatting.GRAY));
				String who = game.whoWants(mode.goal());
				if (!who.isEmpty()) about.addAll(List.of(Component.empty(), Chest.text(who, ChatFormatting.LIGHT_PURPLE)));
				var picture = Chest.picture(mode.icon(), Chest.text(mode.label(), on ? ChatFormatting.GREEN : ChatFormatting.AQUA), about);
				page.put(at++, on ? Chest.shining(picture) : picture, () -> {
					game.wish(p, on ? null : mode.goal());
					if (first && !on) end(p);
				});
			}
			page.line(4, "light_blue");
			page.put(53, Chest.picture("feather", Chest.text(first ? "Skip" : "Back", ChatFormatting.DARK_GRAY), List.of()), () -> {
				if (first) end(p);
				else game.menus.me(p, new String[] {"me"});
			});
		});
	}

	/** The three things worth knowing, one short line each. */
	private void end(ServerPlayer p) {
		p.closeContainer();
		Game.soundFor(p, SoundEvents.PLAYER_LEVELUP, 1.3f);
		game.showEffect(p, Prefs.Pref.WIN);
		p.sendSystemMessage(Component.literal("You're all set! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(Component.literal("You'll get a countdown when a game starts.").withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE))));
		p.sendSystemMessage(button("/mp me", "Everything that's just for you. ").append(button("/ready", "You're done, go! ")).append(button("/t", "Talk to your team.")));
	}

	private static net.minecraft.network.chat.MutableComponent button(String command, String about) {
		return Component.literal(command + " ").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent.SuggestCommand(command + (command.equals("/t") ? " " : "")))).append(Component.literal(about).withStyle(s -> s.withColor(ChatFormatting.GRAY).withClickEvent(null)));
	}
}
