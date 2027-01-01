package dev.matchpoint;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Quick PvP: jump into the ring and fight. Whoever goes down is back after a second, as often as they like. */
final class Ring extends Lobby.Fun {
	/** How long someone is gone, how long nothing hurts them after that, and how long a hit counts for a kill. */
	private static final int GONE = 20, SAFE = 25, BLAMED = 160;

	/** What the best streaks are kept under. What's under "ring" has bots in it. */
	static final String BEST = "pit";

	private static final class Fighter {
		int streak, safeUntil, backAt, hitAt;
		UUID by;
	}

	private final Map<UUID, Fighter> in = new HashMap<>();
	private Entity board;
	/** Whoever has the whole server to themselves gets someone to fight after this long, and anyone else when nobody came for half a minute. */
	private static final int SOON = 12, LATER = 600;
	/** Whoever still hasn't said how good that should be after this long gets the usual. */
	private static final int PATIENCE = 600;
	/** For how long someone's alone in there, and the bot who came to fight them. */
	private int alone;
	private UUID guest;
	/** Who has to say how good the bot should be, since when, and the page they do that on without the mod. */
	private UUID asks;
	private int askedAt;
	private Consumer<Chest> page;
	/** What everyone in there said, until they leave, and what they said the last time. */
	private final Map<UUID, Settings.BotSkill> said = new HashMap<>(), last = new HashMap<>();

	Ring(Lobby lobby) {
		super(lobby);
	}

	@Override
	boolean has(UUID id) {
		return in.containsKey(id);
	}

	/** Someone's gone for a moment and watches from above. */
	boolean down(ServerPlayer p) {
		Fighter f = in.get(p.getUUID());
		return f != null && f.backAt > 0;
	}

	/** In there, and alive. */
	boolean fights(Entity who) {
		return who instanceof ServerPlayer p && in.containsKey(p.getUUID()) && !down(p);
	}

	@Override
	void open() {
		in.clear();
		alone = 0;
		guest = null;
		asks = null;
		page = null;
		said.clear();
		game.bots.guests = 0;
		board = null;
		show();
	}

	@Override
	void show() {
		board = lobby.words(board, lobby.at(LobbyMap.RING_X + LobbyMap.RING + 1.5, 2.6, LobbyMap.RING_Z - 1.5), lobby.board("Quick PvP", BEST, 3), 1);
	}

	private boolean inside(ServerPlayer p) {
		Vec3 at = lobby.from(p);
		return at.y < -1 && at.y > -LobbyMap.DOWN - 2 && Math.hypot(at.x - LobbyMap.RING_X, at.z - LobbyMap.RING_Z) < LobbyMap.RING + 1;
	}

	private Vec3 spot() {
		double a = game.random().nextDouble() * Math.TAU, out = 2.5 + game.random().nextDouble() * 3;
		return lobby.at(LobbyMap.RING_X + Math.cos(a) * out, -LobbyMap.DOWN, LobbyMap.RING_Z + Math.sin(a) * out);
	}

	/** As far away from the others as it gets. */
	private Vec3 freeSpot(ServerPlayer p) {
		Vec3 best = spot();
		double most = -1;
		for (int i = 0; i < 6; i++) {
			Vec3 at = spot();
			double near = game.server.getPlayerList().getPlayers().stream().filter(o -> o != p && fights(o)).mapToDouble(o -> o.position().distanceTo(at)).min().orElse(9);
			if (near > most) {
				most = near;
				best = at;
			}
		}
		return best;
	}

	private void equip(ServerPlayer p) {
		boolean old = game.settings.oldCombat();
		p.getInventory().clearContent();
		for (Map.Entry<EquipmentSlot, Item> e : Map.of(EquipmentSlot.HEAD, Items.IRON_HELMET, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE, EquipmentSlot.LEGS, Items.IRON_LEGGINGS, EquipmentSlot.FEET, Items.IRON_BOOTS).entrySet()) p.setItemSlot(e.getKey(), firm(e.getValue()));
		Play.put(p, 0, firm(Items.IRON_SWORD));
		Play.put(p, 1, firm(old ? Items.FISHING_ROD : Items.IRON_AXE));
		Play.put(p, 2, firm(Items.BOW));
		Play.put(p, 9, new ItemStack(Items.ARROW, 8));
		Play.put(p, 3, new ItemStack(Items.GOLDEN_APPLE, 2));
		if (!old) p.setItemSlot(EquipmentSlot.OFFHAND, firm(Items.SHIELD));
		Slots.arrange(p);
		if (!Bots.is(p)) for (int slot = 8; slot >= 0; slot--) if (p.getInventory().getItem(slot).isEmpty()) {
			Play.put(p, slot, Lobby.door());
			break;
		}
		game.combat.prepare(p);
		PlayerBackup.heal(p);
		p.inventoryMenu.broadcastChanges();
	}

