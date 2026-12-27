package dev.matchpoint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Lists of items inside the settings, such as the reward for a kill. Keeps everything about an item, such as enchantments. */
public final class Stacks {
	/** The most kinds of items in one list. */
	public static final int MOST = 27;

	private Stacks() {
	}

	static JsonElement of(String id, int count) {
		JsonObject item = new JsonObject();
		item.addProperty("id", "minecraft:" + id);
		item.addProperty("count", count);
		return item;
	}

	/** Items this game version doesn't know are left out. */
	public static List<ItemStack> read(List<JsonElement> list, HolderLookup.Provider registries) {
		var ops = registries.createSerializationContext(JsonOps.INSTANCE);
		List<ItemStack> items = new ArrayList<>();
		for (JsonElement json : list) ItemStack.CODEC.parse(ops, json).result().filter(s -> !s.isEmpty()).ifPresent(items::add);
		return items.size() > MOST ? items.subList(0, MOST) : items;
	}

	public static List<JsonElement> write(List<ItemStack> items, HolderLookup.Provider registries) {
		var ops = registries.createSerializationContext(JsonOps.INSTANCE);
		List<JsonElement> list = new ArrayList<>();
		for (ItemStack stack : items) if (!stack.isEmpty()) ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(list::add);
		return list;
	}

	private static Item item(JsonElement json) {
		String id = json.isJsonObject() && json.getAsJsonObject().has("id") ? json.getAsJsonObject().get("id").getAsString() : "";
		return find(id);
	}

	/** An item by its id or its name, however it's written, or null. */
	private static Item find(String text) {
		String wanted = text.toLowerCase(Locale.ROOT).trim().replace("minecraft:", "").replace(' ', '_');
		return BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && BuiltInRegistries.ITEM.getKey(i).getPath().equals(wanted)).findFirst().orElse(null);
	}

	private static int count(JsonElement json) {
		return json.getAsJsonObject().has("count") ? json.getAsJsonObject().get("count").getAsInt() : 1;
	}

	/** Short enough for a button: "2 Golden Apple", "4 items" or "nothing yet". */
	public static String summary(List<JsonElement> list) {
		if (list.isEmpty()) return "nothing yet";
		Item item = item(list.getFirst());
		if (list.size() > 1 || item == null) return list.size() + (list.size() == 1 ? " item" : " items");
		int count = count(list.getFirst());
		return (count > 1 ? count + " " : "") + new ItemStack(item).getHoverName().getString();
	}

	/** Everything in the list, one per line. */
	public static String lines(List<JsonElement> list) {
		return list.isEmpty() ? "Nothing yet" : text(list).replace(", ", "\n");
	}

	/** The way friends without the mod see and type a list: "2 golden apple, 16 arrow". */
	static String text(List<JsonElement> list) {
		List<String> parts = new ArrayList<>();
		for (JsonElement json : list) {
			Item item = item(json);
			if (item != null) parts.add(count(json) + " " + BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' '));
		}
		return String.join(", ", parts);
	}

	/** Reads what someone typed. Returns null when an item doesn't exist. */
	static List<JsonElement> parse(String text) {
		List<JsonElement> list = new ArrayList<>();
		for (String part : text.split(",")) {
			String name = part.trim();
			if (name.isEmpty()) continue;
			int count = 1;
			String[] words = name.split(" +", 2);
			if (words.length == 2 && words[0].matches("[0-9]{1,3}x?")) {
				count = Integer.parseInt(words[0].replace("x", ""));
				name = words[1];
			}
			Item item = find(name);
			if (item == null) return null;
			if (list.size() < MOST) list.add(of(BuiltInRegistries.ITEM.getKey(item).getPath(), Math.clamp(count, 1, new ItemStack(item).getMaxStackSize())));
		}
		return list;
	}
}
