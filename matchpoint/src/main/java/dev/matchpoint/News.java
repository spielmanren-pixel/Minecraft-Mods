package dev.matchpoint;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** What came with the last big update, on one page where a click brings you there. Everyone hears about it once. */
final class News {
	static final String VERSION = "5.1";

	/** @param menu whether it's in the menu for setting up games, which not everyone has */
	private record Item(String icon, String name, String line, boolean menu, BiConsumer<Game, ServerPlayer> opens) {
	}

	private static final List<Item> ITEMS = List.of(
		new Item("spyglass", "A whole new look", "Every page is clearer, and it moves", true, (g, p) -> g.menus.hub.tab(p, 0)),
		new Item("painting", "Every setting in pictures", "No typing, just clicks", true, (g, p) -> g.menus.every.open(p, 0)),
		new Item("clock", "No more waiting for maps", "The same map again starts right away", true, (g, p) -> g.menus.find(p, "map")),
		new Item("feather", "Make it yours", "Moving menus, sounds and hints", false, (g, p) -> g.menus.you.settings(p)),
		new Item("armor_stand", "Bots", "Play alone, or fill up a game", true, (g, p) -> g.menus.find(p, "bots")),
		new Item("slime_block", "9 sports and party games", "Soccer, laser tag, boat races and more", true, (g, p) -> g.menus.hub.tab(p, Mode.GROUPS.indexOf(Settings.Goal.Kind.SPORT))),
		new Item("ender_eye", "Spin for a game", "Luck picks one, in front of everyone", true, (g, p) -> g.menus.hub.tab(p, 0)),
		new Item("firework_rocket", "60 twists", "Lucky blocks, meteors, a hot potato...", true, (g, p) -> g.menus.hub.twists(p)),
		new Item("leather_chestplate", "Wardrobe", "Looks, dances and titles you unlock", false, (g, p) -> g.wardrobe.open(p, Prefs.Pref.KILL)));

	private News() {
	}

	static List<String> names() {
		return ITEMS.stream().map(Item::name).toList();
	}

	static void tell(ServerPlayer p) {
		p.sendSystemMessage(Component.literal("Matchpoint " + VERSION + " is here! ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
			.append(Component.literal("[See what's new]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(false).withClickEvent(new ClickEvent.RunCommand("/mp news")))));
	}

	static void open(Game game, ServerPlayer p) {
		Chest.open(p, "What's new", page -> {
			for (int i = 0; i < ITEMS.size(); i++) {
				Item item = ITEMS.get(i);
				page.put(PLACES[i], Chest.picture(item.icon, Component.literal(item.name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Chest.hint(item.line)), item.menu && !game.menus.mayOpen(p) ? null : () -> item.opens.accept(game, p));
			}
			page.put(49, Chest.picture("oak_door", Chest.text("Close", ChatFormatting.WHITE), List.of()), p::closeContainer);
		});
	}

	private static final int[] PLACES = {10, 12, 14, 16, 28, 30, 32, 34, 22};
}
