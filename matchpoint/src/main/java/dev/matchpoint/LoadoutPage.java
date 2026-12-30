package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Loadouts in pictures: to choose one, to look inside, and for whoever sets up games, to make new ones. */
final class LoadoutPage {
	private static final int[] PLACES = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

	private LoadoutPage() {
	}

	private static int place(int i, int all) {
		return all <= PLACES.length ? PLACES[i] : i;
	}

	private static List<Component> inside(Game game, Loadout l) {
		return Chest.wrap(game.loadoutContents(l), ChatFormatting.GRAY);
	}

	private static ItemStack face(Game game, Loadout l) {
		return Kits.face(l.read(game.server.registryAccess()));
	}

	/** Everyone picks their own before the fight. It stays open, so they can still change their mind. */
	static void choose(Game game, ServerPlayer p) {
		Chest.open(p, "Choose your loadout", page -> {
			List<Loadout> all = game.settings.loadouts;
			Contestant c = game.contestants.get(p.getUUID());
			if (c == null || !game.choosingLoadouts()) {
				page.put(22, Chest.picture("clock", Chest.text("There's nothing to choose right now", ChatFormatting.WHITE), List.of()), (Runnable) null);
				return;
			}
			int left = game.gatherLeft();
			page.put(4, Chest.picture("clock", Chest.text(left > 0 ? left + (left == 1 ? " second left" : " seconds left") : "Take your time", left > 0 && left <= 5 ? ChatFormatting.RED : ChatFormatting.YELLOW),
				Chest.wrap(c.ready ? "You're all set. You can still change your mind." : "Click the one you want to fight with.", ChatFormatting.GRAY)), (Runnable) null);
			for (int i = 0; i < Math.min(all.size(), 36); i++) {
				Loadout l = all.get(i);
				boolean mine = c.ready && l.id.equals(c.loadout);
				List<String> others = game.contestants.values().stream().filter(o -> o != c && o.ready && l.id.equals(o.loadout)).map(o -> o.name).toList();
				List<Component> about = new ArrayList<>(inside(game, l));
				about.add(Component.empty());
				if (!others.isEmpty()) about.addAll(Chest.wrap("Also for " + String.join(", ", others), ChatFormatting.LIGHT_PURPLE));
				if (l.id.equals(game.lastLoadoutOf(c.id))) about.add(Chest.text("What you had last time", ChatFormatting.GOLD));
				about.add(Chest.text(mine ? "This one's yours" : "Click to fight with it", mine ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
				about.add(Chest.text("Right-click to look inside", ChatFormatting.DARK_GRAY));
				ItemStack picture = Chest.picture(face(game, l), Component.literal(l.name).withStyle(mine ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), about);
				int number = i + 1;
				page.put(place(i, all.size()), mine ? Chest.shining(picture) : picture, (right, shift) -> {
					if (right) look(game, p, l, () -> choose(game, p), "Fight with it", () -> {
						game.chooseLoadout(p, number);
						choose(game, p);
					}, null);
					else game.chooseLoadout(p, number);
				});
			}
			page.line(4, "light_blue");
			if (all.size() > 1) page.put(49, Chest.picture("ender_eye", Chest.text("Surprise me", ChatFormatting.LIGHT_PURPLE), List.of()), () -> game.chooseLoadout(p, 1 + game.random().nextInt(all.size())));
		});
	}

	/** What's in one, laid out like an inventory. */
	private static void look(Game game, ServerPlayer p, Loadout l, Runnable back, String verb, Runnable does, Runnable away) {
		List<ItemStack> items = l.read(game.server.registryAccess());
		boolean[] sure = new boolean[1];
		Chest.open(p, l.name, page -> {
			for (int i = 9; i < Loadout.FIRST_ARMOR; i++) page.put(i - 9, items.get(i).copy(), (Runnable) null);
			for (int i = 0; i < 9; i++) page.put(27 + i, items.get(i).copy(), (Runnable) null);
			for (int i = 0; i < 4; i++) page.put(36 + i, items.get(39 - i).copy(), (Runnable) null);
			page.put(41, items.get(Loadout.OFF_HAND).copy(), (Runnable) null);
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), back);
			if (does != null) page.put(49, Chest.shining(Chest.picture("lime_dye", Chest.text(verb, ChatFormatting.GREEN), List.of())), does);
			if (away != null) page.put(53, Chest.picture("lava_bucket", Chest.text(sure[0] ? "Really throw it away?" : "Throw it away", ChatFormatting.RED), sure[0] ? List.of(Chest.text("Click once more", ChatFormatting.YELLOW)) : List.of()), () -> {
				if (sure[0]) away.run();
				sure[0] = true;
			});
		});
	}

