package dev.matchpoint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Cards you pick between the rounds of a match. They stay with you until the match is over, and pile up. */
final class Perks {
	enum Rarity {
		COMMON("Common", ChatFormatting.WHITE, 60), RARE("Rare", ChatFormatting.AQUA, 30), EPIC("Epic", ChatFormatting.LIGHT_PURPLE, 10);

		final String label;
		final ChatFormatting color;
		final int weight;

		Rarity(String label, ChatFormatting color, int weight) {
			this.label = label;
			this.color = color;
			this.weight = weight;
		}
	}

	private record Change(Holder<Attribute> attribute, double each, Operation operation) {
	}

	private static Change plus(Holder<Attribute> attribute, double each) {
		return new Change(attribute, each, Operation.ADD_VALUE);
	}

	private static Change times(Holder<Attribute> attribute, double each) {
		return new Change(attribute, each, Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Every card there is. The number says how often one player can have it. */
	enum Card {
		THICK(Rarity.COMMON, 5, "Thick skin", "2 more hearts.", plus(Attributes.MAX_HEALTH, 4)),
		QUICK(Rarity.COMMON, 4, "Quick feet", "You run 10% faster.", times(Attributes.MOVEMENT_SPEED, 0.1)),
		HANDS(Rarity.COMMON, 5, "Heavy hands", "Your hits do 12% more damage.", times(Attributes.ATTACK_DAMAGE, 0.12)),
		NIMBLE(Rarity.COMMON, 3, "Fast hands", "You swing 20% faster.", times(Attributes.ATTACK_SPEED, 0.2)),
		SPRINGY(Rarity.COMMON, 2, "Springy legs", "You jump higher and take half the fall damage.", times(Attributes.JUMP_STRENGTH, 0.25), times(Attributes.FALL_DAMAGE_MULTIPLIER, -0.5)),
		LONG(Rarity.COMMON, 3, "Long arms", "You hit from almost a block further.", plus(Attributes.ENTITY_INTERACTION_RANGE, 0.8)),
		ROOTED(Rarity.COMMON, 2, "Rooted", "Hits hardly push you.", plus(Attributes.KNOCKBACK_RESISTANCE, 0.4)),
		SLIM(Rarity.COMMON, 2, "Slim", "You're smaller and harder to hit.", times(Attributes.SCALE, -0.15)),
		CLIMBER(Rarity.COMMON, 1, "Mountain goat", "You walk up blocks without jumping.", plus(Attributes.STEP_HEIGHT, 0.6)),
		LUNCH(Rarity.COMMON, 3, "Packed lunch", "2 golden apples every round."),
		PEARLS(Rarity.COMMON, 3, "Pocket pearls", "2 ender pearls every round."),
		QUIVER(Rarity.COMMON, 2, "Full quiver", "A bow and 16 arrows every round."),

		LEECH(Rarity.RARE, 3, "Leech", "You heal 15% of the damage you do."),
		PRICKLY(Rarity.RARE, 3, "Prickly", "Melee attackers take 20% of their damage."),
		EMBER(Rarity.RARE, 2, "Ember fists", "1 in 4 hits sets them on fire."),
		COLD(Rarity.RARE, 2, "Cold touch", "1 in 4 hits slows them down."),
		WIND(Rarity.RARE, 1, "Second wind", "At 3 hearts you heal 4, once per life."),
		FRESH(Rarity.RARE, 2, "Fresh start", "4 golden hearts at the start of every life."),
		RUSH(Rarity.RARE, 2, "Rush", "Kills give you speed and healing for 6 seconds."),
		SMOKE(Rarity.RARE, 1, "Smoke bomb", "Kills make you invisible for 5 seconds."),
		DASH(Rarity.RARE, 1, "Dash", "Tap sneak twice to dash forward."),
		MAGPIE(Rarity.RARE, 2, "Magpie", "Kills give you a random item."),

		AIR(Rarity.EPIC, 1, "Air step", "You can jump again in the air."),
		CAT(Rarity.EPIC, 2, "Nine lives", "1 extra life, or 3 hearts if you always respawn."),
		BANG(Rarity.EPIC, 1, "Last laugh", "You blow up when you die."),
		HUGE(Rarity.EPIC, 1, "Huge", "6 more hearts, but you're bigger and slower.", times(Attributes.SCALE, 0.35), plus(Attributes.MAX_HEALTH, 12), times(Attributes.MOVEMENT_SPEED, -0.08)),
		FINISH(Rarity.EPIC, 1, "Finisher", "50% more damage to anyone under 4 hearts."),
		PHOENIX(Rarity.EPIC, 1, "Phoenix", "Survive a deadly hit with half your health, once per round.");

		final Rarity rarity;
		final int most;
		final String label;
		final String about;
		private final List<Change> changes;

		Card(Rarity rarity, int most, String label, String about, Change... changes) {
			this.rarity = rarity;
			this.most = most;
			this.label = label;
			this.about = about;
			this.changes = List.of(changes);
		}

		private Identifier id() {
			return Matchpoint.id("card_" + name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	private final Game game;
	private final Map<UUID, Map<Card, Integer>> owned = new HashMap<>();
	private final Map<UUID, List<Card>> offered = new HashMap<>();
	/** Once a life, and once a round. */
	private final Set<UUID> winded = new HashSet<>();
	private final Set<UUID> risen = new HashSet<>();
	private int opensAt = -1;
	private boolean extra;

	Perks(Game game) {
		this.game = game;
	}

	/** A new match starts with nothing. */
	void clear() {
		owned.clear();
		offered.clear();
		opensAt = -1;
	}

	void newRound() {
		winded.clear();
		risen.clear();
		offered.clear();
		opensAt = -1;
	}

	int count(UUID id, Card card) {
		return owned.getOrDefault(id, Map.of()).getOrDefault(card, 0);
	}

	boolean has(UUID id, Card card) {
		return count(id, card) > 0;
	}

	boolean anyone(Card card) {
		return owned.values().stream().anyMatch(cards -> cards.containsKey(card));
	}

	int total(UUID id) {
		return owned.getOrDefault(id, Map.of()).values().stream().mapToInt(i -> i).sum();
	}

	// Picking

	/** Deals three cards to everyone who gets some after this round. */
	void deal(List<Contestant> to) {
		offered.clear();
		for (Contestant c : to) {
			List<Card> three = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				Card card = draw(c.id, three);
				if (card != null) three.add(card);
			}
			if (!three.isEmpty()) offered.put(c.id, three);
		}
		// Bots take what they like at once, so nobody waits for them.
		for (UUID id : List.copyOf(offered.keySet())) {
			ServerPlayer p = Bots.is(id) ? game.server.getPlayerList().getPlayer(id) : null;
			if (p != null) take(p, offered.get(id).get(game.random().nextInt(offered.get(id).size())), false);
		}
		// The results come first, the cards a moment later.
		opensAt = 50;
	}

	private Card draw(UUID id, List<Card> not) {
		List<Card> choices = Arrays.stream(Card.values()).filter(c -> !not.contains(c) && count(id, c) < c.most && useful(c)).toList();
		int all = choices.stream().mapToInt(c -> c.rarity.weight).sum();
		if (all == 0) return null;
		int at = game.random().nextInt(all);
		for (Card card : choices) {
			at -= card.rarity.weight;
			if (at < 0) return card;
		}
		return choices.getLast();
	}

	/** Things to carry mean nothing when the goal hands everything out. */
	private boolean useful(Card card) {
		boolean own = game.settings.goal.ownGear();
		return switch (card) {
			case LUNCH, PEARLS, QUIVER, MAGPIE -> !own;
			default -> true;
		};
	}

	boolean waiting() {
		return !offered.isEmpty();
	}

	boolean waiting(UUID id) {
		return offered.containsKey(id);
	}

	void tickBreak() {
		if (opensAt > 0 && --opensAt == 0) for (UUID id : List.copyOf(offered.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null) show(p);
		}
	}

	/** The next round is about to start: whoever didn't choose gets one of theirs. */
	void settle() {
		for (UUID id : List.copyOf(offered.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			List<Card> three = offered.get(id);
			if (p == null) offered.remove(id);
			else take(p, three.get(game.random().nextInt(three.size())), true);
		}
	}

	private static MutableComponent named(Card card) {
		return Component.literal(card.label).withStyle(card.rarity.color);
	}

	/** Their three cards, big on the screen, and in chat for whoever closes it. */
	void show(ServerPlayer p) {
		List<Card> three = offered.get(p.getUUID());
		if (three == null) return;
		MutableComponent line = Component.literal("Pick a card: ").withStyle(ChatFormatting.GOLD);
		List<ActionButton> actions = new ArrayList<>();
		List<DialogBody> body = new ArrayList<>();
		body.add(Menus.text("You keep it for the whole match.", ChatFormatting.GRAY));
		for (int i = 0; i < three.size(); i++) {
			Card card = three.get(i);
			int number = i + 1;
			int have = count(p.getUUID(), card);
			body.add(Menus.text(card.label + " (" + card.rarity.label.toLowerCase(java.util.Locale.ROOT) + "): " + card.about + (have > 0 ? " You have " + have + "." : ""), card.rarity.color));
			actions.add(Menus.action(named(card), card.about, Menus.WIDE_BUTTON, "card:" + number));
			line.append(Component.literal("[" + card.label + "]").withStyle(s -> s.withColor(card.rarity.color).withClickEvent(new ClickEvent.RunCommand("/mp card " + number)).withHoverEvent(new HoverEvent.ShowText(Component.literal(card.about))))).append(" ");
		}
		p.sendSystemMessage(line);
		Menus.show(p, "Pick a card", body, List.of(), actions, Menus.action("Later", "You can still pick in chat.", "close"), false);
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f);
	}

	/** The three cards someone can pick from, by name. */
	List<String> names(ServerPlayer p) {
		return offered.getOrDefault(p.getUUID(), List.of()).stream().map(c -> c.label).toList();
	}

	/** For a click or /mp card: gives back what went wrong, or null. */
	String pick(ServerPlayer p, int number) {
		List<Card> three = offered.get(p.getUUID());
		if (three == null) return "You can't pick a card right now. You get them between rounds.";
		if (number < 1 || number > three.size()) return "Pick a card from 1 to " + three.size() + ".";
		take(p, three.get(number - 1), false);
		return null;
	}

	private void take(ServerPlayer p, Card card, boolean forThem) {
		offered.remove(p.getUUID());
		owned.computeIfAbsent(p.getUUID(), id -> new EnumMap<>(Card.class)).merge(card, 1, Integer::sum);
		p.sendSystemMessage(Component.literal(forThem ? "Time's up, so you got " : "You picked ").withStyle(ChatFormatting.GRAY).append(named(card)).append(Component.literal(". " + card.about).withStyle(ChatFormatting.GRAY)));
		for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (o != p) o.sendSystemMessage(Component.literal(p.getPlainTextName() + " has ").withStyle(ChatFormatting.DARK_GRAY).append(named(card).withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal(card.about))))));
		Game.soundFor(p, card.rarity == Rarity.EPIC ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value() : SoundEvents.PLAYER_LEVELUP, 1.4f);
		p.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 10 + 20 * card.rarity.ordinal(), 0.4, 0.6, 0.4, 0.2);
	}

