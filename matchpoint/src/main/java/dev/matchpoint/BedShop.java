package dev.matchpoint;

import dev.matchpoint.BedWars.Coin;
import dev.matchpoint.BedWars.Kit;
import dev.matchpoint.BedWars.Team;
import dev.matchpoint.BedWars.Trap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * The two shops of Bed Wars. They look like a chest, which every game can show, so friends without the mod see exactly
 * the same. A click buys. Nothing can be put in or taken out.
 */
final class BedShop extends ChestMenu {
	private enum Tab {
		QUICK("Quick buy", "nether_star"), BLOCKS("Blocks", "terracotta"), MELEE("Melee", "golden_sword"), ARMOR("Armor", "chainmail_boots"), TOOLS("Tools", "stone_pickaxe"), RANGED("Ranged", "bow"), POTIONS("Potions", "brewing_stand"), UTILITY("Utility", "tnt");

		final String label, icon;

		Tab(String label, String icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	/** What it takes to buy something, and what happens then. Gives back why not, or null. */
	private interface Buy {
		String now(BedWars war, ServerPlayer p, int hotbar);
	}

	/** One thing for sale. */
	private record Good(String key, Tab tab, String name, String about, Function<Look, ItemStack> icon, Function<Look, Coin> coin, Function<Look, Integer> price, Function<Look, String> have, Buy buy) {
	}

	/** Who's looking, for prices and icons that differ from one player to the next. */
	private record Look(BedWars war, ServerPlayer p, Team team, Kit kit) {
		int price(int full) {
			return war.settings().bedSale ? (full + 1) / 2 : full;
		}
	}

	private static final Map<String, Good> GOODS = new LinkedHashMap<>();
	/** What the first page shows until someone changes it. */
	private static final List<String> FIRST = List.of("wool", "stone_sword", "chain", "pickaxe", "bow", "speed", "tnt", "planks", "iron_sword", "iron", "shears", "arrows", "invisibility", "water", "end_stone", "diamond_sword", "diamond", "axe", "fireball", "golden_apple", "pearl");

	private static void good(Good g) {
		GOODS.put(g.key, g);
	}

	/** Something that simply goes in their inventory. */
	private static void item(String key, Tab tab, String name, String about, Coin coin, int price, Function<Look, ItemStack> makes) {
		item(key, tab, name, about, coin, price, price, makes);
	}

	/** @param big what it costs with three or more on a team */
	private static void item(String key, Tab tab, String name, String about, Coin coin, int small, int big, Function<Look, ItemStack> makes) {
		good(new Good(key, tab, name, about, makes, l -> coin, l -> l.war.perTeam() >= 3 ? big : small, l -> null, (war, p, hotbar) -> {
			ItemStack stack = makes.apply(look(war, p));
			Inventory bag = p.getInventory();
			if (bag.getFreeSlot() < 0 && bag.getSlotWithRemainingSpace(stack) < 0) return "Your inventory is full!";
			String no = war.pay(p, coin, look(war, p).price(war.perTeam() >= 3 ? big : small));
			if (no != null) return no;
			// A number key puts it right there.
			if (hotbar >= 0 && bag.getItem(hotbar).isEmpty()) bag.setItem(hotbar, stack);
			else BedWars.give(p, stack);
			return null;
		}));
	}

	private static void sword(String key, String name, Coin coin, int small, int big) {
		good(new Good(key, Tab.MELEE, name, "Takes the place of your wooden sword.", l -> new ItemStack(Play.item(key)), l -> coin, l -> l.war.perTeam() >= 3 ? big : small, l -> null, (war, p, hotbar) -> {
			String no = war.pay(p, coin, look(war, p).price(war.perTeam() >= 3 ? big : small));
			if (no != null) return no;
			ItemStack stack = new ItemStack(Play.item(key));
			stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
			Inventory bag = p.getInventory();
			for (int i = 0; i < 36; i++) if (bag.getItem(i).is(Items.WOODEN_SWORD)) {
				bag.setItem(i, stack);
				return null;
			}
			BedWars.give(p, stack);
			return null;
		}));
	}

	private static void armor(String key, String name, int tier, String icon, Coin coin, int price) {
		good(new Good(key, Tab.ARMOR, name, "Leggings and boots. You keep them when you die.", l -> new ItemStack(Play.item(icon + "_boots")), l -> coin, l -> price, l -> l.kit.armor >= tier ? l.kit.armor == tier ? "You're wearing it" : "You have better armor" : null, (war, p, hotbar) -> {
			String no = war.pay(p, coin, look(war, p).price(price));
			if (no == null) war.kit(p).armor = tier;
			return no;
		}));
	}

	private static final Coin[] TOOL_COIN = {Coin.IRON, Coin.IRON, Coin.GOLD, Coin.GOLD};
	private static final int[] TOOL_PRICE = {10, 10, 3, 6};

	private static void tool(String key, String name, boolean pick) {
		good(new Good(key, Tab.TOOLS, name, "Gets better every time. When you die, it goes down one step, but never below the first.", l -> BedWars.tool(l.p, pick, Math.min(4, (pick ? l.kit.pick : l.kit.axe) + 1)), l -> TOOL_COIN[Math.min(3, pick ? l.kit.pick : l.kit.axe)], l -> TOOL_PRICE[Math.min(3, pick ? l.kit.pick : l.kit.axe)],
			l -> (pick ? l.kit.pick : l.kit.axe) >= 4 ? "You have the best one" : null, (war, p, hotbar) -> {
				Kit k = war.kit(p);
				int now = pick ? k.pick : k.axe;
				String no = war.pay(p, TOOL_COIN[now], look(war, p).price(TOOL_PRICE[now]));
				if (no != null) return no;
				if (pick) k.pick++;
				else k.axe++;
				return null;
			}));
	}

	private static ItemStack named(ItemStack stack, String mark, String name) {
		if (mark != null) Goals.mark(stack, mark);
		stack.set(DataComponents.ITEM_NAME, Component.literal(name));
		return stack;
	}

	private static ItemStack potion(Holder<MobEffect> what, int seconds, int level, int color, String name) {
		ItemStack stack = new ItemStack(Items.POTION);
		stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(color), List.of(new MobEffectInstance(what, seconds * 20, level)), Optional.empty()));
		stack.set(DataComponents.ITEM_NAME, Component.literal(name));
		return stack;
	}

