package io.github.somethingsoff.pranks;

import com.mojang.authlib.GameProfile;
import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

import java.util.EnumSet;
import java.util.List;
import java.util.function.UnaryOperator;

/** Signs, pop-ups, the player list and messages that look like the game's own. */
public final class Words {
	private Words() {
	}

	private static final String SIGN_LINES = """
			2|(see back)
			2|page 2 of 3
			2|this way up
			2|wet paint
			2|do not lean
			2|sign here:
			2|...
			2|also,
			3|as agreed
			3|you missed one
			3|who wrote this
			3|not this sign
			3|pls feed Gerald
			3|sorry about this
			3|open 9 to 5
			3|(old sign)
			3|formerly a tree
			3|ask the cow
			3|2 left
			3|no refunds
			4|look up
			4|behind you
			4|it moved again
			4|don't read this
			4|he's back
			4|count the cows
			4|you were here
			4|I can read you
			""";

	private static final String TOASTS = """
			2|stone_pickaxe|Getting an Upgrade
			2|iron_ingot|Acquire Hardware
			2|leather_chestplate|Suit Up
			2|red_bed|Sweet Dreams
			2|wheat|A Seedy Place
			2|crafting_table|Minecraft
			2|bread|Husbandry
			3|dirt|Touched Some Dirt
			3|leather_boots|Walked Somewhere
			3|clock|Five More Minutes
			3|oak_door|Used a Door
			3|stick|Stick
			3|apple|Snack
			3|oak_sign|Can Read
			3|cobblestone|Not Another One
			3|feather|Lost Property
			3|water_bucket|Hydrated
			3|paper|Paperwork
			3|chest|Forgot Why You Opened This
			3|torch|Afraid of the Dark
			3|gravel|Gravel Again
			3|rotten_flesh|You Considered It
			3|ladder|Up
			3|bucket|Down
			4|ender_eye|You Blinked
			4|spyglass|Being Watched (1/5)
			4|egg|He Knows
			4|barrier|You Weren't Supposed To See This
			4|recovery_compass|Turn Around
			4|map|You've Been Here Before
			4|bone|That Wasn't The Wind
			4|cow_spawn_egg|The Cows Agree
			4|painting|It Wasn't Like That Yesterday
			4|player_head|Two Of You
			5|egg|Gerald Was Here
			5|oak_log|Hugged a Tree (It Didn't Like It)
			5|bread|Ate Bread. Told No One
			5|dirt|World's Okayest Miner
			5|clock|Been Playing a While, Haven't We
			5|bone|Outsmarted by a Skeleton
			5|white_wool|The Sheep Know Your Name
			5|water_bucket|Swam With Shoes On
			5|torch|Afraid of a Small Room
			5|potato|Potato
			5|poisonous_potato|Other Potato
			5|name_tag|Forgot Everyone's Birthday
			5|lead|Being Led On
			5|spyglass|Looked Directly at It
			5|wheat|Out Standing in a Field
			5|feather|Tickled by Nobody
			5|barrier|There Is No Achievement
			5|chest|Opened It and Just Stared
			5|cooked_chicken|Gerald Saw That
			5|ender_pearl|Late Everywhere
			5|cobblestone|Nobody Needs That Much
			5|goat_horn|Too Loud, According to a Cow
			5|cake|The Party Was Yesterday
			5|compass|Lost in Own House
			5|paper|Read the Terms and Conditions
			""";

	private static final String HINTS = "2:block.minecraft.set_spawn 2:commands.save.success 3:block.minecraft.bed.occupied 3:block.minecraft.bed.no_sleep 3:block.minecraft.bed.too_far_away 3:block.minecraft.bed.not_safe 3:block.minecraft.bed.obstructed 3:commands.save.saving 3:block.minecraft.spawn.not_valid 4:demo.day.warning 4:demo.day.5 4:multiplayer.disconnect.idling";
	private static final String LITTLE = "2|.\n2|1\n3|Ok\n3|Undo?\n3|Loading...\n3|3 of 7\n3|Almost\n3|Too loud\n3|Nice\n3|Wrong block\n3|Saved over yesterday\n4|Shh\n4|Not that one\n4|He's still there\n4|You're getting warmer\n4|Don't\n4|They heard that\n4|Again?";

	static void hint(Ctx c, Component text) {
		Fx.hint(c.p, text);
	}

	/** A sign with something written on it, that they can see the front of. */
	private static SignBlockEntity sign(Ctx c, boolean now) {
		List<BlockPos> all = c.seen(s -> s.getBlock() instanceof SignBlock).stream().filter(pos -> c.level.getBlockEntity(pos) instanceof SignBlockEntity sign
				&& sign.getText(SignTextSlot.FRONT).hasMessage(false) && sign.getSlotPlayerIsFacing(c.p) == SignTextSlot.FRONT).toList();
		List<BlockPos> front = c.onScreen(all);
		BlockPos pos = c.any(front.isEmpty() && !now ? all : front);
		return pos == null ? null : (SignBlockEntity) c.level.getBlockEntity(pos);
	}

