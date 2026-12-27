package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import com.mojang.serialization.JsonOps;
import dev.matchpoint.Peek;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.input.BooleanInput;
import net.minecraft.server.dialog.input.NumberRangeInput;
import net.minecraft.server.dialog.input.SingleOptionInput;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

/** Uses the menu the way someone without the mod would: looks at the dialog they got, fills it in, and clicks. */
final class Friend {
	private final MinecraftServer server;
	private final String name;
	private MultiActionDialog dialog;
	final List<String> chat = new ArrayList<>();

	Friend(MinecraftServer server, String name) {
		this.server = server;
		this.name = name;
	}

	private ServerPlayer player() {
		return friend(server, name);
	}

	/** Takes in everything the server sent. */
	Friend look() {
		for (Object packet; (packet = CHANNELS.get(name).readOutbound()) != null; ) {
			if (packet instanceof ClientboundSystemChatPacket message) chat.add(message.content().getString());
			if (packet instanceof ClientboundShowDialogPacket show) {
				// The real thing goes over the network, so it has to survive that.
				var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
				var json = Dialog.DIRECT_CODEC.encodeStart(ops, show.dialog().value()).getOrThrow(e -> new AssertionError("Can't send this dialog: " + e));
				dialog = (MultiActionDialog) Dialog.DIRECT_CODEC.parse(ops, json).getOrThrow(e -> new AssertionError("Can't read this dialog: " + e));
			}
		}
		return this;
	}

	boolean hasMenu() {
		return dialog != null;
	}

	void forget() {
		dialog = null;
		chat.clear();
	}

	String title() {
		return dialog.common().title().getString();
	}

	private Stream<ActionButton> buttons() {
		return Stream.concat(dialog.actions().stream(), dialog.exitAction().stream());
	}

	boolean shows(String button) {
		return buttons().anyMatch(b -> b.button().label().getString().startsWith(button));
	}

	boolean asks(String input) {
		return dialog.common().inputs().stream().anyMatch(i -> i.key().equals(input));
	}

	String says() {
		return dialog.common().body().toString();
	}

	/** Goes straight to a page, to check them all. */
	void visit(String to) {
		Peek.click(player(), to);
		look();
	}

	/** Clicks a button, sending what's filled in like the real screen does. */
	void click(String button, Map<String, Tag> filled) {
		ActionButton found = buttons().filter(b -> b.button().label().getString().startsWith(button)).findFirst().orElseThrow(() -> new AssertionError("No " + button + " in " + buttons().map(b -> b.button().label().getString()).toList()));
		CustomAll action = (CustomAll) found.action().orElseThrow();
		CompoundTag data = action.additions().orElseGet(CompoundTag::new).copy();
		Map<String, Tag> values = new LinkedHashMap<>();
		for (Input input : dialog.common().inputs()) {
			values.put(input.key(), switch (input.control()) {
				case BooleanInput b -> ByteTag.valueOf(b.initial());
				case NumberRangeInput n -> FloatTag.valueOf(n.rangeInfo().initial().orElseThrow());
				case SingleOptionInput o -> StringTag.valueOf(o.initial().orElse(o.entries().getFirst()).id());
				case TextInput t -> StringTag.valueOf(t.initial());
				default -> throw new AssertionError(input);
			});
		}
		filled.forEach((key, value) -> {
			check(values.containsKey(key), "The menu asks for " + key);
			values.put(key, value);
		});
		values.forEach(data::put);
		player().connection.handleCustomClickAction(new ServerboundCustomClickActionPacket(action.id(), Optional.of(data)));
		look();
	}

	void click(String button) {
		click(button, Map.of());
	}
}