	private static String color(Look l) {
		return BedMaps.COLORS[l.team.index];
	}

	static {
		item("wool", Tab.BLOCKS, "Wool", "Great for bridges. Turns into your team's color.", Coin.IRON, 4, l -> new ItemStack(Play.item(color(l) + "_wool"), 16));
		item("terracotta", Tab.BLOCKS, "Hardened clay", "Holds a bit longer than wool.", Coin.IRON, 12, l -> new ItemStack(Play.item(color(l) + "_terracotta"), 16));
		item("glass", Tab.BLOCKS, "Blast-proof glass", "No explosion gets through it.", Coin.IRON, 12, l -> new ItemStack(Play.item(color(l) + "_stained_glass"), 4));
		item("end_stone", Tab.BLOCKS, "End stone", "A solid wall around your bed.", Coin.IRON, 24, l -> new ItemStack(Items.END_STONE, 12));
		item("ladder", Tab.BLOCKS, "Ladder", "Up, and down again.", Coin.IRON, 4, l -> new ItemStack(Items.LADDER, 8));
		item("planks", Tab.BLOCKS, "Wooden planks", "Strong. Takes an axe.", Coin.GOLD, 4, l -> new ItemStack(Items.OAK_PLANKS, 16));
		item("obsidian", Tab.BLOCKS, "Obsidian", "Hardly anything gets through this.", Coin.EMERALD, 4, l -> new ItemStack(Items.OBSIDIAN, 4));

		sword("stone_sword", "Stone sword", Coin.IRON, 10, 10);
		sword("iron_sword", "Iron sword", Coin.GOLD, 7, 7);
		sword("diamond_sword", "Diamond sword", Coin.EMERALD, 4, 3);
		item("stick", Tab.MELEE, "Knockback stick", "Off the edge they go.", Coin.GOLD, 5, l -> Play.enchanted(l.p, named(new ItemStack(Items.STICK), null, "Knockback stick"), Enchantments.KNOCKBACK, 1));

		armor("chain", "Chainmail armor", 1, "chainmail", Coin.IRON, 24);
		armor("iron", "Iron armor", 2, "iron", Coin.GOLD, 12);
		armor("diamond", "Diamond armor", 3, "diamond", Coin.EMERALD, 6);

		good(new Good("shears", Tab.TOOLS, "Shears", "Cut through wool in no time. You keep them when you die.", l -> new ItemStack(Items.SHEARS), l -> Coin.IRON, l -> 20, l -> l.kit.shears ? "You have them" : null, (war, p, hotbar) -> {
			String no = war.pay(p, Coin.IRON, look(war, p).price(20));
			if (no == null) war.kit(p).shears = true;
			return no;
		}));
		tool("pickaxe", "Pickaxe", true);
		tool("axe", "Axe", false);

		item("arrows", Tab.RANGED, "Arrows", "For your bow.", Coin.GOLD, 2, l -> new ItemStack(Items.ARROW, 6));
		item("bow", Tab.RANGED, "Bow", "Knock them off their bridge.", Coin.GOLD, 12, l -> bow(l, 0, 0));
		item("power_bow", Tab.RANGED, "Bow (Power I)", "Hits harder.", Coin.GOLD, 20, l -> bow(l, 1, 0));
		item("punch_bow", Tab.RANGED, "Bow (Power I, Punch I)", "Hits harder and pushes further.", Coin.EMERALD, 6, l -> bow(l, 1, 1));

		item("speed", Tab.POTIONS, "Speed II potion", "45 seconds.", Coin.EMERALD, 1, l -> potion(MobEffects.SPEED, 45, 1, 0x7CAFC6, "Speed II potion"));
		item("jump", Tab.POTIONS, "Jump V potion", "45 seconds.", Coin.EMERALD, 1, l -> potion(MobEffects.JUMP_BOOST, 45, 4, 0x22FF4C, "Jump V potion"));
		item("invisibility", Tab.POTIONS, "Invisibility potion", "30 seconds, armor and all. A hit ends it.", Coin.EMERALD, 2, l -> potion(MobEffects.INVISIBILITY, 30, 0, 0x7F8392, "Invisibility potion"));

		item("golden_apple", Tab.UTILITY, "Golden apple", "Heals you fast.", Coin.GOLD, 3, l -> new ItemStack(Items.GOLDEN_APPLE));
		item("bedbug", Tab.UTILITY, "Bedbug", "Throw it. A silverfish keeps them busy where it lands.", Coin.IRON, 24, l -> named(new ItemStack(Items.SNOWBALL), "bug", "Bedbug"));
		item("golem", Tab.UTILITY, "Dream defender", "An iron golem guards your island for 4 minutes.", Coin.IRON, 120, l -> named(new ItemStack(Items.IRON_GOLEM_SPAWN_EGG), "golem", "Dream defender"));
		item("fireball", Tab.UTILITY, "Fireball", "Right click to shoot it. It blows bridges and people away, you too.", Coin.IRON, 40, l -> named(new ItemStack(Items.FIRE_CHARGE), null, "Fireball"));
		item("tnt", Tab.UTILITY, "TNT", "Lights by itself.", Coin.GOLD, 4, 8, l -> new ItemStack(Items.TNT));
		item("pearl", Tab.UTILITY, "Ender pearl", "The quickest way to their bed.", Coin.EMERALD, 4, l -> new ItemStack(Items.ENDER_PEARL));
		item("water", Tab.UTILITY, "Water bucket", "Slows them down, and stops explosions.", Coin.GOLD, 2, 3, l -> new ItemStack(Items.WATER_BUCKET));
		item("bridge", Tab.UTILITY, "Bridge egg", "Throw it and run: it builds a bridge behind itself.", Coin.EMERALD, 1, l -> named(new ItemStack(Items.EGG), "bridge", "Bridge egg"));
		item("milk", Tab.UTILITY, "Magic milk", "No trap sees you for 30 seconds.", Coin.GOLD, 4, l -> named(new ItemStack(Items.MILK_BUCKET), "milk", "Magic milk"));
		item("sponge", Tab.UTILITY, "Sponge", "Soaks up water.", Coin.GOLD, 2, 3, l -> new ItemStack(Items.SPONGE, 4));
		item("tower", Tab.UTILITY, "Pop-up tower", "A tower with a ladder, in a second.", Coin.IRON, 24, l -> named(new ItemStack(Items.TRAPPED_CHEST), "tower", "Pop-up tower"));
	}

