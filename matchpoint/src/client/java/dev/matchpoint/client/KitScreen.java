package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Kits;
import dev.matchpoint.Loadout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A page to put sets of items together: all of them in a row at the top, the open one under it like an inventory, and
 * everything there is to put in on the right.
 */
abstract class KitScreen extends Sheet {
	private static final int TILE = 21;

	final MatchpointScreen panel;
	final Loadouts from;
	/** The one that's open, or null when there are none. */
	Loadout current;
	LoadoutView view;
	private ItemGrid grid;
	private EditBox find;
	private String searched = "";
	private int group = -1;
	private double scrolled;
	private Flat undo, enchant;

	KitScreen(MatchpointScreen panel, String title, Loadouts from) {
		super(panel, title);
		this.panel = panel;
		this.from = from;
	}

	/** Which one is open, also when the page comes back later. */
	abstract String editing();

	abstract void edit(String id);

	/** What's under the inventory, for one with something in it. */
	abstract void under(int y);

	/** The same while there's nothing in it. */
	abstract void empty(int y);

	/** The last button at the bottom, which isn't the same on every page like this. */
	abstract void extra(int at, int width);

	/** How high enchantments go. */
	abstract List<Integer> levels();

	@Override
	int most() {
		return 600;
	}

	@Override
	void build() {
		List<Loadout> all = from.all();
		current = from.find(editing());
		if (current == null && !all.isEmpty()) current = all.getFirst();
		edit(current == null ? "" : current.id);
		Loadout open = current;
		view = new LoadoutView(from, current);
		view.onEnchant = this::enchant;

		// All of them in a row, and one more place for the next.
		int fit = (LoadoutView.WIDTH - TILE) / (TILE + 2), at = all.indexOf(current), first = Math.clamp(at - fit / 2, 0, Math.max(0, all.size() - fit));
		for (int i = 0; i < Math.min(fit, all.size()); i++) addRenderableWidget(new Tile(left + i * (TILE + 2), top, all.get(first + i)));
		addRenderableWidget(new Plus(left + Math.min(fit, all.size()) * (TILE + 2), top));

		EditBox name = addRenderableWidget(new EditBox(font, left, top + 24, LoadoutView.WIDTH - 48, 20, Component.literal("Name")));
		name.setMaxLength(24);
		name.setHint(Component.literal(current == null ? "Nothing here yet" : "Name").withStyle(EditBox.SEARCH_HINT_STYLE));
		name.setValue(current == null ? "" : current.name);
		name.setEditable(current != null);
		name.setTooltip(MatchpointScreen.tooltip(current == null ? null : "Click to rename it."));
		name.setResponder(text -> {
			if (open == null || text.isBlank()) return;
			open.name = text.trim();
			from.save();
		});
		addRenderableWidget(new Still.Words(left + LoadoutView.WIDTH - 42, top + 24, 42, 20, Component.literal(current == null ? "" : at + 1 + " of " + all.size()), Look.QUIET));

		view.setX(left);
		view.setY(top + 47);
		addRenderableWidget(view);
		int y = top + 47 + LoadoutView.HEIGHT + 3;
		if (view.isEmpty()) empty(y);
		else under(y);

		int x = left + LoadoutView.WIDTH + 8, w = room - LoadoutView.WIDTH - 8;
		find = addRenderableWidget(new EditBox(font, x, top, w, 20, Component.literal("Search")));
		find.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		grid = new ItemGrid(w, tall - 47, panel.creativeItems()) {
			@Override
			int color(ItemStack stack) {
				return 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
				lines.add(Component.literal("Click to add").withStyle(ChatFormatting.GRAY));
				return lines;
			}

			@Override
			void clicked(ItemStack stack) {
				if (current == null) open(from.create());
				boolean empty = view.isEmpty();
				view.add(stack);
				// What there is to do with it only makes sense now.
				if (empty) again();
			}
		};
		// One kind of thing at a time, as many as there's room for.
		List<ItemGroups.Group> groups = ItemGroups.ALL.stream().filter(g -> !g.icon().equals("command_block") && !g.icon().equals("netherite_ingot")).toList();
		int shown = Math.min(groups.size(), w / 20 - 1);
		for (int i = -1; i < shown; i++) addRenderableWidget(new Tab(x + (i + 1) * 20, top + 24, i, i < 0 ? null : groups.get(i)));
		if (group >= shown) group = -1;
		grid.setX(x);
		grid.setY(top + 47);
		addRenderableWidget(grid);
		Runnable filter = () -> grid.filter(searched, id -> group < 0 || groups.get(group).contains().test(item(id)));
		find.setValue(searched);
		find.setResponder(text -> {
			searched = text;
			filter.run();
		});
		filter.run();
		grid.setScrollAmount(scrolled);

		int each = Math.min(76, (wide - 12) / 5 - 4);
		bar("Done", 0, each, null, b -> onClose());
		Flat away = bar("Throw away", 1, each, "Undo brings it back.", b -> {
			int next = from.all().indexOf(open);
			from.delete(open);
			gone(open);
			edit(from.all().isEmpty() ? "" : from.all().get(Math.clamp(next, 0, from.all().size() - 1)).id);
			again();
		});
		away.active = current != null;
		undo = bar("Undo", 2, each, "Takes back the last change to any of these. Ctrl+Z does it too.", b -> undo());
		enchant = bar("Enchant...", 3, each, "Click an item above first, or double-click it.", b -> enchant(view.selected()));
		extra(4, each);
		look();
	}

	private static Item item(String id) {
		return Look.picture(id).getItem();
	}

	/** Something else may still point at the one that's gone. */
	void gone(Loadout loadout) {
	}

