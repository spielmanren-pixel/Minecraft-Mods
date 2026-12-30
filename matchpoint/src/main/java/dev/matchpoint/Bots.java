package dev.matchpoint;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Players the computer plays, so there's always someone to play against. They come when a round begins, take a place
 * like anyone else, and leave when the world is back to how it was.
 */
public final class Bots {
	/** Always in this order, so the same ones come back and people get to know them. */
	static final List<String> NAMES = List.of("Nugget", "Waffles", "Pickle", "Gizmo", "Noodle", "Turbo", "Muffin", "Rusty", "Pixel", "Zappy", "Tofu", "Widget", "Biscuit", "Sprocket", "Mango", "Bonkers", "Dumpling", "Rocket", "Pancake", "Clanky");
	static final int MOST = NAMES.size();
	private static final List<String> WINS = List.of("gg", "gg everyone", "that was close", "I'm on fire", "beep boop, I win", "again?"), LOSES = List.of("gg", "gg wp", "next one's mine", "I was so close", "good game", "my batteries were low"),
		DIES = List.of("ouch", "nooo", "how?", "nice one", "I'll be back", "didn't see that coming", "worth it", "lag. definitely lag"), KILLS = List.of("got you!", "sorry not sorry", "too easy", "boop", "next!", "nothing personal");

	/** Above 0 while one of them comes or goes, and nobody has to read about it. */
	private static int hush;

	private final Game game;
	private final Map<UUID, Brain> brains = new LinkedHashMap<>();
	private final Map<UUID, Vec3> was = new HashMap<>(), pace = new HashMap<>();
	private int searches, idle, saidAt;
	/** How long they thought, in how many ticks, for the tests. */
	long thought;
	int ticks;
	/** What went wrong inside one of them, for the log and the tests. The game goes on without that one for a moment. */
	final List<String> trouble = new ArrayList<>();

	Bots(Game game) {
		this.game = game;
	}

	public static boolean quiet() {
		return hush > 0;
	}

	static boolean is(ServerPlayer p) {
		return p instanceof Bot;
	}

	static UUID idOf(String name) {
		return UUID.nameUUIDFromBytes(("matchpoint-bot:" + name).getBytes(StandardCharsets.UTF_8));
	}

	static boolean is(UUID id) {
		return NAMES.stream().anyMatch(n -> idOf(n).equals(id));
	}

	Collection<Brain> all() {
		return brains.values();
	}

	Brain brain(UUID id) {
		return brains.get(id);
	}

	/** Everyone here who isn't one of them. */
	List<ServerPlayer> people() {
		return game.server.getPlayerList().getPlayers().stream().filter(p -> !is(p)).toList();
	}

	// Coming and going

	/** How many there would be with these settings and whoever is here now. */
	int wanted(Settings s) {
		int most = Math.clamp(s.bots, 0, MOST);
		if (most == 0 || !s.botsMakeRoom) return most;
		long people = people().stream().filter(p -> !s.spectators.contains(p.getStringUUID()) && !game.sitsOut(p.getUUID())).count();
		return (int) Math.max(0, most - Math.max(0, people - 1));
	}

	/** Makes sure there are as many as there should be, before a round counts who's playing. */
	void fill(Settings s) {
		int want = wanted(s);
		List<String> came = new ArrayList<>();
		for (UUID id : List.copyOf(brains.keySet()).reversed()) if (brains.size() > want) leave(brains.get(id));
		for (String name : NAMES) {
			if (brains.size() >= want) break;
			if (brains.containsKey(idOf(name)) || game.server.getPlayerList().getPlayers().stream().anyMatch(p -> p.getPlainTextName().equalsIgnoreCase(name))) continue;
			if (join(name)) came.add(name);
		}
		int i = 0;
		for (Brain b : brains.values()) b.level = level(s, i++);
		if (!came.isEmpty()) game.broadcast(Component.literal(came.size() > 4 ? came.size() + " bots join in" : (came.size() == 1 ? came.getFirst() : String.join(", ", came.subList(0, came.size() - 1)) + " and " + came.getLast()) + (came.size() == 1 ? " joins in" : " join in")).withStyle(ChatFormatting.GRAY));
	}

