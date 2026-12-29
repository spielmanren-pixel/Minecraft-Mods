package dev.matchpoint.client;

import dev.matchpoint.Loadout;
import dev.matchpoint.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Loadouts: exactly what everyone fights with. */
final class LoadoutsScreen extends Sheet {
	private static String editing = "";
	private final MatchpointScreen panel;

	LoadoutsScreen(MatchpointScreen panel) {
		super(panel, "Loadouts");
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
		return "Exactly what everyone fights with. Click an item to add it.";
	}

	@Override
	void build() {
		List<Loadout> all = Loadouts.GAME.all();
		Loadout loadout = Loadouts.GAME.find(editing);
		if (loadout == null && !all.isEmpty()) loadout = all.getFirst();
		Loadout current = loadout;
		editing = current == null ? "" : current.id;
		LoadoutView view = new LoadoutView(Loadouts.GAME, current);

		EditBox name = addRenderableWidget(new EditBox(font, left, top, LoadoutView.WIDTH - 60, 20, Component.literal("Name")));
		name.setMaxLength(24);
		name.setHint(Component.literal(current == null ? "No loadouts yet" : "Name").withStyle(EditBox.SEARCH_HINT_STYLE));
		name.setValue(current == null ? "" : current.name);
		name.setEditable(current != null);
		name.setTooltip(MatchpointScreen.tooltip(current == null ? null : "Click to rename this loadout."));
		name.setResponder(text -> {
			if (current == null || text.isBlank()) return;
			current.name = text.trim();
			Loadouts.GAME.save();
		});
		Flat next = addRenderableWidget(Flat.builder(Component.literal(current == null ? "Next" : all.indexOf(current) + 1 + " of " + all.size()), b -> {
			int step = minecraft.hasShiftDown() ? all.size() - 1 : 1;
			editing = all.get((all.indexOf(current) + step) % all.size()).id;
			rebuildWidgets();
		}).bounds(left + LoadoutView.WIDTH - 56, top, 56, 20).tooltip(MatchpointScreen.tooltip("Show the next loadout. Shift-click goes back.")).build());
		next.active = all.size() > 1;

		view.setX(left);
		view.setY(top + 26);
		addRenderableWidget(view);
		int y = top + 26 + LoadoutView.HEIGHT + 8;
		if (current != null) {
			if (s().gatherMode == Settings.GatherMode.LOADOUT) {
				var who = panel.loadoutChoice(LoadoutView.WIDTH);
				who.setX(left);
				who.setY(y);
				addRenderableWidget(who);
			} else {
				addRenderableWidget(Flat.builder(Component.literal("Use loadouts in the next round"), b -> {
					s().gatherMode = Settings.GatherMode.LOADOUT;
					s().loadout = editing;
					panel.changedElsewhere();
					rebuildWidgets();
				}).bounds(left, y, LoadoutView.WIDTH, 20).tone(Look.GOOD).tooltip(MatchpointScreen.tooltip("Skips gathering. Everyone gets this loadout, unless you choose another for them on the Players page.")).build());
			}
		}

		int x = left + LoadoutView.WIDTH + 8, w = room - LoadoutView.WIDTH - 8;
		EditBox find = addRenderableWidget(new EditBox(font, x, top, w, 20, Component.literal("Search")));
		find.setHint(Component.literal("Search...").withStyle(EditBox.SEARCH_HINT_STYLE));
		ItemGrid items = new ItemGrid(w, tall - 26, panel.creativeItems()) {
			@Override
			int color(ItemStack stack) {
				return 0;
			}

			@Override
			List<Component> tooltip(ItemStack stack) {
				List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
				if (current != null) lines.add(Component.literal("Click to add").withStyle(ChatFormatting.GRAY));
				return lines;
			}

			@Override
			void clicked(ItemStack stack) {
				if (current != null) view.add(stack);
			}
		};
		items.setX(x);
		items.setY(top + 26);
		addRenderableWidget(items);
		find.setResponder(text -> items.filter(text, id -> true));

		bar("Done", 0, 72, null, b -> onClose());
		Flat delete = bar("Delete", 1, 72, "Asks first.", b -> askDelete(current));
		Flat copy = bar("Copy mine", 2, 72, "Fill this loadout with what you're wearing and carrying now, enchantments and all.", b -> {
			List<ItemStack> mine = new ArrayList<>();
			for (int i = 0; i < Loadout.SLOTS; i++) mine.add(minecraft.player.getInventory().getItem(i));
			view.copy(mine);
		});
		bar("New", 3, 72, "Make another loadout. They stay saved until you delete them.", b -> {
			editing = Loadouts.GAME.create().id;
			rebuildWidgets();
		}).tone(Look.ACCENT);
		copy.active = delete.active = current != null;
	}

	private void askDelete(Loadout loadout) {
		net.minecraft.client.gui.components.PopupScreen.Builder popup = new net.minecraft.client.gui.components.PopupScreen.Builder(this, Component.literal("Delete " + loadout.name + "?")).setWidth(240)
			.addMessage(Component.literal("This can't be undone."))
			.addButton(Component.literal("Delete"), p -> {
				Loadouts.GAME.delete(loadout);
				s().loadoutPicks.values().removeIf(loadout.id::equals);
				if (s().loadout.equals(loadout.id)) s().loadout = "";
				p.onClose();
				rebuildWidgets();
			})
			.addButton(Component.literal("Cancel"), net.minecraft.client.gui.components.PopupScreen::onClose);
		minecraft.gui.setScreen(popup.build());
	}
}
