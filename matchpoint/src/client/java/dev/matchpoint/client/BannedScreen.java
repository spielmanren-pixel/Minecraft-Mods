package dev.matchpoint.client;

import dev.matchpoint.ItemGroups;
import dev.matchpoint.Settings;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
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
		return 560;
	}

	@Override
	String about() {
		return s().listMode == Settings.ListMode.BAN ? "Players can take anything except the marked items." : "Players can only take the marked items.";
	}

	@Override
	void build() {
		boolean ban = s().listMode == Settings.ListMode.BAN;
		addRenderableWidget(Flat.builder(Component.literal(ban ? "Ban these" : "Only allow these"), b -> switchList(ban ? Settings.ListMode.ONLY_ALLOW : Settings.ListMode.BAN)).bounds(left, top, 100, 20)
			.icon(ban ? "barrier" : "lime_dye").tooltip(MatchpointScreen.tooltip("Click to turn it around: " + (ban ? "only the marked items can be taken." : "anything except the marked items can be taken."))).build());
		EditBox search = addRenderableWidget(new EditBox(font, left + 104, top, room - 104 - 84, 20, Component.literal("Search")));
		search.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		search.setValue(typed);
		search.setResponder(text -> {
			typed = text;
			filter();
		});
		selected = addRenderableWidget(Flat.builder(Component.empty(), b -> {
			selectedOnly = !selectedOnly;
			filter();
		}).bounds(left + room - 80, top, 80, 20).tooltip(MatchpointScreen.tooltip("Click to show only marked items, or everything.")).build());

		int groups = Math.min(150, room * 2 / 5), y = top + 24, h = tall - 24;
		GroupList list = new GroupList(groups, h, () -> {
			filter();
			panel.changedElsewhere();
		});
		list.setX(left);
		list.setY(y);
		addRenderableWidget(list);
		List<ItemStack> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).map(ItemStack::new).toList();
		grid = new ItemGrid(room - groups - 4, h, all) {
			@Override
			int color(ItemStack stack) {
				return !s().items.contains(ItemGroups.id(stack.getItem())) ? 0 : s().listMode == Settings.ListMode.BAN ? 0xFFFF5555 : 0xFF55FF55;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				boolean marked = s().items.contains(ItemGroups.id(stack.getItem()));
				String hint = s().listMode == Settings.ListMode.BAN ? marked ? "Banned. Click to unban" : "Click to ban" : marked ? "Allowed. Click to remove" : "Click to allow";
				return List.of(stack.getHoverName(), Component.literal(hint).withStyle(ChatFormatting.GRAY));
			}

			@Override
			void clicked(ItemStack stack) {
				String id = ItemGroups.id(stack.getItem());
				if (!s().items.remove(id)) s().items.add(id);
				count();
				panel.changedElsewhere();
			}
		};
		grid.setX(left + groups + 4);
		grid.setY(y);
		addRenderableWidget(grid);
		filter();

		bar("Done", 0, 80, null, b -> onClose());
		// A whole list is a lot of clicks to make again, so it asks once more.
		addRenderableWidget(MatchpointScreen.sure("Clear", "Start over. Only operator items stay banned.", 80, () -> {
			s().items.clear();
			if (s().listMode == Settings.ListMode.BAN) s().items.addAll(ItemGroups.OPERATOR_ITEMS);
			filter();
			panel.changedElsewhere();
		}).place(x0 + 8, y0 + high - BAR + 6));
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
