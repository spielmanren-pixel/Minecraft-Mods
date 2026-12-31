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
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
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
		QUICK("Quick Buy", "nether_star"), BLOCKS("Blocks", "terracotta"), MELEE("Melee", "golden_sword"), ARMOR("Armor", "chainmail_boots"), TOOLS("Tools", "stone_pickaxe"), RANGED("Ranged", "bow"), POTIONS("Potions", "brewing_stand"), UTILITY("Utility", "tnt"), ROTATING("Rotating Items", "clock");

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
	private record Good(String key, Tab tab, Function<Look, String> name, String about, Function<Look, ItemStack> icon, Function<Look, Coin> coin, Function<Look, Integer> price, Function<Look, String> have, Buy buy) {
	}

	/** Who's looking, for prices and icons that differ from one player to the next. */
	private record Look(BedWars war, ServerPlayer p, Team team, Kit kit) {
		int price(int full) {
			return war.settings().bedSale ? (full + 1) / 2 : full;
		}
	}

	private static final String FULL = "Purchase Failed! Your inventory is full!";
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
		good(new Good(key, tab, l -> name, about, makes, l -> coin, l -> l.war.perTeam() >= 3 ? big : small, l -> null, (war, p, hotbar) -> {
			ItemStack stack = makes.apply(look(war, p));
			Inventory bag = p.getInventory();
			if (bag.getFreeSlot() < 0 && bag.getSlotWithRemainingSpace(stack) < 0) return FULL;
			String no = war.pay(p, coin, look(war, p).price(war.perTeam() >= 3 ? big : small));
			if (no != null) return no;
			place(p, stack, hotbar);
			return null;
		}));
	}

	private static void sword(String key, String name, Coin coin, int small, int big) {
		good(new Good(key, Tab.MELEE, l -> name, "", l -> new ItemStack(Play.item(key)), l -> coin, l -> l.war.perTeam() >= 3 ? big : small, l -> null, (war, p, hotbar) -> {
			String no = war.pay(p, coin, look(war, p).price(war.perTeam() >= 3 ? big : small));
			if (no != null) return no;
			ItemStack stack = new ItemStack(Play.item(key));
			stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
			Inventory bag = p.getInventory();
			for (int i = 0; i < 36; i++) if (bag.getItem(i).is(Items.WOODEN_SWORD)) {
				bag.setItem(i, stack);
				return null;
			}
			place(p, stack, hotbar);
			return null;
		}));
	}

	private static void armor(String key, String name, int tier, String icon, Coin coin, int price) {
		good(new Good(key, Tab.ARMOR, l -> name, "Leggings and boots you keep for the whole game.", l -> new ItemStack(Play.item(icon + "_boots")), l -> coin, l -> price, l -> l.kit.armor >= tier ? l.kit.armor == tier ? "You already have this!" : "You already have better armor!" : null, (war, p, hotbar) -> {
			String no = war.pay(p, coin, look(war, p).price(price));
			if (no == null) war.kit(p).armor = tier;
			return no;
		}));
	}

	private static final Coin[] TOOL_COIN = {Coin.IRON, Coin.IRON, Coin.GOLD, Coin.GOLD};
	private static final int[] TOOL_PRICE = {10, 10, 3, 6};

	private static final List<String> PICK_NAMES = List.of("Wooden Pickaxe (Efficiency I)", "Iron Pickaxe (Efficiency II)", "Golden Pickaxe (Efficiency III, Sharpness II)", "Diamond Pickaxe (Efficiency III)"),
		AXE_NAMES = List.of("Wooden Axe (Efficiency I)", "Stone Axe (Efficiency I)", "Iron Axe (Efficiency II)", "Diamond Axe (Efficiency III)");

	private static void tool(String key, boolean pick) {
		good(new Good(key, Tab.TOOLS, l -> (pick ? PICK_NAMES : AXE_NAMES).get(Math.min(3, pick ? l.kit.pick : l.kit.axe)), "Gets better each time you buy it. You lose one tier when you die.", l -> BedWars.tool(l.p, pick, Math.min(4, (pick ? l.kit.pick : l.kit.axe) + 1)), l -> TOOL_COIN[Math.min(3, pick ? l.kit.pick : l.kit.axe)], l -> TOOL_PRICE[Math.min(3, pick ? l.kit.pick : l.kit.axe)],
			l -> (pick ? l.kit.pick : l.kit.axe) >= 4 ? "MAXED!" : null, (war, p, hotbar) -> {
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

	/** The next one can follow right away. */
	private static ItemStack pearl() {
		ItemStack stack = new ItemStack(Items.ENDER_PEARL);
		stack.remove(DataComponents.USE_COOLDOWN);
		return stack;
	}

	private static String color(Look l) {
		return BedMaps.COLORS[l.team.index];
	}

	static {
		item("wool", Tab.BLOCKS, "Wool", "Turns into your team's color.", Coin.IRON, 4, l -> new ItemStack(Play.item(color(l) + "_wool"), 16));
		item("terracotta", Tab.BLOCKS, "Hardened Clay", "Harder to break than wool.", Coin.IRON, 12, l -> new ItemStack(Play.item(color(l) + "_terracotta"), 16));
		item("glass", Tab.BLOCKS, "Blast-Proof Glass", "Immune to explosions.", Coin.IRON, 12, l -> new ItemStack(Play.item(color(l) + "_stained_glass"), 4));
		item("end_stone", Tab.BLOCKS, "End Stone", "Solid block to defend your bed.", Coin.IRON, 24, l -> new ItemStack(Items.END_STONE, 12));
		item("ladder", Tab.BLOCKS, "Ladder", "", Coin.IRON, 4, l -> new ItemStack(Items.LADDER, 8));
		item("planks", Tab.BLOCKS, "Wood", "Good against pickaxes and shears.", Coin.GOLD, 4, l -> new ItemStack(Items.OAK_PLANKS, 16));
		item("obsidian", Tab.BLOCKS, "Obsidian", "The best protection for your bed.", Coin.EMERALD, 4, l -> new ItemStack(Items.OBSIDIAN, 4));

		sword("stone_sword", "Stone Sword", Coin.IRON, 10, 10);
		sword("iron_sword", "Iron Sword", Coin.GOLD, 7, 7);
		sword("diamond_sword", "Diamond Sword", Coin.EMERALD, 4, 3);
		item("stick", Tab.MELEE, "Stick (Knockback I)", "", Coin.GOLD, 5, l -> Play.enchanted(l.p, named(new ItemStack(Items.STICK), null, "Stick"), Enchantments.KNOCKBACK, 1));

		armor("chain", "Permanent Chainmail Armor", 1, "chainmail", Coin.IRON, 24);
		armor("iron", "Permanent Iron Armor", 2, "iron", Coin.GOLD, 12);
		armor("diamond", "Permanent Diamond Armor", 3, "diamond", Coin.EMERALD, 6);

		good(new Good("shears", Tab.TOOLS, l -> "Permanent Shears", "You keep them for the whole game.", l -> new ItemStack(Items.SHEARS), l -> Coin.IRON, l -> 20, l -> l.kit.shears ? "UNLOCKED" : null, (war, p, hotbar) -> {
			String no = war.pay(p, Coin.IRON, look(war, p).price(20));
			if (no == null) war.kit(p).shears = true;
			return no;
		}));
		tool("pickaxe", true);
		tool("axe", false);

		item("arrows", Tab.RANGED, "Arrow", "", Coin.GOLD, 2, l -> new ItemStack(Items.ARROW, 6));
		item("bow", Tab.RANGED, "Bow", "", Coin.GOLD, 12, l -> bow(l, 0, 0));
		item("power_bow", Tab.RANGED, "Bow (Power I)", "", Coin.GOLD, 20, l -> bow(l, 1, 0));
		item("punch_bow", Tab.RANGED, "Bow (Power I, Punch I)", "", Coin.EMERALD, 6, l -> bow(l, 1, 1));

		item("speed", Tab.POTIONS, "Speed II Potion (45 seconds)", "", Coin.EMERALD, 1, l -> potion(MobEffects.SPEED, 45, 1, 0x7CAFC6, "Speed II Potion"));
		item("jump", Tab.POTIONS, "Jump V Potion (45 seconds)", "", Coin.EMERALD, 1, l -> potion(MobEffects.JUMP_BOOST, 45, 4, 0x22FF4C, "Jump V Potion"));
		item("invisibility", Tab.POTIONS, "Invisibility Potion (30 seconds)", "Complete invisibility, until you take damage.", Coin.EMERALD, 2, l -> potion(MobEffects.INVISIBILITY, 30, 0, 0x7F8392, "Invisibility Potion"));

		item("golden_apple", Tab.UTILITY, "Golden Apple", "", Coin.GOLD, 3, l -> new ItemStack(Items.GOLDEN_APPLE));
		item("bedbug", Tab.UTILITY, "Bedbug", "Spawns a silverfish where it lands, for 15 seconds.", Coin.IRON, 24, l -> named(new ItemStack(Items.SNOWBALL), "bug", "Bedbug"));
		item("golem", Tab.UTILITY, "Dream Defender", "An iron golem to help defend your base, for 4 minutes.", Coin.IRON, 120, l -> named(new ItemStack(Items.IRON_GOLEM_SPAWN_EGG), "golem", "Dream Defender"));
		item("fireball", Tab.UTILITY, "Fireball", "Right-click to launch. Good for knocking back enemies on bridges.", Coin.IRON, 40, l -> named(new ItemStack(Items.FIRE_CHARGE), "fireball", "Fireball"));
		item("tnt", Tab.UTILITY, "TNT", "Lights itself.", Coin.GOLD, 4, 8, l -> new ItemStack(Items.TNT));
		item("pearl", Tab.UTILITY, "Ender Pearl", "", Coin.EMERALD, 4, l -> pearl());
		item("water", Tab.UTILITY, "Water Bucket", "", Coin.GOLD, 2, 3, l -> new ItemStack(Items.WATER_BUCKET));
		item("bridge", Tab.UTILITY, "Bridge Egg", "Builds a bridge behind it when you throw it.", Coin.EMERALD, 1, l -> named(new ItemStack(Items.EGG), "bridge", "Bridge Egg"));
		item("milk", Tab.UTILITY, "Magic Milk", "No traps for 30 seconds.", Coin.GOLD, 4, l -> named(new ItemStack(Items.MILK_BUCKET), "milk", "Magic Milk"));
		item("sponge", Tab.UTILITY, "Sponge", "", Coin.GOLD, 2, 3, l -> new ItemStack(Items.SPONGE, 4));
		item("tower", Tab.UTILITY, "Compact Pop-up Tower", "Builds a small tower to jump on.", Coin.IRON, 24, l -> named(new ItemStack(Items.TRAPPED_CHEST), "tower", "Compact Pop-up Tower"));
	}

	static {
		for (BedExtras.Extra e : BedExtras.Extra.values()) {
			Function<Look, Integer> price = l -> l.war.perTeam() >= 3 ? e.big : e.small;
			good(new Good(e.key(), Tab.ROTATING, l -> e.label + (e.count > 1 ? " x" + e.count : ""), e.about, l -> e.make(), l -> e.coin, price, l -> e.most > 0 && l.kit.bought.getOrDefault(e.key(), 0) >= e.most ? "You can't buy more of these!" : null, (war, p, hotbar) -> {
				ItemStack stack = e.make();
				Inventory bag = p.getInventory();
				if (bag.getFreeSlot() < 0 && bag.getSlotWithRemainingSpace(stack) < 0) return FULL;
				String no = war.pay(p, e.coin, look(war, p).price(price.apply(look(war, p))));
				if (no != null) return no;
				war.kit(p).bought.merge(e.key(), 1, Integer::sum);
				place(p, stack, hotbar);
				return null;
			}));
		}
	}

	/** A number key puts it right there. Otherwise it goes where they like that kind of thing to be. */
	private static void place(ServerPlayer p, ItemStack stack, int hotbar) {
		Slots.Kind kind = Slots.kind(stack);
		if (hotbar >= 0 && p.getInventory().getItem(hotbar).isEmpty()) p.getInventory().setItem(hotbar, stack);
		else {
			BedWars.give(p, stack);
			Slots.arrange(p, kind);
		}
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
		p.openMenu(new SimpleMenuProvider((id, bag, player) -> new BedShop(id, bag, new SimpleContainer(54), war, p, items), Component.literal(items ? Tab.QUICK.label : "Upgrades & Traps")));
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
		if (items && slot < tabs().size()) {
			tab = tabs().get(slot);
			Game.soundFor(who, SoundEvents.UI_BUTTON_CLICK.value(), 1);
			// The same chest with another name, so the mouse stays where it is.
			who.connection.send(new ClientboundOpenScreenPacket(containerId, MenuType.GENERIC_9x6, Component.literal(tab.label)));
			draw();
			return;
		}
		if (items && slot == 45) {
			BedCompass.trackers(war, who);
			return;
		}
		if (items && slot == 53) {
			Slots.open(who, () -> open(war, who, true));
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
		String no = g.have.apply(l), name = g.name.apply(l);
		if (no == null) no = g.buy.now(war, who, hotbar);
		said(no, name);
		war.refit(who);
		draw();
	}

	/** Whether someone could buy this right now, and has a use for it. */
	static boolean affords(BedWars war, ServerPlayer p, String key) {
		Good g = GOODS.get(key);
		Look l = look(war, p);
		return g != null && g.have.apply(l) == null && Play.count(p, s -> s.is(g.coin.apply(l).item())) >= l.price(g.price.apply(l));
	}

	private static BedShop upgrades(BedWars war, ServerPlayer p) {
		return new BedShop(0, p.getInventory(), new SimpleContainer(54), war, p, false);
	}

	/** Whether someone could buy this upgrade right now. */
	static boolean improves(BedWars war, ServerPlayer p, String key) {
		if (key.equals("bed")) return war.rules.mayBuy(war.team(p)) && Play.count(p, s -> s.is(Coin.EMERALD.item())) >= BedRules.BED;
		if (!war.settings().bedUpgrades) return false;
		BedShop shop = upgrades(war, p);
		return shop.full(key) == null && Play.count(p, s -> s.is(Coin.DIAMOND.item())) >= shop.cost(key);
	}

	/** Whether it's on the page at all. */
	static boolean sells(BedWars war, ServerPlayer p, String key) {
		BedShop shop = upgrades(war, p);
		shop.draw();
		return shop.at.containsValue(key);
	}

	static void improve(BedWars war, ServerPlayer p, String key) {
		upgrades(war, p).upgrade(key);
	}

	/** Buys something by its name, for the bots and the tests. */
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
		if (bought != null) who.sendSystemMessage(Component.literal("You purchased ").withStyle(ChatFormatting.GREEN).append(Component.literal(bought).withStyle(ChatFormatting.GOLD)));
		Game.soundFor(who, SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
	}

	private String named(String key) {
		return GOODS.get(key).name.apply(look(war, who));
	}

	private List<Tab> tabs() {
		List<Tab> all = new ArrayList<>(List.of(Tab.values()));
		if (war.settings().bedExtras == Settings.Rotating.NONE) all.remove(Tab.ROTATING);
		return all;
	}

	/** Shift and a click: on the first page, or off it again. */
	private void favorite(String key) {
		List<String> mine = new ArrayList<>(quick());
		if (tab == Tab.QUICK) {
			mine.set(mine.indexOf(key), "");
			who.sendSystemMessage(Component.literal(named(key) + " was removed from your Quick Buy!").withStyle(ChatFormatting.YELLOW));
		} else if (mine.contains(key)) {
			who.sendSystemMessage(Component.literal(named(key) + " is already in your Quick Buy!").withStyle(ChatFormatting.YELLOW));
			return;
		} else {
			int free = mine.indexOf("");
			if (free < 0) {
				who.sendSystemMessage(Component.literal("Your Quick Buy is full! Shift-click an item there to remove it first.").withStyle(ChatFormatting.RED));
				return;
			}
			mine.set(free, key);
			who.sendSystemMessage(Component.literal(named(key) + " was added to your Quick Buy!").withStyle(ChatFormatting.GREEN));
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
		stack.set(DataComponents.TOOLTIP_DISPLAY, name.getString().isBlank() ? new TooltipDisplay(true, true, new java.util.LinkedHashSet<>()) : TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true).withHidden(DataComponents.UNBREAKABLE, true));
		return stack;
	}

	private static Component gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	/** Long sentences on more lines, so the box next to the mouse stays narrow. */
	private static List<Component> wrap(String text) {
		List<Component> lines = new ArrayList<>();
		if (text.isBlank()) return lines;
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() + word.length() > 40) {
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
	}

	private void drawItems() {
		List<Tab> tabs = tabs();
		for (Tab t : tabs) box.setItem(t.ordinal(), picture(new ItemStack(Play.item(t.icon)), Component.literal(t.label).withStyle(ChatFormatting.GREEN), t == tab ? List.of() : List.of(Component.literal("Click to view!").withStyle(ChatFormatting.YELLOW))));
		for (int i = 0; i < 9; i++) box.setItem(9 + i, picture(new ItemStack(Play.item(i == tab.ordinal() ? "green_stained_glass_pane" : "gray_stained_glass_pane")), Component.literal("\u2B06 ").withStyle(ChatFormatting.DARK_GRAY).append(Component.literal("Categories").withStyle(ChatFormatting.GRAY)), List.of(Component.literal("\u2B07 ").withStyle(ChatFormatting.DARK_GRAY).append(gray("Items")))));
		box.setItem(45, picture(new ItemStack(Items.COMPASS), Component.literal("Tracker Shop").withStyle(ChatFormatting.GREEN), List.of(gray("Your compass points at another team."), Component.empty(), Component.literal("Click to open!").withStyle(ChatFormatting.YELLOW))));
		box.setItem(53, picture(new ItemStack(Items.BLAZE_POWDER), Component.literal("Hotbar Manager").withStyle(ChatFormatting.GREEN), List.of(gray("Choose where things go in your hotbar."), Component.empty(), Component.literal("Click to open!").withStyle(ChatFormatting.YELLOW))));
		List<String> keys = tab == Tab.QUICK ? quick() : tab == Tab.ROTATING ? BedExtras.now(war.settings()).stream().map(BedExtras.Extra::key).toList() : GOODS.values().stream().filter(g -> g.tab == tab).map(Good::key).toList();
		Look l = look(war, who);
		for (int i = 0; i < Math.min(21, keys.size()); i++) {
			int slot = 19 + i / 7 * 9 + i % 7;
			if (keys.get(i).isEmpty()) {
				box.setItem(slot, picture(new ItemStack(Play.item("red_stained_glass_pane")), Component.literal("Empty slot!").withStyle(ChatFormatting.RED), wrap("Shift-click any item in the shop to add it here.")));
				continue;
			}
			Good g = GOODS.get(keys.get(i));
			at.put(slot, g.key);
			Coin coin = g.coin.apply(l);
			int price = l.price(g.price.apply(l)), have = Play.count(who, s -> s.is(coin.item()));
			String no = g.have.apply(l);
			List<Component> lines = new ArrayList<>();
			lines.add(gray("Cost: ").copy().append(Component.literal(coin.many(price)).withStyle(coin.color)));
			if (!g.about.isEmpty()) lines.add(Component.empty());
			lines.addAll(wrap(g.about));
			lines.add(Component.empty());
			lines.add(Component.literal(tab == Tab.QUICK ? "Shift-click to remove from Quick Buy" : "Shift-click to add to Quick Buy").withStyle(ChatFormatting.AQUA));
			lines.add(no != null ? Component.literal(no).withStyle(ChatFormatting.GREEN) : have < price ? Component.literal("You don't have enough " + coin.label + "!").withStyle(ChatFormatting.RED) : Component.literal("Click to purchase!").withStyle(ChatFormatting.YELLOW));
			ItemStack icon = picture(g.icon.apply(l), Component.literal(g.name.apply(l)).withStyle(no != null || have >= price ? ChatFormatting.GREEN : ChatFormatting.RED), lines);
			box.setItem(slot, icon);
		}
	}

	// Upgrades for the whole team

	private static final String[] ROMAN = {"I", "II", "III", "IV"};

	private int cost(String key) {
		Team t = war.team(who);
		return cost(key, switch (key) {
			case "sharp" -> t.sharp;
			case "armor" -> t.armor;
			case "haste" -> t.haste;
			case "forge" -> t.forge;
			case "boots" -> t.boots;
			case "pool" -> 0;
			default -> t.traps.size();
		});
	}

	/** What one step of an upgrade costs, or the next trap when there are so many already. */
	private int cost(String key, int step) {
		boolean big = war.perTeam() >= 3;
		int[] each = switch (key) {
			case "sharp" -> big ? new int[] {8, 32} : new int[] {4, 16};
			case "armor" -> big ? new int[] {5, 10, 20, 30} : new int[] {2, 4, 8, 16};
			case "haste" -> big ? new int[] {4, 6} : new int[] {2, 4};
			case "forge" -> big ? new int[] {4, 8, 12, 16} : new int[] {2, 4, 6, 8};
			case "pool" -> new int[] {big ? 3 : 1};
			case "boots" -> big ? new int[] {2, 4} : new int[] {1, 2};
			case "trap:ILLUSION" -> big ? new int[] {6, 12, 24} : new int[] {3, 6, 12};
			default -> new int[] {1, 2, 4};
		};
		return look(war, who).price(each[Math.clamp(step, 0, each.length - 1)]);
	}

	private String full(String key) {
		Team t = war.team(who);
		return switch (key) {
			case "sharp" -> t.sharp > (BedExtras.sharper(war.settings()) ? 1 : 0);
			case "armor" -> t.armor >= 4;
			case "haste" -> t.haste >= 2;
			case "forge" -> t.forge >= 4;
			case "pool" -> t.pool;
			case "boots" -> t.boots >= 2;
			case "trap:ILLUSION" -> t.illusion || t.traps.size() >= 3;
			default -> t.traps.size() >= 3;
		} ? key.startsWith("trap") ? "Your trap queue is full!" : "UNLOCKED" : null;
	}

	/** Buys something for the team. Gives back why not, or null. */
	String upgrade(String key) {
		if (key.equals("bed")) return war.rules.buyBed(who);
		String no = full(key);
		if (no != null) return no;
		no = war.pay(who, Coin.DIAMOND, cost(key));
		if (no != null) return no;
		Team t = war.team(who);
		String name = switch (key) {
			case "sharp" -> {
				t.sharp++;
				yield t.sharp > 1 ? "Sharpened Swords II" : "Sharpened Swords";
			}
			case "armor" -> "Reinforced Armor " + ROMAN[t.armor++];
			case "haste" -> "Maniac Miner " + ROMAN[t.haste++];
			case "forge" -> FORGE[t.forge++];
			case "boots" -> "Cushioned Boots " + ROMAN[t.boots++];
			case "pool" -> {
				t.pool = true;
				yield "Heal Pool";
			}
			default -> {
				Trap trap = Trap.valueOf(key.substring(5));
				t.traps.add(trap);
				t.illusion |= trap == Trap.ILLUSION;
				yield trap.label;
			}
		};
		war.tellTeam(t, Component.literal(who.getPlainTextName()).withStyle(t.color()).append(Component.literal(" purchased ").withStyle(ChatFormatting.GREEN)).append(Component.literal(name).withStyle(ChatFormatting.GOLD)));
		return null;
	}

	private static final String[] FORGE = {"Iron Forge", "Golden Forge", "Emerald Forge", "Molten Forge"};

	private void drawUpgrades() {
		Team t = war.team(who);
		if (war.settings().bedRebuy) {
			int have = Play.count(who, s -> s.is(Coin.EMERALD.item()));
			boolean may = war.rules.mayBuy(t), rich = have >= BedRules.BED;
			at.put(4, "bed");
			box.setItem(4, picture(new ItemStack(Play.item(color(look(war, who)) + "_bed")), Component.literal("New Bed").withStyle(may && rich ? ChatFormatting.GREEN : ChatFormatting.RED), List.of(gray("You respawn again. Once a game."), Component.empty(),
				gray("Cost: ").copy().append(Component.literal(Coin.EMERALD.many(BedRules.BED)).withStyle(ChatFormatting.DARK_GREEN)), Component.empty(),
				Component.literal(t.bed ? "Your bed is still there!" : !may ? "Not any more!" : rich ? "Click to purchase!" : "You don't have enough Emeralds!").withStyle(may && rich ? ChatFormatting.YELLOW : ChatFormatting.RED))));
		}
		if (!war.settings().bedUpgrades) return;
		boolean more = BedExtras.sharper(war.settings());
		offer(10, "sharp", new ItemStack(Items.IRON_SWORD), t.sharp > 0 && more ? "Sharpened Swords II" : "Sharpened Swords", "Sharpness on all swords and axes of your team.", more ? 2 : 1, t.sharp, more ? new String[] {"Sharpness I", "Sharpness II"} : null);
		offer(11, "armor", new ItemStack(Items.IRON_CHESTPLATE), "Reinforced Armor " + ROMAN[Math.min(3, t.armor)], "Protection on all armor of your team.", 4, t.armor, new String[] {"Protection I", "Protection II", "Protection III", "Protection IV"});
		offer(12, "haste", new ItemStack(Items.GOLDEN_PICKAXE), "Maniac Miner " + ROMAN[Math.min(1, t.haste)], "Haste for everyone on your team.", 2, t.haste, new String[] {"Haste I", "Haste II"});
		offer(19, "forge", new ItemStack(Items.FURNACE), FORGE[Math.min(3, t.forge)], "More resources on your island.", 4, t.forge, new String[] {"+50% Resources", "+100% Resources", "Spawn emeralds", "+200% Resources"});
		offer(20, "pool", new ItemStack(Items.BEACON), "Heal Pool", "Regeneration around your base.", 1, t.pool ? 1 : 0, null);
		offer(21, "boots", new ItemStack(Items.DIAMOND_BOOTS), "Cushioned Boots " + ROMAN[Math.min(1, t.boots)], "Feather Falling on all boots of your team.", 2, t.boots, new String[] {"Feather Falling I", "Feather Falling II"});
		int slot = 14;
		for (Trap trap : Trap.values()) {
			if (trap == Trap.ILLUSION && !BedExtras.illusion(war.settings())) continue;
			offer(slot, "trap:" + trap.name(), new ItemStack(Play.item(trap.icon)), trap.label, trap.about, 0, 0, null);
			slot += slot == 16 ? 7 : 1;
		}
		for (int i = 0; i < 9; i++) box.setItem(27 + i, picture(new ItemStack(Play.item("gray_stained_glass_pane")), Component.literal("\u2B06 ").withStyle(ChatFormatting.DARK_GRAY).append(Component.literal("Purchasable").withStyle(ChatFormatting.GRAY)), List.of(Component.literal("\u2B07 ").withStyle(ChatFormatting.DARK_GRAY).append(gray("Traps Queue")))));
		for (int i = 0; i < 3; i++) {
			Trap trap = i < t.traps.size() ? t.traps.get(i) : null;
			ItemStack stack = trap == null ? new ItemStack(Play.item("light_gray_stained_glass"), i + 1) : new ItemStack(Play.item(trap.icon), i + 1);
			box.setItem(39 + i, picture(stack, Component.literal("Trap #" + (i + 1) + ": " + (trap == null ? "No Trap!" : trap.label)).withStyle(trap == null ? ChatFormatting.RED : ChatFormatting.GREEN), wrap(trap == null ? "The next enemy to walk into your base will trigger this trap." : trap.about)));
		}
	}

	private void offer(int slot, String key, ItemStack icon, String name, String about, int steps, int now, String[] each) {
		at.put(slot, key);
		int price = cost(key), have = Play.count(who, s -> s.is(Coin.DIAMOND.item()));
		String no = full(key);
		List<Component> lines = new ArrayList<>(wrap(about));
		lines.add(Component.empty());
		if (each != null) {
			for (int i = 0; i < steps; i++) lines.add(Component.literal("Tier " + (i + 1) + ": " + each[i] + ", ").withStyle(i < now ? ChatFormatting.GREEN : ChatFormatting.GRAY).append(Component.literal(Coin.DIAMOND.many(cost(key, i))).withStyle(ChatFormatting.AQUA)));
		} else lines.add(gray("Cost: ").copy().append(Component.literal(Coin.DIAMOND.many(price)).withStyle(ChatFormatting.AQUA)));
		lines.add(Component.empty());
		lines.add(no != null ? Component.literal(no).withStyle(ChatFormatting.GREEN) : have < price ? Component.literal("You don't have enough Diamonds!").withStyle(ChatFormatting.RED) : Component.literal("Click to purchase!").withStyle(ChatFormatting.YELLOW));
		ItemStack shown = picture(icon, Component.literal(name).withStyle(no != null || have >= price ? ChatFormatting.GREEN : ChatFormatting.RED), lines);
		if (now > 0) shown.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		box.setItem(slot, shown);
	}
}