	private void look() {
		undo.active = from.canUndo();
		enchant.active = view.selected() >= 0 && EnchantScreen.fits(view.get(view.selected()));
	}

	@Override
	public void tick() {
		super.tick();
		look();
	}

	/** Builds the page once more, with the list on the right where it was. */
	void again() {
		scrolled = grid == null ? 0 : grid.scrollAmount();
		rebuildWidgets();
	}

	void open(Loadout loadout) {
		edit(loadout.id);
		again();
	}

	private void undo() {
		if (from.undo()) again();
	}

	private void enchant(int slot) {
		if (slot < 0 || !EnchantScreen.fits(view.get(slot))) return;
		minecraft.gui.setScreen(new EnchantScreen(this, view, slot, levels()));
	}

	/** Fills the open one, or a new one when there's none yet. */
	void fill(List<ItemStack> items, String name) {
		if (current == null) current = from.create();
		edit(current.id);
		if (name != null) current.name = from.freeName(name);
		current.write(items, minecraft.level.registryAccess());
		from.save();
		again();
	}

	List<ItemStack> mine() {
		List<ItemStack> mine = new ArrayList<>();
		for (int i = 0; i < Loadout.SLOTS; i++) mine.add(minecraft.player.getInventory().getItem(i).copy());
		return mine;
	}

	Flat put(String label, String help, int x, int y, int width, Runnable does) {
		return addRenderableWidget(Flat.builder(Component.literal(label), b -> does.run()).bounds(x, y, width, 20).tooltip(MatchpointScreen.tooltip(help)).build());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (getFocused() instanceof EditBox) return super.keyPressed(event);
		boolean control = minecraft.hasControlDown();
		int key = event.key();
		if (control && key == InputConstants.KEY_Z) {
			undo();
			return true;
		}
		if (control && key == InputConstants.KEY_C && current != null) {
			minecraft.keyboardHandler.setClipboard(Setups.text(current));
			return true;
		}
		if (control && key == InputConstants.KEY_V) {
			Loadout pasted = Setups.loadout(minecraft.keyboardHandler.getClipboard());
			if (pasted == null) return true;
			pasted.name = from.freeName(pasted.name);
			from.all().add(pasted);
			from.save();
			open(pasted);
			return true;
		}
		// Like in an inventory: a number puts what's under the mouse there.
		if (!control && key >= InputConstants.KEY_1 && key <= InputConstants.KEY_9 && view.toHotbar(key - InputConstants.KEY_1)) return true;
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		List<Loadout> all = from.all();
		if (scrollY != 0 && all.size() > 1 && x >= left && x < left + LoadoutView.WIDTH && y >= top && y < top + TILE) {
			open(all.get(Math.floorMod(all.indexOf(current) + (scrollY > 0 ? -1 : 1), all.size())));
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	/** One of them in the row. */
	private final class Tile extends Piece {
		private final Loadout of;
		private final ItemStack face;

		Tile(int x, int y, Loadout of) {
			super(TILE, TILE, Component.literal(of.name));
			this.of = of;
			face = Kits.face(of.read(minecraft.level.registryAccess()));
			setX(x);
			setY(y);
			tip(of.name + "\n" + GearScreen.contents(of));
		}

		@Override
		void press(int button) {
			if (of != current) open(of);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean on = of == current;
			Look.box(g, getX(), getY(), width, height, on ? Look.mix(Look.CARD, Look.ACCENT, 0.25f) : Look.mix(Look.CARD, Look.CARD_OVER, over), on ? Look.ACCENT : Look.mix(Look.EDGE, Look.EDGE_OVER, over));
			g.fakeItem(face, getX() + 3, getY() + 3);
		}
	}

	/** Room for the next one. */
	private final class Plus extends Piece {
		Plus(int x, int y) {
			super(TILE, TILE, Component.literal("New"));
			setX(x);
			setY(y);
			tip("Make another one. Right-click: a copy of this one.\n\nCtrl+C copies this one as text for a friend, and Ctrl+V adds one you copied.");
		}

		@Override
		boolean takes(int button) {
			return button == LEFT || button == RIGHT && current != null;
		}

		@Override
		void press(int button) {
			Loadout made = button == RIGHT ? from.copy(current) : from.create();
			open(made);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Look.box(g, getX(), getY(), width, height, Look.fade(Look.CARD, 0x90), Look.mix(Look.EDGE, Look.GOOD, over));
			int x = getX() + width / 2, y = getY() + height / 2, color = Look.mix(Look.QUIET, Look.GOOD, over);
			g.fill(x - 4, y, x + 5, y + 1, color);
			g.fill(x, y - 4, x + 1, y + 5, color);
		}
	}

	/** Shows only one kind of thing on the right. */
	private final class Tab extends Piece {
		private final int index;
		private final ItemStack icon;

		Tab(int x, int y, int index, ItemGroups.Group of) {
			super(19, 20, Component.literal(of == null ? "Everything" : of.name()));
			this.index = index;
			icon = Look.picture(of == null ? "compass" : of.icon());
			setX(x);
			setY(y);
			tip(of == null ? "Everything" : of.name());
		}

		@Override
		void press(int button) {
			group = group == index ? -1 : index;
			scrolled = 0;
			rebuildWidgets();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean on = group == index;
			if (on || over > 0) g.fill(getX(), getY(), getRight(), getBottom(), Look.fade(on ? Look.ACCENT : Look.EDGE_OVER, on ? 0x40 : Math.round(over * 0x50)));
			g.fakeItem(icon, getX() + 1, getY() + 2);
			if (on) g.fill(getX(), getBottom() - 1, getRight(), getBottom(), Look.ACCENT);
		}
	}
}
