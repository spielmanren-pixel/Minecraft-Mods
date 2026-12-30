package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.ItemGroups;
import dev.matchpoint.Kits;
import dev.matchpoint.Loadout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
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
	private Field find;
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
		return 640;
	}

	@Override
	void fill() {
		List<Loadout> all = from.all();
		current = from.find(editing());
		if (current == null && !all.isEmpty()) current = all.getFirst();
		edit(current == null ? "" : current.id);
		Loadout open = current;
		view = new LoadoutView(from, current);
		view.onEnchant = this::enchant;

		// All of them in a row, and one more place for the next.
		int fit = (LoadoutView.wide() - TILE) / (TILE + 2), at = all.indexOf(current), first = Math.clamp(at - fit / 2, 0, Math.max(0, all.size() - fit));
		for (int i = 0; i < Math.min(fit, all.size()); i++) addRenderableWidget(new Tile(left + i * (TILE + 2), top, all.get(first + i)));
		addRenderableWidget(new Plus(left + Math.min(fit, all.size()) * (TILE + 2), top));

		Field name = addRenderableWidget(new Field(left, top + 24, LoadoutView.wide() - 48, 20, "Name", current == null ? "Empty" : "Name", Glyph.PENCIL));
		name.setMaxLength(24);
		name.setValue(current == null ? "" : current.name);
		name.setEditable(current != null);
		name.setResponder(text -> {
			if (open == null || text.isBlank()) return;
			open.name = text.trim();
			from.save();
		});
		addRenderableWidget(new Still.Words(left + LoadoutView.wide() - 42, top + 24, 42, 20, Component.literal(current == null ? "" : at + 1 + " of " + all.size()), Look.QUIET).type(Type.SMALL));

		view.setX(left);
		view.setY(top + 47);
		addRenderableWidget(view);
		int y = top + 47 + LoadoutView.high() + 3;
		if (view.isEmpty()) empty(y);
		else under(y);

		int x = left + LoadoutView.wide() + 10, w = room - LoadoutView.wide() - 10;
		find = addRenderableWidget(new Field(x, top, w, 20, "Search", "Search items", "spyglass"));
		grid = new ItemGrid(w, tall - 47, panel.creativeItems()) {
			@Override
			int color(ItemStack stack) {
				return 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				return Look.about(stack);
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
		int shown = Math.min(groups.size(), w / 22 - 1);
		for (int i = -1; i < shown; i++) addRenderableWidget(new Tab(x + (i + 1) * 22, top + 24, i, i < 0 ? null : groups.get(i)));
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
		grid.jump(scrolled);

		int each = Math.min(80, (wide - 24) / 5 - 5);
		bar("Done", 0, each, null, b -> onClose());
		Flat away = bar("Delete", 1, each, null, b -> {
			int next = from.all().indexOf(open);
			from.delete(open);
			gone(open);
			edit(from.all().isEmpty() ? "" : from.all().get(Math.clamp(next, 0, from.all().size() - 1)).id);
			again();
		});
		away.active = current != null;
		undo = bar("Undo", 2, each, null, b -> undo());
		enchant = bar("Enchant...", 3, each, "Click an item above first", b -> enchant(view.selected()));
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
	void step() {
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
		return addRenderableWidget(Flat.builder(Component.literal(label), b -> does.run()).bounds(x, y, width, 20).tip(help).build());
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
		if (scrollY != 0 && all.size() > 1 && x >= left && x < left + LoadoutView.wide() && y >= top && y < top + TILE) {
			open(all.get(Math.floorMod(all.indexOf(current) + (scrollY > 0 ? -1 : 1), all.size())));
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	/** One of them in the row. */
	private final class Tile extends Piece {
		private final Loadout of;
		private final ItemStack face;
		private final Motion.Glide lit;

		Tile(int x, int y, Loadout of) {
			super(TILE, TILE, Component.literal(of.name));
			this.of = of;
			face = Kits.face(of.read(minecraft.level.registryAccess()));
			lit = Motion.kept("kit " + of.id, 0.15);
			setX(x);
			setY(y);
			tip(of.name);
		}

		@Override
		void press(int button) {
			if (of != current) open(of);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float on = lit.to(of == current ? 1 : 0);
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.mix(Look.CARD, Look.accent(), 0.35f), on));
			if (on + over > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(on > 0 ? Look.accent() : Look.EDGE_OVER, Math.max(on, over * 0.7f)));
			Look.item(g, face, getX() + 2.5f, getY() + 2.5f, 1);
		}
	}

	/** Room for the next one. */
	private final class Plus extends Piece {
		Plus(int x, int y) {
			super(TILE, TILE, Component.literal("New"));
			setX(x);
			setY(y);
			tip("Right-click to copy this one");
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
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.fade(Look.CARD, 0x90), Look.mix(Look.CARD, Look.GOOD, 0.25f), over));
			Type.icon(g, Glyph.PLUS, getX() + width / 2f, getY() + height / 2f, Look.mix(Look.QUIET, Look.GOOD, over));
		}
	}

	/** Shows only one kind of thing on the right. */
	private final class Tab extends Piece {
		private final int index;
		private final ItemStack icon;

		Tab(int x, int y, int index, ItemGroups.Group of) {
			super(21, 20, Component.literal(of == null ? "Everything" : of.name()));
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
			if (on || over > 0) Draw.round(g, getX(), getY(), width, height, Look.ROUND, on ? Look.mix(Look.CARD, Look.accent(), 0.35f) : Look.fade(Look.EDGE_OVER, over * 0.4f));
			Look.item(g, icon, getX() + 2.5f, getY() + 2, 1);
		}
	}
}