	private static int level(Settings s, int i) {
		return s.botSkill == Settings.BotSkill.MIXED ? new int[] {1, 0, 2, 1, 3, 0, 2, 1}[i % 8] : s.botSkill.ordinal();
	}

	private boolean join(String name) {
		List<ServerPlayer> people = people();
		if (people.isEmpty()) return false;
		ServerPlayer host = people.getFirst();
		ServerLevel level = host.level();
		GameProfile profile = new GameProfile(idOf(name), name);
		ServerPlayer bot = new Bot(game.server, level, profile);
		hush++;
		try {
			game.server.getPlayerList().placeNewPlayer(Bot.nobody(), bot, CommonListenerCookie.createInitial(profile, false));
		} finally {
			hush--;
		}
		Brain brain = new Brain(game, this, profile.id(), name, 1);
		brains.put(profile.id(), brain);
		settle(bot);
		bot.setGameMode(GameType.ADVENTURE);
		bot.teleportTo(level, host.getX(), host.getY(), host.getZ(), java.util.Set.of(), host.getYRot(), 0, true);
		return true;
	}

	/** What a game would tell the server about itself. */
	private static void settle(ServerPlayer bot) {
		bot.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		if (bot.getAttribute(Attributes.STEP_HEIGHT) != null) bot.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(0.6);
	}

	private void leave(Brain b) {
		brains.remove(b.id);
		was.remove(b.id);
		pace.remove(b.id);
		ServerPlayer bot = here(b.id);
		if (bot == null) return;
		hush++;
		try {
			bot.connection.onDisconnect(new DisconnectionDetails(Component.literal("Game over")));
		} finally {
			hush--;
		}
	}

	private ServerPlayer here(UUID id) {
		ServerPlayer p = game.server.getPlayerList().getPlayer(id);
		return is(p) ? p : null;
	}

	/** All of them go home. */
	void leave() {
		for (Brain b : List.copyOf(brains.values())) leave(b);
	}

	void revive(Brain b) {
		ServerPlayer bot = here(b.id);
		if (bot == null || !bot.isDeadOrDying()) return;
		bot.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		ServerPlayer again = here(b.id);
		if (again != null) settle(again);
	}

	// Every tick