	private static ItemStack bow(Look l, int power, int punch) {
		ItemStack bow = new ItemStack(Items.BOW);
		bow.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
		if (power > 0) Play.enchanted(l.p, bow, Enchantments.POWER, power);
		if (punch > 0) Play.enchanted(l.p, bow, Enchantments.PUNCH, punch);
		return bow;
	}

	private static Look look(BedWars war, ServerPlayer p) {
		return new Look(war, p, war.team(p), war.kit(p));
	}

	// The screen

	private final BedWars war;
	private final ServerPlayer who;
	private final SimpleContainer box;
	private final boolean items;
	private Tab tab = Tab.QUICK;
	/** What a click on each slot buys. */
	private final Map<Integer, String> at = new LinkedHashMap<>();

	private BedShop(int id, Inventory bag, SimpleContainer box, BedWars war, ServerPlayer who, boolean items) {
		super(MenuType.GENERIC_9x6, id, bag, box, 6);
		this.box = box;
		this.war = war;
		this.who = who;
		this.items = items;
		draw();
	}

	static void open(BedWars war, ServerPlayer p, boolean items) {
		p.openMenu(new SimpleMenuProvider((id, bag, player) -> new BedShop(id, bag, new SimpleContainer(54), war, p, items), Component.literal(items ? "Item shop" : "Team upgrades")));
	}