	/** For whoever sets up games: which one everyone gets, and new ones from what they carry. */
	static void manage(Game game, ServerPlayer p) {
		Menus menus = game.menus;
		Chest.open(p, "Loadouts", page -> {
			Settings s = menus.settingsOf(p);
			List<Loadout> all = s.loadouts;
			boolean used = s.gatherMode == Settings.GatherMode.LOADOUT;
			page.put(4, Chest.picture("armor_stand", Chest.text(all.isEmpty() ? "No loadouts yet" : all.size() == 1 ? "1 loadout" : all.size() + " loadouts", ChatFormatting.WHITE),
				Chest.wrap(all.isEmpty() ? "A loadout is a full set of items to fight with. Put on and pick up what should be in it, then click the book." : used ? "Everyone fights with the one that shines." : "Click one to let everyone fight with it. Nobody has to gather anything then.", ChatFormatting.GRAY)), (Runnable) null);
			for (int i = 0; i < Math.min(all.size(), 36); i++) {
				Loadout l = all.get(i);
				boolean on = used && l.id.equals(s.loadout);
				List<Component> about = new ArrayList<>(inside(game, l));
				about.addAll(List.of(Component.empty(), Chest.text(on ? "Everyone gets this one" : "Click to give it to everyone", on ? ChatFormatting.GREEN : ChatFormatting.YELLOW), Chest.text("Right-click to look inside", ChatFormatting.DARK_GRAY)));
				ItemStack picture = Chest.picture(face(game, l), Component.literal(l.name).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), about);
				page.put(place(i, all.size()), on ? Chest.shining(picture) : picture, (right, shift) -> {
					if (right) look(game, p, l, () -> manage(game, p), "Give it to everyone", () -> {
						use(menus, p, l.id);
						manage(game, p);
					}, menus.mayThrowLoadouts(p) ? () -> {
						menus.throwLoadout(p, l.id);
						manage(game, p);
					} : null);
					else use(menus, p, l.id);
				});
			}
			page.line(4, "light_blue");
			page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> menus.hub.game(p));
			if (all.size() > 1) {
				String now = used ? s.loadout : "";
				ItemStack own = Chest.picture("player_head", Chest.text("Everyone chooses", now.equals(Settings.PLAYERS_CHOOSE) ? ChatFormatting.GREEN : ChatFormatting.AQUA), Chest.wrap("Before the fight, everyone picks the one they like.", ChatFormatting.GRAY));
				ItemStack any = Chest.picture("ender_eye", Chest.text("Surprise", now.equals(Settings.RANDOM_LOADOUT) ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE), Chest.wrap("One of them for everyone, another one every round.", ChatFormatting.GRAY));
				page.put(47, now.equals(Settings.PLAYERS_CHOOSE) ? Chest.shining(own) : own, () -> use(menus, p, Settings.PLAYERS_CHOOSE));
				page.put(48, now.equals(Settings.RANDOM_LOADOUT) ? Chest.shining(any) : any, () -> use(menus, p, Settings.RANDOM_LOADOUT));
			}
			if (!menus.mayChange(p)) return;
			page.put(51, Chest.picture("nether_star", Chest.text("Make one up", ChatFormatting.LIGHT_PURPLE), Chest.wrap("A random one that goes together, such as a knight's or an archer's.", ChatFormatting.GRAY)), () -> say(p, menus.addLoadout(p, "", true)));
			page.put(53, Chest.picture("writable_book", Chest.text("New one from what I carry", ChatFormatting.GREEN), Chest.wrap("Everything you wear and carry now, enchantments and all. To give it a name: /mp saveloadout and the name.", ChatFormatting.GRAY)), () -> say(p, menus.addLoadout(p, "", false)));
		});
	}

	private static void say(ServerPlayer p, String wrong) {
		if (wrong != null) p.sendSystemMessage(Component.literal(wrong).withStyle(ChatFormatting.RED));
	}

	private static void use(Menus menus, ServerPlayer p, String id) {
		menus.change(p, c -> {
			c.gatherMode = Settings.GatherMode.LOADOUT;
			c.loadout = id;
		});
	}
}
