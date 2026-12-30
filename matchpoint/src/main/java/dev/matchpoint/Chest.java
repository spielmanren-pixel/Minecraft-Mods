package dev.matchpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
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

/**
 * A page of pictures to click, made of a chest, so it works for everyone without anything installed. A click changes
 * something right away and the page shows it at once, just like the panel does.
 */
final class Chest extends ChestMenu {
	static final int SLOTS = 54;

	/** What a click does. */
	interface Click {
		void on(boolean right, boolean shift);
	}

	private final SimpleContainer box;
	private final Map<Integer, Click> clicks = new HashMap<>();
	private Consumer<Chest> page;
	private String title;
	private final ServerPlayer who;

	private Chest(int id, Inventory bag, SimpleContainer box, ServerPlayer who, String title, Consumer<Chest> page) {
		super(MenuType.GENERIC_9x6, id, bag, box, 6);
		this.title = title;
		this.box = box;
		this.who = who;
		this.page = page;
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
		clicks.clear();
		box.clearContent();
		page.accept(this);
	}

	/** Puts a picture somewhere, and says what a click on it does. */
	void put(int slot, ItemStack picture, Click click) {
		box.setItem(slot, picture);
		if (click != null) clicks.put(slot, click);
	}

	void put(int slot, ItemStack picture, Runnable click) {
		put(slot, picture, click == null ? null : (right, shift) -> click.run());
	}

	/** A line of glass, to keep things apart. It says nothing when the mouse is on it. */
	void line(int row, String color) {
		for (int i = 0; i < 9; i++) if (box.getItem(row * 9 + i).isEmpty()) pane(row * 9 + i, color);
	}

	/** One piece of glass that says nothing. */
	void pane(int slot, String color) {
		ItemStack glass = picture(color + "_stained_glass_pane", Component.literal(" "), List.of());
		glass.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, true, new java.util.LinkedHashSet<>()));
		put(slot, glass, (Click) null);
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
				Game.soundFor(who, SoundEvents.UI_BUTTON_CLICK.value(), 1);
				click.on(button == 1, input == ContainerInput.QUICK_MOVE);
				if (who.containerMenu == this) draw();
			}
		}
		if (who.containerMenu != this) return;
		setCarried(ItemStack.EMPTY);
		sendAllDataToRemote();
	}

	/** Every page someone has open shows what's going on now. */
	static void tick(net.minecraft.server.MinecraftServer server) {
		if (server.getTickCount() % 10 != 0) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p.containerMenu instanceof Chest chest) chest.draw();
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