	@Override
	public boolean stillValid(Player player) {
		return player.isAlive();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slot) {
		return ItemStack.EMPTY;
	}

	/** Every click comes here first. The items are only pictures, so nothing ever moves. */
	@Override
	public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (slot >= 0 && slot < 54 && input != ContainerInput.QUICK_CRAFT && input != ContainerInput.PICKUP_ALL && war.game.phase() == Phase.FIGHT) press(slot, input == ContainerInput.QUICK_MOVE, input == ContainerInput.SWAP && button < 9 ? button : -1);
		setCarried(ItemStack.EMPTY);
		sendAllDataToRemote();
	}

	/** For the tests, and for a click: whatever is on this slot. */
	void press(int slot, boolean shift, int hotbar) {
		if (items && slot < Tab.values().length) {
			tab = Tab.values()[slot];
			Game.soundFor(who, SoundEvents.UI_BUTTON_CLICK.value(), 1);
			draw();
			return;
		}
		String key = at.get(slot);
		if (key == null) return;
		if (!items) {
			said(upgrade(key), null);
			draw();
			return;
		}
		Good g = GOODS.get(key);
		if (g == null) return;
		if (shift) {
			favorite(key);
			draw();
			return;
		}
		Look l = look(war, who);
		String no = g.have.apply(l);
		if (no == null) no = g.buy.now(war, who, hotbar);
		said(no, g.name);
		war.refit(who);
		draw();
	}

	/** For the tests: buys something by its name. */
	static String buy(BedWars war, ServerPlayer p, String key) {
		Good g = GOODS.get(key);
		if (g == null) return "There's no " + key;
		String no = g.have.apply(look(war, p));
		if (no == null) no = g.buy.now(war, p, -1);
		war.refit(p);
		return no;
	}

	private void said(String no, String bought) {
		if (no != null) {
			who.sendSystemMessage(Component.literal(no).withStyle(ChatFormatting.RED));
			Game.soundFor(who, SoundEvents.ENDERMAN_TELEPORT, 0.6f);
			return;
		}
		if (bought != null) who.sendSystemMessage(Component.literal("You bought ").withStyle(ChatFormatting.GREEN).append(Component.literal(bought).withStyle(ChatFormatting.GOLD)));
		Game.soundFor(who, SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
	}

	/** Shift and a click: on the first page, or off it again. */
	private void favorite(String key) {
		List<String> mine = new ArrayList<>(quick());
		if (tab == Tab.QUICK) {
			mine.set(mine.indexOf(key), "");
			who.sendSystemMessage(Component.literal(GOODS.get(key).name + " is off your quick buy page").withStyle(ChatFormatting.YELLOW));
		} else if (mine.contains(key)) {
			who.sendSystemMessage(Component.literal(GOODS.get(key).name + " is on your quick buy page already").withStyle(ChatFormatting.YELLOW));
			return;
		} else {
			int free = mine.indexOf("");
			if (free < 0) {
				who.sendSystemMessage(Component.literal("Your quick buy page is full. Shift-click something there to take it off first.").withStyle(ChatFormatting.RED));
				return;
			}
			mine.set(free, key);
			who.sendSystemMessage(Component.literal(GOODS.get(key).name + " is on your quick buy page now").withStyle(ChatFormatting.GREEN));
		}
		war.game.prefs.quick(who.getUUID(), mine);
		Game.soundFor(who, SoundEvents.UI_BUTTON_CLICK.value(), 1.4f);
	}

	private List<String> quick() {
		List<String> mine = war.game.prefs.quick(who.getUUID());
		if (mine == null) return FIRST;
		List<String> page = new ArrayList<>();
		for (int i = 0; i < 21; i++) page.add(i < mine.size() && GOODS.containsKey(mine.get(i)) ? mine.get(i) : "");
		return page;
	}

	private static ItemStack picture(ItemStack stack, Component name, List<Component> lines) {
		stack.set(DataComponents.CUSTOM_NAME, Component.empty().append(name).withStyle(s -> s.withItalic(false)));
		stack.set(DataComponents.LORE, new ItemLore(lines.stream().map(l -> (Component) Component.empty().append(l).withStyle(s -> s.withItalic(false))).toList()));
		stack.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true).withHidden(DataComponents.UNBREAKABLE, true));
		return stack;
	}

	private static Component gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	/** Long sentences on more lines, so the box next to the mouse stays narrow. */
	private static List<Component> wrap(String text) {
		List<Component> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() + word.length() > 34) {
				lines.add(gray(line.toString().strip()));
				line.setLength(0);
			}
			line.append(word).append(' ');
		}
		lines.add(gray(line.toString().strip()));
		return lines;
	}

	private void draw() {
		at.clear();
		for (int i = 0; i < 54; i++) box.setItem(i, ItemStack.EMPTY);
		if (items) drawItems();
		else drawUpgrades();
		int slot = 0;
		for (Coin coin : Coin.values()) {
			int have = Play.count(who, s -> s.is(coin.item()));
			box.setItem(new int[] {47, 48, 50, 51}[slot++], picture(new ItemStack(coin.item(), Math.clamp(have, 1, 64)), Component.literal("You have " + coin.many(have)).withStyle(have > 0 ? coin.color : ChatFormatting.DARK_GRAY), List.of()));
		}
	}

	private void drawItems() {
		for (Tab t : Tab.values()) {
			box.setItem(t.ordinal(), picture(new ItemStack(Play.item(t.icon)), Component.literal(t.label).withStyle(t == tab ? ChatFormatting.GREEN : ChatFormatting.YELLOW), t == tab ? List.of() : List.of(Component.literal("Click to see").withStyle(ChatFormatting.GRAY))));
		}
		for (int i = 0; i < 9; i++) box.setItem(9 + i, picture(new ItemStack(Play.item(i == tab.ordinal() ? "lime_stained_glass_pane" : "gray_stained_glass_pane")), Component.literal(i == tab.ordinal() ? tab.label : " ").withStyle(ChatFormatting.GREEN), List.of()));
		List<String> keys = tab == Tab.QUICK ? quick() : GOODS.values().stream().filter(g -> g.tab == tab).map(Good::key).toList();
		Look l = look(war, who);
		for (int i = 0; i < Math.min(21, keys.size()); i++) {
			int slot = 19 + i / 7 * 9 + i % 7;
			if (keys.get(i).isEmpty()) {
				box.setItem(slot, picture(new ItemStack(Play.item("red_stained_glass_pane")), Component.literal("Empty").withStyle(ChatFormatting.RED), wrap("Shift-click something on another page to put it here.")));
				continue;
			}
			Good g = GOODS.get(keys.get(i));
			at.put(slot, g.key);
			Coin coin = g.coin.apply(l);
			int price = l.price(g.price.apply(l)), have = Play.count(who, s -> s.is(coin.item()));
			String no = g.have.apply(l);
			List<Component> lines = new ArrayList<>();
			if (no == null) lines.add(Component.literal("Cost: ").withStyle(ChatFormatting.GRAY).append(Component.literal(coin.many(price)).withStyle(coin.color)));
			lines.add(Component.empty());
			lines.addAll(wrap(g.about));
			lines.add(Component.empty());
			lines.add(no != null ? Component.literal(no).withStyle(ChatFormatting.GREEN) : have >= price ? Component.literal("Click to buy").withStyle(ChatFormatting.YELLOW) : Component.literal("You need " + coin.many(price - have) + " more").withStyle(ChatFormatting.RED));
			lines.add(Component.literal(tab == Tab.QUICK ? "Shift-click to take it off this page" : "Shift-click to add it to quick buy").withStyle(ChatFormatting.DARK_GRAY));
			ItemStack icon = picture(g.icon.apply(l), Component.literal(g.name).withStyle(no != null || have >= price ? ChatFormatting.GREEN : ChatFormatting.RED), lines);
			if (no != null) icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			box.setItem(slot, icon);
		}
	}

	// Upgrades for the whole team

	private static final String[] ROMAN = {"I", "II", "III", "IV"};

	private int cost(String key) {
		boolean big = war.perTeam() >= 3;
		Team t = war.team(who);
		int full = switch (key) {
			case "sharp" -> big ? 8 : 4;
			case "armor" -> (big ? new int[] {5, 10, 20, 30} : new int[] {2, 4, 8, 16})[Math.min(3, t.armor)];
			case "haste" -> (big ? new int[] {4, 6} : new int[] {2, 4})[Math.min(1, t.haste)];
			case "forge" -> (big ? new int[] {4, 8, 12, 16} : new int[] {2, 4, 6, 8})[Math.min(3, t.forge)];
			case "pool" -> big ? 3 : 1;
			case "buff" -> 5;
			case "boots" -> (big ? new int[] {2, 4} : new int[] {1, 2})[Math.min(1, t.boots)];
			default -> 1 << Math.min(2, t.traps.size());
		};
		return look(war, who).price(full);
	}

	private String full(String key) {
		Team t = war.team(who);
		return switch (key) {
			case "sharp" -> t.sharp;
			case "armor" -> t.armor >= 4;
			case "haste" -> t.haste >= 2;
			case "forge" -> t.forge >= 4;
			case "pool" -> t.pool;
			case "buff" -> t.buff;
			case "boots" -> t.boots >= 2;
			default -> t.traps.size() >= 3;
		} ? key.startsWith("trap") ? "Three traps are waiting already" : "Your team has all of it" : null;
	}

	/** Buys something for the team. Gives back why not, or null. */
	String upgrade(String key) {
		String no = full(key);
		if (no != null) return no;
		no = war.pay(who, Coin.DIAMOND, cost(key));
		if (no != null) return no;
		Team t = war.team(who);
		String name = switch (key) {
			case "sharp" -> {
				t.sharp = true;
				yield "Sharpened swords";
			}
			case "armor" -> "Reinforced armor " + ROMAN[t.armor++];
			case "haste" -> "Maniac miner " + ROMAN[t.haste++];
			case "forge" -> FORGE[t.forge++];
			case "boots" -> "Cushioned boots " + ROMAN[t.boots++];
			case "pool" -> {
				t.pool = true;
				yield "Heal pool";
			}
			case "buff" -> {
				t.buff = true;
				yield "Dragon buff";
			}
			default -> {
				Trap trap = Trap.valueOf(key.substring(5));
				t.traps.add(trap);
				yield trap.label;
			}
		};
		war.tellTeam(t, Component.literal(who.getPlainTextName()).withStyle(t.color()).append(Component.literal(" bought ").withStyle(ChatFormatting.GREEN)).append(Component.literal(name).withStyle(ChatFormatting.GOLD)));
		return null;
	}

	private static final String[] FORGE = {"Iron forge", "Golden forge", "Emerald forge", "Molten forge"};

	private void drawUpgrades() {
		Team t = war.team(who);
		offer(10, "sharp", new ItemStack(Items.IRON_SWORD), "Sharpened swords", "Sharpness I on every sword and axe of your team, for good.", 1, t.sharp ? 1 : 0, null);
		offer(11, "armor", new ItemStack(Items.IRON_CHESTPLATE), "Reinforced armor", "Protection on everything your team wears.", 4, t.armor, new String[] {"Protection I", "Protection II", "Protection III", "Protection IV"});
		offer(12, "haste", new ItemStack(Items.GOLDEN_PICKAXE), "Maniac miner", "Your team digs faster, for good.", 2, t.haste, new String[] {"Haste I", "Haste II"});
		offer(19, "forge", new ItemStack(Items.FURNACE), "Better forge", "More comes out of the forge on your island.", 4, t.forge, new String[] {"+50% iron and gold", "+100% iron and gold", "Emeralds too", "+200% iron and gold"});
		offer(20, "pool", new ItemStack(Items.BEACON), "Heal pool", "Your team heals on its own island.", 1, t.pool ? 1 : 0, null);
		offer(21, "boots", new ItemStack(Items.DIAMOND_BOOTS), "Cushioned boots", "Falling hurts your team less.", 2, t.boots, new String[] {"Feather falling I", "Feather falling II"});
		offer(22, "buff", new ItemStack(Items.DRAGON_EGG), "Dragon buff", "Two dragons instead of one in sudden death.", 1, t.buff ? 1 : 0, null);
		int slot = 14;
		for (Trap trap : Trap.values()) {
			offer(slot, "trap:" + trap.name(), new ItemStack(Play.item(trap.icon)), trap.label, trap.about + " Goes off once, for the first enemy who comes close.", 0, 0, null);
			slot += slot == 16 ? 8 : 1;
		}
		for (int i = 0; i < 9; i++) box.setItem(27 + i, picture(new ItemStack(Play.item("gray_stained_glass_pane")), Component.literal(i > 2 && i < 6 ? "Traps waiting" : " ").withStyle(ChatFormatting.GRAY), List.of()));
		for (int i = 0; i < 3; i++) {
			Trap trap = i < t.traps.size() ? t.traps.get(i) : null;
			ItemStack stack = trap == null ? new ItemStack(Play.item("light_gray_stained_glass"), i + 1) : new ItemStack(Play.item(trap.icon), i + 1);
			box.setItem(39 + i, picture(stack, Component.literal("Trap " + (i + 1) + ": " + (trap == null ? "none" : trap.label)).withStyle(trap == null ? ChatFormatting.RED : ChatFormatting.GREEN), wrap(trap == null ? "Each one costs more than the last." : trap.about)));
		}
	}

	private void offer(int slot, String key, ItemStack icon, String name, String about, int steps, int now, String[] each) {
		at.put(slot, key);
		int price = cost(key), have = Play.count(who, s -> s.is(Coin.DIAMOND.item()));
		String no = full(key);
		List<Component> lines = new ArrayList<>(wrap(about));
		if (each != null) {
			lines.add(Component.empty());
			for (int i = 0; i < steps; i++) lines.add(Component.literal((i < now ? "\u2714 " : "  ") + ROMAN[i] + ": " + each[i]).withStyle(i < now ? ChatFormatting.GREEN : i == now ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
		}
		lines.add(Component.empty());
		if (no == null) lines.add(Component.literal("Cost: ").withStyle(ChatFormatting.GRAY).append(Component.literal(Coin.DIAMOND.many(price)).withStyle(ChatFormatting.AQUA)));
		lines.add(no != null ? Component.literal(no).withStyle(ChatFormatting.GREEN) : have >= price ? Component.literal("Click to buy").withStyle(ChatFormatting.YELLOW) : Component.literal("You need " + Coin.DIAMOND.many(price - have) + " more").withStyle(ChatFormatting.RED));
		ItemStack shown = picture(icon, Component.literal(name).withStyle(no != null || have >= price ? ChatFormatting.GREEN : ChatFormatting.RED), lines);
		if (now > 0) shown.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		box.setItem(slot, shown);
	}
}
