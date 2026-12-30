package dev.matchpoint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseCooldown;

/**
 * A page of pictures to click, made of a chest, so it works for everyone without anything installed. A click changes
 * something right away and the page shows it at once, just like the panel does.
 *
 * It moves too: a new page grows out of the click that opened it, a click flashes, and a light runs along the glass while
 * a round is on. All of it is made of what every Minecraft can already show.
 */
final class Chest extends ChestMenu {
	static final int SLOTS = 54;

	/** What a click does. */
	interface Click {
		void on(boolean right, boolean shift);
	}

	/** How far a page grows in one step, in places. A whole page takes about a quarter of a second. */
	private static final double SPEED = 2.3;
	/** When this many pictures change at once it's a different page, and it grows. */
	private static final int MANY = 14;

	/** What's on the screen. */
	private final SimpleContainer box;
	/** What belongs there now. While a page grows, the screen isn't that far everywhere. */
	private final ItemStack[] wanted = new ItemStack[SLOTS];
	private final Map<Integer, Click> clicks = new HashMap<>();
	/** Where the last click was, and how far the page has grown from there. Below 0 nothing moves. */
	private int from = 22;
	private double grown = -1;
	/** The row of glass a light runs along, or -1. */
	private int lit = -1;
	private int light;
	private Consumer<Chest> page;
	private String title;
	private final ServerPlayer who;

	private Chest(int id, Inventory bag, SimpleContainer box, ServerPlayer who, String title, Consumer<Chest> page) {
		super(MenuType.GENERIC_9x6, id, bag, box, 6);
		this.title = title;
		this.box = box;
		this.who = who;
		this.page = page;
		grow();
		draw();
	}

	/** Shows a page. It's drawn again after every click, and every half second for whatever changes by itself. */
	static void open(ServerPlayer p, String title, Consumer<Chest> page) {
		if (p.containerMenu instanceof Chest open) open.turn(title, page);
		else p.openMenu(new SimpleMenuProvider((id, bag, player) -> new Chest(id, bag, new SimpleContainer(SLOTS), p, title, page), Component.literal(title)));
	}

	/**
	 * From one page to the next. It stays the same chest: closing it and opening another would put the mouse back in
	 * the middle of the screen every time.
	 */
	private void turn(String title, Consumer<Chest> page) {
		this.page = page;
		if (!title.equals(this.title)) {
			this.title = title;
			who.connection.send(new ClientboundOpenScreenPacket(containerId, MenuType.GENERIC_9x6, Component.literal(title)));
		}
		grow();
		draw();
		sendAllDataToRemote();
	}

	/** Whether a page with this title is open. */
	static boolean titled(ServerPlayer p, String title) {
		return p.containerMenu instanceof Chest open && open.title.equals(title);
	}

	/** Whether they still have this very page open. */
	static boolean shows(ServerPlayer p, Consumer<Chest> page) {
		return page != null && p.containerMenu instanceof Chest open && open.page == page;
	}

	/** Shows what changed right away, when they have this page open. */
	static void redraw(ServerPlayer p, Consumer<Chest> page) {
		if (!shows(p, page)) return;
		((Chest) p.containerMenu).draw();
		p.containerMenu.broadcastChanges();
	}

	void draw() {
		fill();
		show();
	}

	private void fill() {
		clicks.clear();
		lit = -1;
		Arrays.fill(wanted, ItemStack.EMPTY);
		page.accept(this);
	}

	/** What belongs in a place, also when the page hasn't grown that far yet. */
	ItemStack at(int slot) {
		return wanted[slot];
	}

	/** From here on the page grows out of the last click. */
	private void grow() {
		grown = Matchpoint.game() == null || Matchpoint.game().prefs.on(who.getUUID(), Prefs.Pref.MOTION) ? 0.9 : -1;
	}

	/** Puts on the screen what belongs there, as far as the page has grown, with a thin edge of glass around that. */
	private void show() {
		for (int i = 0; i < SLOTS; i++) {
			double far = grown < 0 ? -1 : Math.hypot((i / 9 - from / 9) * 1.3, i % 9 - from % 9) - grown;
			if (far < 0) set(i, wanted[i]);
			else if (far < 1.4 && (box.getItem(i).isEmpty() && wanted[i].isEmpty() || !ItemStack.matches(box.getItem(i), wanted[i]))) set(i, glass("light_blue"));
			else if (far < 1.4) set(i, wanted[i]);
		}
	}

	private void set(int slot, ItemStack picture) {
		if (!ItemStack.matches(box.getItem(slot), picture)) box.setItem(slot, picture);
	}

	/** Twenty times a second, for whatever moves. */
	private void step(int now) {
		if (now % 10 == 0) draw();
		if (grown >= 0) {
			grown += SPEED;
			show();
			if (grown > 13) grown = -1;
		} else if (lit >= 0 && now % 2 == 0) {
			light = (light + 1) % 24;
			for (int i = 0; i < 9; i++) {
				int slot = lit * 9 + i;
				if (blank(wanted[slot])) set(slot, i == light ? glass("white") : wanted[slot]);
			}
		}
	}