	/** For /mp cards: what someone has. */
	void tell(ServerPlayer p) {
		Map<Card, Integer> mine = owned.getOrDefault(p.getUUID(), Map.of());
		if (mine.isEmpty()) {
			p.sendSystemMessage(Component.literal("You have no cards yet. You pick them between rounds.").withStyle(ChatFormatting.GRAY));
			return;
		}
		p.sendSystemMessage(Component.literal("Your cards").withStyle(ChatFormatting.GOLD));
		mine.forEach((card, count) -> p.sendSystemMessage(Component.literal(" ").append(named(card)).append(Component.literal((count > 1 ? " x" + count : "") + "  " + card.about).withStyle(ChatFormatting.GRAY))));
	}

	/** In one line, for hovering over a name. */
	String line(UUID id) {
		return String.join(", ", owned.getOrDefault(id, Map.of()).entrySet().stream().map(e -> e.getKey().label + (e.getValue() > 1 ? " x" + e.getValue() : "")).toList());
	}

	// What they do

	/** Everything that changes who they are. */
	void prepare(Contestant c, ServerPlayer p) {
		winded.remove(c.id);
		Map<Card, Integer> mine = owned.getOrDefault(c.id, Map.of());
		for (Card card : Card.values()) for (Change change : card.changes) Game.setModifier(p, change.attribute, card.id(), change.each * mine.getOrDefault(card, 0), change.operation);
		Game.setModifier(p, Attributes.MAX_HEALTH, Card.CAT.id(), game.settings.usesLives() ? 0 : mine.getOrDefault(Card.CAT, 0) * 6, Operation.ADD_VALUE);
		int fresh = mine.getOrDefault(Card.FRESH, 0);
		if (fresh > 0) p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, fresh * 2 - 1, false, false));
	}

	static void clear(ServerPlayer p) {
		for (Card card : Card.values()) for (Change change : card.changes) Game.setModifier(p, change.attribute, card.id(), 0, change.operation);
		Game.setModifier(p, Attributes.MAX_HEALTH, Card.CAT.id(), 0, Operation.ADD_VALUE);
	}

	int extraLives(UUID id) {
		return game.settings.usesLives() ? count(id, Card.CAT) : 0;
	}

	/** What they carry into the fight on top. */
	void equip(Contestant c, ServerPlayer p) {
		if (game.settings.goal.ownGear()) return;
		int lunch = count(c.id, Card.LUNCH), pearls = count(c.id, Card.PEARLS), quiver = count(c.id, Card.QUIVER);
		if (lunch > 0) Game.hand(p, new ItemStack(Items.GOLDEN_APPLE, lunch * 2));
		if (pearls > 0) Game.hand(p, new ItemStack(Items.ENDER_PEARL, pearls * 2));
		if (quiver > 0) {
			if (!p.getInventory().hasAnyMatching(s -> s.is(Items.BOW))) Game.hand(p, new ItemStack(Items.BOW));
			Game.hand(p, new ItemStack(Items.ARROW, quiver * 16));
		}
	}

	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
		if (extra || amount <= 0) return;
		if (has(by.id, Card.LEECH) && attacker.isAlive()) attacker.heal(amount * 0.15f * count(by.id, Card.LEECH));
		if (has(by.id, Card.EMBER) && game.random().nextInt(4) < count(by.id, Card.EMBER)) victim.igniteForSeconds(4);
		if (has(by.id, Card.COLD) && game.random().nextInt(4) < count(by.id, Card.COLD)) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
		extra = true;
		try {
			if (has(by.id, Card.FINISH) && victim.isAlive() && victim.getHealth() <= 8) {
				Play.exposed(victim);
				victim.hurtServer(victim.level(), victim.damageSources().playerAttack(attacker), amount * 0.5f);
			}
			if (has(c.id, Card.PRICKLY) && attacker.isAlive() && attacker.distanceToSqr(victim) < 25) attacker.hurtServer(attacker.level(), attacker.damageSources().thorns(victim), amount * 0.2f * count(c.id, Card.PRICKLY));
		} finally {
			extra = false;
		}
	}

	void onKill(Contestant c, ServerPlayer killer) {
		if (has(c.id, Card.RUSH)) {
			killer.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, count(c.id, Card.RUSH) - 1));
			killer.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, count(c.id, Card.RUSH)));
		}
		if (has(c.id, Card.SMOKE)) {
			killer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, false, false));
			killer.level().sendParticles(ParticleTypes.POOF, killer.getX(), killer.getY() + 1, killer.getZ(), 25, 0.4, 0.6, 0.4, 0.02);
		}
		if (!game.settings.goal.ownGear()) for (int i = 0; i < count(c.id, Card.MAGPIE); i++) {
			ItemStack item = game.itemRules.randomItem(killer.getRandom(), killer.registryAccess());
			if (!item.isEmpty()) Game.hand(killer, item);
		}
	}

	void onDeath(Contestant c, ServerPlayer p) {
		if (has(c.id, Card.BANG)) p.level().explode(p, p.getX(), p.getY() + 0.5, p.getZ(), 2.6f, Level.ExplosionInteraction.NONE);
	}

	/** What would have been the end leaves them standing, once a round. */
	boolean saves(Contestant c, ServerPlayer p) {
		if (!has(c.id, Card.PHOENIX) || p.getY() < p.level().getMinY() || !risen.add(c.id)) return false;
		p.setHealth(p.getMaxHealth() / 2);
		c.safeUntil = game.clock + 30;
		p.level().sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 1, p.getZ(), 60, 0.5, 0.8, 0.5, 0.1);
		game.broadcast(Component.literal(c.name + " rises from the ashes!").withStyle(ChatFormatting.GOLD));
		game.sound(SoundEvents.TOTEM_USE, 1);
		return true;
	}

	void tick() {
		if (owned.isEmpty() || game.clock % 4 != 0) return;
		game.eachFighter((c, p) -> {
			if (!has(c.id, Card.WIND) || p.getHealth() > 6 || p.getHealth() <= 0 || p.getMaxHealth() <= 6 || !winded.add(c.id)) return;
			p.heal(8);
			game.flash(p, Component.literal("Second wind!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			p.level().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.5, p.getZ(), 6, 0.4, 0.4, 0.4, 0);
		});
	}

	/** For the tests. */
	List<String> cards(UUID id) {
		return offered.getOrDefault(id, List.of()).stream().map(Enum::name).toList();
	}

	void give(UUID id, String card) {
		owned.computeIfAbsent(id, i -> new EnumMap<>(Card.class)).merge(Card.valueOf(card), 1, Integer::sum);
	}
}