	void tick() {
		if (brains.isEmpty()) return;
		if (game.phase() == Phase.IDLE) {
			if (++idle > 20) leave();
			return;
		}
		idle = 0;
		searches = 3;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			Vec3 now = p.position(), before = was.put(p.getUUID(), now);
			Vec3 step = before == null || before.distanceToSqr(now) > 9 ? Vec3.ZERO : now.subtract(before);
			pace.merge(p.getUUID(), step, (a, b) -> a.scale(0.6).add(b.scale(0.4)));
		}
		if (was.size() > 200) was.clear();
		long began = System.nanoTime();
		for (Brain b : List.copyOf(brains.values())) {
			ServerPlayer bot = here(b.id);
			if (bot == null) {
				brains.remove(b.id);
				continue;
			}
			try {
				b.tick(bot);
			} catch (RuntimeException e) {
				if (trouble.size() < 20) {
					trouble.add(b.name + " in " + game.settings.goal + ": " + e);
					Matchpoint.LOGGER.error("Matchpoint: {} got confused", b.name, e);
				}
				b.fresh();
			}
		}
		thought += System.nanoTime() - began;
		ticks++;
	}

	/** Only a few of them look for a way in the same tick. */
	boolean maySearch() {
		return searches-- > 0;
	}

	/** How fast someone has been going, over the last few ticks. */
	Vec3 pace(ServerPlayer p) {
		return pace.getOrDefault(p.getUUID(), Vec3.ZERO);
	}

	private final Map<UUID, Integer> prey = new HashMap<>();

	/** All of them go after one player for a while. False when there's nobody to send. */
	boolean sic(UUID who) {
		if (brains.isEmpty() || brains.containsKey(who)) return false;
		prey.put(who, game.server.getTickCount() + 400);
		for (Brain b : brains.values()) b.fresh();
		return true;
	}

	boolean hunted(UUID who) {
		Integer until = prey.get(who);
		return until != null && game.server.getTickCount() < until;
	}

	/** One of them goes home, and stays away until the next game. */
	void leave(UUID id) {
		Brain b = brains.get(id);
		if (b != null) leave(b);
	}

	/** How many others are after this one already. */
	int after(UUID who, Brain but) {
		int count = 0;
		for (Brain b : brains.values()) {
			LivingEntity foe = b.mind();
			if (b != but && foe != null && foe.getUUID().equals(who)) count++;
		}
		return count;
	}

	/** A new round: none of them has anything in mind yet. */
	void newRound() {
		brains.values().forEach(Brain::fresh);
	}

	// Things to say

	void say(Brain b, String text) {
		if (!game.settings.botChat || game.server.getTickCount() - saidAt < 60) return;
		saidAt = game.server.getTickCount();
		game.broadcast(Component.literal(b.name + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
	}

	private void perhaps(UUID id, List<String> lines, int percent) {
		Brain b = brains.get(id);
		if (b != null && b.random.nextInt(100) < percent) say(b, lines.get(b.random.nextInt(lines.size())));
	}

	void died(UUID who, UUID by) {
		if (is(who)) perhaps(who, DIES, 9);
		else if (by != null) perhaps(by, KILLS, 14);
	}

	void over(Predicate<UUID> won) {
		List<Brain> order = new ArrayList<>(brains.values());
		java.util.Collections.shuffle(order);
		order.stream().limit(1).forEach(b -> perhaps(b.id, won.test(b.id) ? WINS : LOSES, 60));
	}

	// What they fight with

	/** Picks items for the ones who are gathering: what most people would take, as good as they are themselves. */
	void gather() {
		game.eachContestant((c, p) -> {
			Brain b = brains.get(c.id);
			if (b == null) return;
			String tier = b.level == 0 ? "iron" : b.level == 1 ? "diamond" : "netherite";
			List<ItemStack> wants = new ArrayList<>();
			for (String part : List.of("sword", "chestplate", "leggings", "helmet", "boots")) wants.add(best(tier, part));
			boolean archer = b.random.nextInt(3) == 0;
			wants.add(2, archer ? new ItemStack(Items.BOW) : new ItemStack(Items.GOLDEN_APPLE, 16));
			wants.add(3, archer ? new ItemStack(Items.ARROW, 64) : new ItemStack(Items.SHIELD));
			for (ItemStack s : List.of(archer ? new ItemStack(Items.GOLDEN_APPLE, 16) : new ItemStack(Items.BOW), archer ? new ItemStack(Items.SHIELD) : new ItemStack(Items.ARROW, 64), new ItemStack(Items.COOKED_BEEF, 64), new ItemStack(Items.COBBLESTONE, 64), best(tier, "axe"), new ItemStack(Items.ENDER_PEARL, 8), new ItemStack(Items.TOTEM_OF_UNDYING))) wants.add(s);
			int slots = game.settings.gatherMode == Settings.GatherMode.ITEM_LIMIT ? game.settings.itemSlots : 14;
			for (ItemStack s : wants) if (slots > 0 && game.itemRules.isAllowed(s.getItem()) && p.getInventory().add(s)) slots--;
			c.ready = true;
		});
	}

	/** The best of this kind that's allowed. */
	private ItemStack best(String tier, String part) {
		for (String t : List.of("netherite", "diamond", "iron", "stone", "chainmail", "golden", "leather", "wooden")) {
			if (tier.equals("diamond") && t.equals("netherite") || tier.equals("iron") && (t.equals("netherite") || t.equals("diamond"))) continue;
			Item item = Play.item(t + "_" + part);
			if (item != Items.AIR && game.itemRules.isAllowed(item)) return new ItemStack(item);
		}
		return ItemStack.EMPTY;
	}
}