	private static boolean blank(ItemStack picture) {
		return !picture.isEmpty() && picture.getHoverName().getString().isBlank();
	}

	/** Puts a picture somewhere, and says what a click on it does. */
	void put(int slot, ItemStack picture, Click click) {
		wanted[slot] = picture;
		if (click == null) return;
		clicks.put(slot, click);
		// Every place has a cooldown of its own. A click starts it, and the game draws that as a flash that drains away.
		if (!picture.isEmpty()) picture.set(DataComponents.USE_COOLDOWN, new UseCooldown(1, Optional.of(flash(slot))));
	}

	private static Identifier flash(int slot) {
		return Matchpoint.id("menu_" + slot);
	}

	void put(int slot, ItemStack picture, Runnable click) {
		put(slot, picture, click == null ? null : (right, shift) -> click.run());
	}

	/** A line of glass, to keep things apart. It says nothing when the mouse is on it. */
	void line(int row, String color) {
		for (int i = 0; i < 9; i++) if (wanted[row * 9 + i].isEmpty()) pane(row * 9 + i, color);
	}

	/** The same with a light that runs along it, for when something's going on. */
	void live(int row, String color) {
		line(row, color);
		if (Matchpoint.game().prefs.on(who.getUUID(), Prefs.Pref.MOTION)) lit = row;
	}

	/** One piece of glass that says nothing. */
	void pane(int slot, String color) {
		put(slot, glass(color), (Click) null);
	}

	private static ItemStack glass(String color) {
		ItemStack glass = picture(color + "_stained_glass_pane", Component.literal(" "), List.of());
		glass.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, true, new java.util.LinkedHashSet<>()));
		return glass;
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
		if (slot >= 0 && slot < SLOTS && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
			Click click = clicks.get(slot);
			if (click != null) {
				from = slot;
				Game.soundFor(who, SoundEvents.UI_BUTTON_CLICK.value(), 1);
				if (Matchpoint.game().prefs.on(who.getUUID(), Prefs.Pref.MOTION)) who.connection.send(new ClientboundCooldownPacket(flash(slot), 6));
				ItemStack[] before = wanted.clone();
				click.on(button == 1, input == ContainerInput.QUICK_MOVE);
				if (who.containerMenu == this) {
					fill();
					int changed = 0;
					for (int i = 0; i < SLOTS; i++) if (!ItemStack.matches(before[i], wanted[i])) changed++;
					if (changed > MANY && grown < 0) grow();
					show();
				}
			}
		}
		if (who.containerMenu != this) return;
		setCarried(ItemStack.EMPTY);
		sendAllDataToRemote();
	}

	/** Every page someone has open shows what's going on now. */
	static void tick(net.minecraft.server.MinecraftServer server) {
		int now = server.getTickCount();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p.containerMenu instanceof Chest chest) chest.step(now);
	}

	// Pictures

	static ItemStack picture(String item, Component name, List<Component> lines) {
		return picture(new ItemStack(Play.item(item)), name, lines);
	}

	static ItemStack picture(ItemStack stack, Component name, List<Component> lines) {
		stack.set(DataComponents.CUSTOM_NAME, Component.empty().append(name).withStyle(s -> s.withItalic(false)));
		stack.set(DataComponents.LORE, new ItemLore(lines.stream().map(l -> (Component) Component.empty().append(l).withStyle(s -> s.withItalic(false))).toList()));
		stack.set(DataComponents.TOOLTIP_DISPLAY, quiet());
		return stack;
	}

	/** What the game itself would say about the item in the picture. It's only a picture, so none of it matters. */
	private static TooltipDisplay quiet() {
		TooltipDisplay display = TooltipDisplay.DEFAULT;
		for (var part : List.of(DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.UNBREAKABLE, DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS, DataComponents.POTION_CONTENTS, DataComponents.FIREWORKS, DataComponents.JUKEBOX_PLAYABLE)) display = display.withHidden(part, true);
		return display;
	}

	static ItemStack shining(ItemStack stack) {
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	static Component text(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color);
	}

	/** The few words a picture gets when its name could be taken the wrong way. Nothing for null. */
	static List<Component> hint(String text) {
		return text == null || text.isBlank() ? List.of() : List.of(text(text, ChatFormatting.GRAY));
	}

	/** Long sentences on more lines, so the box next to the mouse stays narrow. */
	static List<Component> wrap(String text, ChatFormatting color) {
		List<Component> lines = new ArrayList<>();
		if (text == null || text.isBlank()) return lines;
		for (String part : text.split("\n")) {
			StringBuilder line = new StringBuilder();
			for (String word : part.split(" ")) {
				if (line.length() + word.length() > 36) {
					lines.add(text(line.toString().strip(), color));
					line.setLength(0);
				}
				line.append(word).append(' ');
			}
			lines.add(text(line.toString().strip(), color));
		}
		return lines;
	}
}