	private static boolean same(SignText a, SignText b) {
		return a.hasGlowingText() == b.hasGlowingText() && a.getMessages(false).stream().map(Component::getString).toList().equals(b.getMessages(false).stream().map(Component::getString).toList());
	}

	/** Shows them a sign that says something else. The sign itself keeps its words. */
	static boolean fakeSign(Ctx c, SignBlockEntity sign, SignText text, int ticks) {
		if (sign == null || same(sign.getText(SignTextSlot.FRONT), text)) {
			return false;
		}
		var level = c.level;
		Fx.send(c.p, ClientboundBlockEntityDataPacket.create(sign, (be, lookup) -> {
			CompoundTag tag = be.getUpdateTag(lookup);
			tag.put("front_text", SignText.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), text).getOrThrow());
			return tag;
		}));
		c.undo(ticks, n -> {
			if (!sign.isRemoved()) {
				Fx.send(n.p, ClientboundBlockEntityDataPacket.create(sign));
			}
		});
		return true;
	}

	/** A sign nearby seems to say this, split over its lines. */
	static boolean signSays(Ctx c, String words, int ticks) {
		SignBlockEntity sign = sign(c, false);
		if (sign == null) {
			return false;
		}
		var made = sign.getText(SignTextSlot.FRONT).asMutable();
		String[] all = words.split(" ");
		int next = 0;
		for (int i = 0; i < 4; i++) {
			StringBuilder line = new StringBuilder();
			while (next < all.length && (line.isEmpty() || line.length() + all[next].length() < 14)) {
				line.append(line.isEmpty() ? "" : " ").append(all[next++]);
			}
			String text = line.toString();
			made.modifyLine(i, old -> Component.literal(text));
		}
		return fakeSign(c, sign, made.asImmutable(), ticks);
	}

	private static void signs(int level, String id, String text, UnaryOperator<String> change) {
		Library.add(level, Kind.SIGN, id, "a sign nearby: " + text, c -> {
			SignBlockEntity sign = sign(c, false);
			if (sign == null) {
				return false;
			}
			var made = sign.getText(SignTextSlot.FRONT).asMutable();
			for (int i = 0; i < 4; i++) {
				made.modifyLine(i, line -> line.getString().length() < 3 ? line : Component.literal(change.apply(line.getString())));
			}
			return fakeSign(c, sign, made.asImmutable(), 1200);
		});
	}

	static void bar(Ctx c, String name, float full, BossEvent.BossBarColor colour, int ticks) {
		var bar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.literal(name), colour, BossEvent.BossBarOverlay.PROGRESS);
		bar.setProgress(full);
		Fx.send(c.p, ClientboundBossEventPacket.createAddPacket(bar));
		c.undo(ticks, n -> Fx.send(n.p, ClientboundBossEventPacket.createRemovePacket(bar.getId())));
	}

	/** Changes one line of their player list. */
	static void tab(Ctx c, ServerPlayer who, int ping, Component name, int ticks) {
		var packet = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), List.of(who));
		var was = packet.entries().getFirst();
		GameProfile profile = was.profile();
		packet.entries = List.of(new ClientboundPlayerInfoUpdatePacket.Entry(was.profileId(), profile, was.listed(), ping, was.gameMode(), name, was.showHat(), was.listOrder(), was.chatSession()));
		Fx.send(c.p, packet);
		c.undo(ticks, n -> Fx.send(n.p, new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), List.of(who))));
	}

	public static void add() {
		signs(1, "swapped", "two letters swapped on each line", s -> s.substring(0, s.length() / 2 - 1) + s.charAt(s.length() / 2) + s.charAt(s.length() / 2 - 1) + s.substring(s.length() / 2 + 1));
		signs(1, "missing", "each line loses its last letter", s -> s.substring(0, s.length() - 1));
		signs(1, "lower", "no capitals", String::toLowerCase);
		signs(1, "zero", "every o is a zero", s -> s.replace('o', '0').replace('O', '0'));
		signs(2, "question", "ends with a question mark", s -> s + "?");
		signs(2, "upper", "all capitals", String::toUpperCase);
		signs(2, "vowels", "no vowels", s -> s.replaceAll("[aeiouAEIOU]", ""));
		signs(3, "backwards", "written backwards", s -> new StringBuilder(s).reverse().toString());
		signs(3, "quotes", "in \"quote marks\"", s -> "\"" + s + "\"");
		signs(3, "first", "only first letters", s -> s.substring(0, 1));
		Library.add(1, Kind.SIGN, "order", "a sign nearby has its first two lines swapped", c -> {
			SignBlockEntity sign = sign(c, false);
			if (sign == null) {
				return false;
			}
			var lines = sign.getText(SignTextSlot.FRONT).getMessages(false);
			return fakeSign(c, sign, sign.getText(SignTextSlot.FRONT).asMutable().setLine(0, lines.get(1)).setLine(1, lines.get(0)).asImmutable(), 1200);
		});
		Library.add(2, Kind.SIGN, "glow", "a sign nearby glows", c -> {
			SignBlockEntity sign = sign(c, false);
			return sign != null && fakeSign(c, sign, sign.getText(SignTextSlot.FRONT).withGlowingText(true), 600);
		});
		Library.add(2, Kind.SIGN, "blank", "a sign nearby goes blank for two seconds", c -> fakeSign(c, sign(c, true), SignText.EMPTY, 40));
		for (String line : SIGN_LINES.strip().split("\n")) {
			String[] a = line.split("\\|");
			Library.add(Integer.parseInt(a[0]), Kind.SIGN, "line " + a[1] + (a[1].equals("...") ? "dots" : ""), "a sign nearby gains the words \"" + a[1] + "\"", c -> {
				SignBlockEntity sign = sign(c, false);
				return sign != null && fakeSign(c, sign, sign.getText(SignTextSlot.FRONT).asMutable().setLine(3, Component.literal(a[1])).asImmutable(), 1200);
			});
		}

		for (String line : TOASTS.strip().split("\n")) {
			String[] a = line.split("\\|");
			var icon = Fx.item(a[1]);
			Library.add(Integer.parseInt(a[0]), Kind.TEXT, "toast " + a[2], "an advancement pops up: \"" + a[2] + "\"", c -> {
				Fx.toast(c, icon, a[2], AdvancementType.TASK);
				return true;
			});
		}
		for (String s : HINTS.split(" ")) {
			String key = s.substring(2);
			Library.add(s.charAt(0) - '0', Kind.TEXT, "game says " + key, "the game says: \"" + Component.translatable(key).getString() + "\"", c -> {
				hint(c, Component.translatable(key));
				return true;
			});
		}
		for (String line : LITTLE.split("\n")) {
			String[] a = line.split("\\|");
			Library.add(Integer.parseInt(a[0]), Kind.TEXT, "little " + (a[1].equals(".") ? "dot" : a[1]), "tiny words above the hotbar: \"" + a[1] + "\"", c -> {
				hint(c, Component.literal(a[1]));
				return true;
			});
		}
		Library.add(3, Kind.TEXT, "self left", "chat says they left the game", c -> {
			Fx.chat(c.p, Component.translatable("multiplayer.player.left", c.p.getDisplayName()).withStyle(ChatFormatting.YELLOW));
			return true;
		});
		Library.add(3, Kind.TEXT, "self joined", "chat says they joined the game, again", c -> {
			Fx.chat(c.p, Component.translatable("multiplayer.player.joined", c.p.getDisplayName()).withStyle(ChatFormatting.YELLOW));
			return true;
		});
		Library.add(4, Kind.TEXT, "self died", "chat says they fell off a ladder", c -> {
			Fx.chat(c.p, Component.translatable("death.fell.accident.ladder", c.p.getDisplayName()));
			return true;
		});
		Library.add(4, Kind.TEXT, "blank chat", "an empty chat message", c -> {
			Fx.chat(c.p, Component.literal(" "));
			return true;
		});
		Library.add(2, Kind.TEXT, "bar blink", "an empty boss bar appears for a blink", c -> {
			bar(c, "", 0, BossEvent.BossBarColor.WHITE, 5);
			return true;
		});
		for (String s : "3:Chicken 3:Cow 3:Sleep 3:Patience 4:You 4:Gravel 4:Someone 4:Behind_You 4:Bedtime".split(" ")) {
			String name = s.substring(2).replace('_', ' ');
			Library.add(s.charAt(0) - '0', Kind.TEXT, "bar " + name, "a boss bar called \"" + name + "\" for a moment", c -> {
				bar(c, name, c.rnd.nextFloat(), BossEvent.BossBarColor.WHITE, s.charAt(0) == '3' ? 12 : 60);
				return true;
			});
		}
		for (int ping : new int[]{160, 400, 900, -1}) {
			Library.add(ping < 0 ? 2 : 1, Kind.TEXT, "ping " + (ping < 0 ? "none" : ping), "on the Tab list, their own signal bars look " + (ping < 0 ? "disconnected" : ping < 200 ? "a bit low" : ping < 500 ? "low" : "nearly empty"), c -> {
				tab(c, c.p, ping, null, 1200);
				return true;
			});
		}
		Library.add(2, Kind.TEXT, "tab typo", "their name in the Tab list has a typo", c -> {
			String name = c.p.getScoreboardName();
			tab(c, c.p, 20, Component.literal(name.substring(0, name.length() - 1)), 2400);
			return true;
		});
		Library.add(3, Kind.TEXT, "tab afk", "the Tab list says they're (away)", c -> {
			tab(c, c.p, 20, Component.literal(c.p.getScoreboardName() + " (away)"), 1200);
			return true;
		});
		for (String s : "2|Players: \n3|Players (one is lying)\n4|Everyone you know is here".split("\n")) {
			Library.add(s.charAt(0) - '0', Kind.TEXT, "tab top " + s.charAt(0), "the Tab list has a heading: \"" + s.substring(2) + "\"", c -> {
				Fx.send(c.p, new ClientboundTabListPacket(Component.literal(s.substring(2)), Component.empty()));
				c.undo(2400, n -> Fx.send(n.p, new ClientboundTabListPacket(Component.empty(), Component.empty())));
				return true;
			});
		}
	}
}
