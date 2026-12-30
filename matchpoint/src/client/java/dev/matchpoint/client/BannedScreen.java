package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import dev.matchpoint.Settings;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What players can't take, or the only things they can: whole kinds on the left, every single item on the right. */
final class BannedScreen extends Sheet {
	private final MatchpointScreen panel;
	private String typed = "";
	private boolean selectedOnly;
	private ItemGrid grid;
	private Flat selected;

	BannedScreen(MatchpointScreen panel) {
		super(panel, "What players can take");
		this.panel = panel;
	}

	private static Settings s() {
		return MatchpointClient.settings();
	}

	@Override
	int most() {
		return 600;
	}

	@Override
	String about() {
		return s().listMode == Settings.ListMode.BAN ? "Players can take anything except the marked items." : "Players can only take the marked items.";
	}

	@Override
	void fill() {
		boolean ban = s().listMode == Settings.ListMode.BAN;
		addRenderableWidget(Flat.builder(Component.literal(ban ? "Ban these" : "Only allow these"), b -> switchList(ban ? Settings.ListMode.ONLY_ALLOW : Settings.ListMode.BAN)).bounds(left, top, 112, 20)
			.icon(ban ? Glyph.BAN : Glyph.CHECK).tone(ban ? Look.BAD : Look.GOOD).tip("Click to switch").build());
		Field search = addRenderableWidget(new Field(left + 117, top, room - 117 - 89, 20, "Search", "Search items", Glyph.SEARCH));
		search.setValue(typed);
		search.setResponder(text -> {
			typed = text;
			filter();
		});
		selected = addRenderableWidget(Flat.builder(Component.empty(), b -> {
			selectedOnly = !selectedOnly;
			filter();
		}).bounds(left + room - 84, top, 84, 20).build());

		int groups = Math.min(170, room * 2 / 5), y = top + 26, h = tall - 26;
		GroupList list = new GroupList(groups, h, () -> {
			filter();
			panel.changedElsewhere();
		});
		list.setX(left);
		list.setY(y);
		addRenderableWidget(list);
		List<ItemStack> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).map(ItemStack::new).toList();
		grid = new ItemGrid(room - groups - 6, h, all) {
			@Override
			int color(ItemStack stack) {
				return !s().items.contains(ItemGroups.id(stack.getItem())) ? 0 : s().listMode == Settings.ListMode.BAN ? Look.BAD : Look.GOOD;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				return List.of(stack.getHoverName());
			}

			@Override
			void clicked(ItemStack stack) {
				String id = ItemGroups.id(stack.getItem());
				if (!s().items.remove(id)) s().items.add(id);
				count();
				panel.changedElsewhere();
			}
		};
		grid.setX(left + groups + 6);
		grid.setY(y);
		addRenderableWidget(grid);
		filter();

		bar("Done", 0, 80, null, b -> onClose());
		// A whole list is a lot of clicks to make again, so it asks once more.
		addRenderableWidget(MatchpointScreen.sure("Clear", "Clears the list. Operator items stay banned.", 80, () -> {
			s().items.clear();
			if (s().listMode == Settings.ListMode.BAN) s().items.addAll(ItemGroups.OPERATOR_ITEMS);
			filter();
			panel.changedElsewhere();
		}).icon(Glyph.TRASH_2).place(x0 + 12, y0 + high - BAR + 7));
	}

	private void filter() {
		if (grid == null) return;
		grid.filter(typed, id -> !selectedOnly || s().items.contains(id));
		count();
	}

	private void count() {
		selected.setMessage(Component.literal(selectedOnly ? "Show all" : s().items.size() + " marked"));
	}

	/** The items banned by default make no sense as the only ones allowed, and the other way around. */
	private void switchList(Settings.ListMode mode) {
		s().listMode = mode;
		if (mode == Settings.ListMode.ONLY_ALLOW) {
			if (s().items.equals(new Settings().items)) s().items.clear();
		} else if (s().items.isEmpty()) {
			s().items.addAll(new Settings().items);
		}
		panel.changedElsewhere();
		rebuildWidgets();
	}
}