	private static ItemStack firm(Item item) {
		ItemStack stack = new ItemStack(item);
		stack.set(net.minecraft.core.component.DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
		return stack;
	}

	@Override
	void tick(ServerPlayer p, int now) {
		Fighter f = in.get(p.getUUID());
		if (f == null) {
			if (!inside(p)) return;
			f = new Fighter();
			f.safeUntil = now + SAFE;
			in.put(p.getUUID(), f);
			equip(p);
			return;
		}
		if (!inside(p) && now >= f.safeUntil && lobby.from(p).y > -0.5) {
			leave(p);
			return;
		}
	}

	@Override
	void tick(int now) {
		for (UUID id : List.copyOf(in.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			Fighter f = in.get(id);
			if (p == null) {
				in.remove(id);
				said.remove(id);
			} else if (f.backAt > 0 && now >= f.backAt) {
				f.backAt = 0;
				f.safeUntil = now + SAFE;
				p.setGameMode(GameType.ADVENTURE);
				lobby.put(p, freeSpot(p), lobby.at(LobbyMap.RING_X, 0, LobbyMap.RING_Z));
				equip(p);
			}
		}
		// Nobody has to wait for someone to fight.
		long people = in.keySet().stream().filter(id -> !Bots.is(id)).count();
		if (people == 1 && in.size() == 1) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(in.keySet().iterator().next());
			if (++alone < (game.bots.people().size() == 1 ? SOON : LATER)) return;
			if (!said.containsKey(p.getUUID())) {
				if (asks == null) ask(p);
				else if (game.clock - askedAt > PATIENCE || page != null && game.clock - askedAt > 5 && !Chest.shows(p, page)) says(p, "");
			} else if (guest == null || alone % 100 == 0) invite(said.get(p.getUUID()));
		} else {
			alone = 0;
			asked();
			if (people == 0 && !in.isEmpty() || people != 1 && guest != null) sendAway();
		}
	}

	private static final List<Settings.BotSkill> SKILLS = List.of(Settings.BotSkill.VERY_EASY, Settings.BotSkill.EASY, Settings.BotSkill.NORMAL, Settings.BotSkill.HARD, Settings.BotSkill.INSANE);

	/** How good someone wanted the bot to be the last time, while they have to say it again. Null when they don't. */
	Settings.BotSkill asks(UUID who) {
		return who.equals(asks) ? last.getOrDefault(who, Settings.BotSkill.NORMAL) : null;
	}

	private void ask(ServerPlayer p) {
		asks = p.getUUID();
		askedAt = game.clock;
		if (game.hasMod(p)) {
			game.sendState(p);
			return;
		}
		page = chest -> {
			for (int i = 0; i < SKILLS.size(); i++) {
				Settings.BotSkill skill = SKILLS.get(i);
				ItemStack picture = Chest.picture(Icons.value(skill), Component.literal(skill.label).withStyle(ChatFormatting.AQUA), List.of());
				chest.put(20 + i, skill == asks(p.getUUID()) ? Chest.shining(picture) : picture, () -> says(p, skill.name()));
			}
		};
		Chest.open(p, "Bot difficulty", page);
	}

	/** That's settled, or nobody has to know any more. */
	private void asked() {
		if (asks == null) return;
		ServerPlayer p = game.server.getPlayerList().getPlayer(asks);
		asks = null;
		if (p != null && Chest.shows(p, page)) p.closeContainer();
		page = null;
		if (p != null) game.sendState(p);
	}

	/** Someone picked how good the bot is, or closed the page and gets the usual. It stays that way until they leave. */
	void says(ServerPlayer p, String what) {
		if (!p.getUUID().equals(asks)) return;
		Settings.BotSkill skill = SKILLS.stream().filter(s -> s.name().equals(what)).findFirst().orElse(asks(p.getUUID()));
		said.put(p.getUUID(), skill);
		last.put(p.getUUID(), skill);
		asked();
		invite(skill);
	}

	/** On the floor of it. */
	Vec3 middle() {
		return lobby.at(LobbyMap.RING_X, -LobbyMap.DOWN, LobbyMap.RING_Z);
	}

	/** Whether this bot still has to jump in. */
	boolean awaits(UUID bot) {
		return bot.equals(guest) && !in.containsKey(bot);
	}

	private void invite(Settings.BotSkill skill) {
		ServerPlayer bot = game.bots.someone();
		if (bot == null) {
			game.bots.guests = 1;
			game.bots.fill(game.menus.startSettings());
			bot = game.bots.someone();
		}
		if (bot == null) return;
		Brain brain = game.bots.brain(bot.getUUID());
		brain.asked = skill;
		brain.good(skill.ordinal());
		brain.fresh();
		// It walks in like anyone else. When it got lost on the way, it's just there.
		boolean lost = bot.getUUID().equals(guest);
		guest = bot.getUUID();
		lobby.put(bot, lost ? freeSpot(bot) : lobby.at(LobbyMap.RING_X + LobbyMap.RING + 3, 0, LobbyMap.RING_Z), middle());
	}

	private void sendAway() {
		for (UUID id : List.copyOf(in.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null && Bots.is(p)) leave(p);
		}
		Brain brain = guest == null ? null : game.bots.brain(guest);
		if (brain != null) brain.asked = null;
		guest = null;
		game.bots.guests = 0;
	}

	boolean hurts(ServerPlayer victim, ServerPlayer by) {
		Fighter v = in.get(victim.getUUID()), b = in.get(by.getUUID());
		if (v == null || b == null || by == victim || v.backAt > 0 || b.backAt > 0 || game.clock < v.safeUntil) return false;
		b.safeUntil = 0;
		v.by = by.getUUID();
		v.hitAt = game.clock;
		return true;
	}

	/** Nobody dies in here. They're gone for a second, and whoever got them has all their hearts again. */
	void falls(ServerPlayer p) {
		Fighter f = in.get(p.getUUID());
		p.setHealth(p.getMaxHealth());
		if (f == null || f.backAt > 0) return;
		ServerPlayer by = f.by == null || game.clock - f.hitAt > BLAMED ? null : game.server.getPlayerList().getPlayer(f.by);
		game.arenaLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.8, p.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
		f.streak = 0;
		f.by = null;
		f.backAt = game.clock + GONE;
		game.hud.gone(p, Hud.Line.RUN);
		p.setGameMode(GameType.SPECTATOR);
		Fighter b = by == null ? null : in.get(by.getUUID());
		if (b == null || by == p) return;
		// Bots are there to practice on. Only people count.
		boolean counts = !Bots.is(p) && !Bots.is(by);
		if (counts) b.streak++;
		PlayerBackup.heal(by);
		by.getInventory().add(new ItemStack(Items.GOLDEN_APPLE));
		int arrows = 8 - Play.count(by, s -> s.is(Items.ARROW));
		if (arrows > 0) by.getInventory().add(new ItemStack(Items.ARROW, arrows));
		game.flash(by, Component.literal("You killed " + p.getPlainTextName() + (counts && b.streak >= 2 ? ", " + b.streak + " in a row" : "")).withStyle(ChatFormatting.GREEN));
		game.flash(p, Component.literal(by.getPlainTextName() + " killed you").withStyle(ChatFormatting.RED));
		Game.soundFor(by, SoundEvents.EXPERIENCE_ORB_PICKUP, 1);
		if (counts && b.streak >= 2 && game.records.best(BEST, by.getStringUUID(), by.getPlainTextName(), b.streak)) show();
	}

	@Override
	void leave(ServerPlayer p) {
		Fighter f = in.remove(p.getUUID());
		if (f == null) return;
		said.remove(p.getUUID());
		if (p.getUUID().equals(asks)) asked();
		if (p.isSpectator()) p.setGameMode(GameType.ADVENTURE);
		game.hud.gone(p, Hud.Line.RUN);
		game.combat.clear(p);
		p.removeAllEffects();
		p.setAbsorptionAmount(0);
		PlayerBackup.heal(p);
		p.getInventory().clearContent();
		lobby.carry(p);
		if (lobby.from(p).y < -1) lobby.put(p, lobby.at(LobbyMap.RING_X + LobbyMap.RING + 3, 0, LobbyMap.RING_Z), lobby.at(0, 0, LobbyMap.SQUARE_Z));
	}
}
