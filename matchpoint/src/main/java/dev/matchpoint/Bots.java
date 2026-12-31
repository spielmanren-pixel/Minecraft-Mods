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

/**
 * Players the computer plays, so there's always someone to play against. They come when a round begins, take a place
 * like anyone else, and leave when the world is back to how it was.
 */
public final class Bots {
	/** Always in this order, so the same ones come back and people get to know them. */
	static final List<String> NAMES = List.of("Jaxonn04", "lilyrose_", "notmarcus", "TylerBTW", "Kaiden_H", "emmaa22", "SirRowan", "zoeplays", "Drewskii", "NovaLynx", "ethan_k7", "itsMaya", "Colby2012", "frostyy", "Harper_x", "justafrog", "BrookeLP", "leo_the3rd", "RyderGG", "avaa_b");
	public static final int MOST = NAMES.size();

	/** How many more there are than the settings say, because someone has nobody to fight in the lobby. */
	int guests;
	/** The owner is testing: they all stand still, or they're all as good as this. */
	boolean still;
	Settings.BotSkill all;
	/** Above 0 while one of them comes or goes, and nobody has to read about it. */
	private static int hush;

	private final Game game;
	private final Map<UUID, Brain> brains = new LinkedHashMap<>();
	private int searches, idle;
	/** How long they thought, in how many ticks, for the tests. */
	long thought;
	private double recently;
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

	private static final Map<UUID, Integer> IDS = new HashMap<>();

	static {
		for (String name : NAMES) IDS.put(idOf(name), IDS.size());
	}

	static boolean is(UUID id) {
		return IDS.containsKey(id);
	}

	/** Which of them this is, or -1 for anyone else. */
	public static int which(UUID id) {
		return IDS.getOrDefault(id, -1);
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
		int want = Math.min(MOST, wanted(s) + guests);
		for (UUID id : List.copyOf(brains.keySet()).reversed()) if (brains.size() > want) leave(brains.get(id));
		for (String name : NAMES) {
			if (brains.size() >= want) break;
			if (brains.containsKey(idOf(name)) || game.server.getPlayerList().getPlayers().stream().anyMatch(p -> p.getPlainTextName().equalsIgnoreCase(name))) continue;
			join(name);
		}
		sort(s);
	}

	/** How good each of them is. */
	void sort(Settings s) {
		int i = 0;
		for (Brain b : brains.values()) {
			b.good(b.asked != null ? b.asked.ordinal() : all != null ? all.ordinal() : grade(s, i));
			i++;
		}
	}

	/** How long they thought about the last ticks, in milliseconds for each. */
	double took() {
		return recently / 1e6;
	}

	/** From 0, who only just learned how to play, to 4, who's as good as people get. */
	private static int grade(Settings s, int i) {
		return s.botSkill == Settings.BotSkill.MIXED ? new int[] {2, 1, 3, 2, 4, 1, 3, 2}[i % 8] : s.botSkill.ordinal();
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
		Brain brain = new Brain(game, this, profile.id(), name, 2);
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

	/** One of them, or null when there are none. */
	ServerPlayer someone() {
		return brains.values().stream().map(b -> here(b.id)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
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
		if (brains.isEmpty()) {
			recently = 0;
			return;
		}
		if (game.phase() == Phase.IDLE) {
			if (++idle > 20) leave();
			return;
		}
		idle = 0;
		searches = 3;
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
		long took = System.nanoTime() - began;
		recently += (took - recently) * 0.05;
		thought += took;
		ticks++;
	}

	/** Only a few of them look for a way in the same tick. */
	boolean maySearch() {
		return searches-- > 0;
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
