package dev.onebrain;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One round of One Brain. There is at most one at a time, and when there is none the mod does nothing. */
public final class Game {
	private static volatile @Nullable Game current;
	/** From the last game, for the menu. */
	private static List<ReportCard.Award> lastAwards = List.of();
	private boolean swingCounted;

	public final MinecraftServer server;
	/** Whose character everyone shares. Always the first player. */
	public final UUID body;
	final Random random = new Random();
	final Map<UUID, Rider> riders = new ConcurrentHashMap<>();
	final ReportCard card = new ReportCard();
	final SwapClock clock = new SwapClock(random);
	final Fun fun = new Fun(this);
	private final Votes votes = new Votes();
	private final List<UUID> players = new ArrayList<>();
	private final Map<UUID, String> names = new ConcurrentHashMap<>();
	private Settings settings;
	private List<Role> roles;
	private int[] turn;
	private Net.@Nullable Drive sent;
	private int ticks;
	private boolean swapSoon;
	private boolean bodyDead;

	private Game(ServerPlayer body, List<ServerPlayer> friends, Settings settings) {
		this.server = body.level().getServer();
		this.body = body.getUUID();
		this.settings = settings;
		players.add(this.body);
		friends.forEach(f -> players.add(f.getUUID()));
		names.put(this.body, body.getPlainTextName());
		friends.forEach(f -> names.put(f.getUUID(), f.getPlainTextName()));
		roles = Roles.of(players.size());
		turn = Turns.first(players.size(), random);
	}

	public static @Nullable Game current() {
		return current;
	}

	/** The friend this is, or null for everyone and everything else. */
	static @Nullable Rider rider(Object entity) {
		Game game = current;
		if (game == null || !(entity instanceof ServerPlayer player)) {
			return null;
		}
		Rider rider = game.riders.get(player.getUUID());
		return rider != null && rider.player == player && rider.attached ? rider : null;
	}

	public static boolean isRider(Object entity) {
		return rider(entity) != null;
	}

	public static boolean isBody(ServerPlayer player) {
		Game game = current;
		return game != null && game.body.equals(player.getUUID());
	}

	// Starting and stopping.

	/** Returns what went wrong, or null. */
	public static @Nullable String start(ServerPlayer body, List<ServerPlayer> friends, Settings settings) {
		if (current != null) {
			return "A game is already going";
		}
		if (!Net.has(body, Net.Drive.TYPE)) {
			return "Whoever starts the game needs the mod";
		}
		if (friends.size() != settings.players - 1) {
			int missing = settings.players - 1 - friends.size();
			return missing > 0 ? "Need " + missing + " more player" + (missing == 1 ? "" : "s") + " for the " + settings.players + " player version" : "Too many players picked";
		}
		if (!body.isAlive() || friends.stream().anyMatch(f -> !f.isAlive())) {
			return "Someone is dead. Respawn first";
		}
		if (body.isSpectator()) {
			return "The body can't be in spectator mode";
		}
		begin(body, friends, settings);
		return null;
	}

	static Game begin(ServerPlayer body, List<ServerPlayer> friends, Settings settings) {
		Game game = new Game(body, friends, settings);
		current = game;
		for (ServerPlayer friend : friends) {
			game.riders.put(friend.getUUID(), new Rider(friend, body));
		}
		LookFeed.start(game);
		game.clock.restart(settings);
		game.newRound(body, false);
		OneBrain.LOG.info("Started with {} players", game.players.size());
		Net.statusToAll(game.server);
		return game;
	}

	/** Everyone gets their own things back and sees the report card. */
	public void stop(@Nullable String why) {
		if (current != this) {
			return;
		}
		LookFeed.end();
		ServerPlayer b = body();
		if (b != null) {
			fun.end(b);
		}
		if (why != null) {
			tellAll(Component.literal(why).withStyle(ChatFormatting.GOLD));
			report();
		}
		lastAwards = card.awards();
		for (Rider rider : riders.values()) {
			rider.restore();
			Net.send(rider.player, Net.State.OFF);
		}
		riders.clear();
		current = null;
		if (b != null) {
			Net.send(b, Net.State.OFF);
		}
		Net.statusToAll(server);
	}

	static List<ReportCard.Award> awards() {
		Game game = current;
		return game == null ? lastAwards : game.card.awards();
	}

	void report() {
		List<ReportCard.Award> awards = card.awards();
		tellAll(Component.literal("--- Report Card ---").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		if (awards.isEmpty()) {
			tellAll(Component.literal("Nothing went wrong. Suspicious.").withStyle(ChatFormatting.GRAY));
		}
		for (ReportCard.Award award : awards) {
			tellAll(Component.literal(award.title() + ": ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(award.winner()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
					.append(Component.literal(" (" + award.why() + ")").withStyle(ChatFormatting.GRAY)));
		}
	}

	/** Called while they're still here, just before the server forgets them. */
	void onLeave(ServerPlayer player) {
		if (player.getUUID().equals(body)) {
			stop("The body left, so the game is over.");
			return;
		}
		Rider rider = riders.get(player.getUUID());
		if (rider == null || rider.player != player) {
			return;
		}
		rider.drop();
		riders.remove(player.getUUID());
		if (riders.isEmpty()) {
			stop("Everyone else left, so the game is over.");
			return;
		}
		tellAll(Component.literal(player.getPlainTextName() + " left. The body is frozen and safe until they're back. ").withStyle(ChatFormatting.YELLOW)
				.append(command("[Go on without them]", "/onebrain continue")));
		Net.statusToAll(server);
	}

	/** Someone's missing, so nothing moves and nothing hurts. */
	public boolean frozen() {
		return riders.size() < players.size() - 1;
	}

	/** Drops whoever is missing and deals the roles again for fewer players. */
	public @Nullable String goOn() {
		if (!frozen()) {
			return "Nobody is missing";
		}
		players.removeIf(id -> !id.equals(body) && !riders.containsKey(id));
		roles = Roles.of(players.size());
		turn = Turns.first(players.size(), random);
		ServerPlayer b = body();
		if (b != null) {
			clock.restart(settings);
			newRound(b, true);
		}
		return null;
	}

	// Who has what.

	@Nullable ServerPlayer body() {
		return server.getPlayerList().getPlayer(body);
	}

	public List<UUID> players() {
		return List.copyOf(players);
	}

	public Settings settings() {
		return settings;
	}

	/** New settings take hold straight away. The number of players stays as it is until the next game. */
	public void settings(Settings next) {
		boolean timing = next.switchSeconds != settings.switchSeconds || next.randomTiming != settings.randomTiming;
		next.players = players.size();
		settings = next;
		if (timing) {
			clock.restart(settings);
		}
		ServerPlayer b = body();
		if (b != null) {
			fun.changed(b);
			tellState();
		}
	}

	public Role role(UUID who) {
		int seat = players.indexOf(who);
		return seat < 0 ? null : roles.get(turn[seat]);
	}

	public boolean has(UUID who, Part part) {
		Role role = role(who);
		return role != null && role.parts().contains(part);
	}

	public UUID owner(Part part) {
		for (UUID id : players) {
			if (has(id, part)) {
				return id;
			}
		}
		throw new IllegalStateException("Nobody has " + part);
	}

	String name(UUID who) {
		return names.getOrDefault(who, "?");
	}

	ReportCard.Marks marks(UUID who) {
		return card.of(who, name(who));
	}

	private @Nullable Rider holder(Part part) {
		return riders.get(owner(part));
	}

	/** Chests and other screens open for whoever has the inventory. */
	public static ServerPlayer menuOwner(ServerPlayer player) {
		if (!isBody(player)) {
			return player;
		}
		Rider rider = current.holder(Part.INVENTORY);
		return rider == null ? player : rider.player;
	}

	/** Deals exact roles, for tests. */
	void deal(int... roleNumbers) {
		turn = roleNumbers.clone();
		newRound(body(), true);
	}

	// Swapping.

	public void swap(String why) {
		ServerPlayer b = body();
		if (b == null || frozen()) {
			return;
		}
		turn = Turns.next(turn, settings.randomOrder, random);
		clock.restart(settings);
		if (why != null) {
			tellAll(Component.literal(why).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		newRound(b, true);
	}

	private void newRound(ServerPlayer b, boolean swapped) {
		swapSoon = false;
		votes.clear();
		sent = null;
		if (b.containerMenu != b.inventoryMenu) {
			b.closeContainer();
		}
		for (Rider rider : riders.values()) {
			rider.inputs.clear();
			rider.closeMenus();
		}
		for (UUID id : players) {
			marks(id);
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				continue;
			}
			boolean mystery = settings.has(Extra.MYSTERY_ROLES);
			Role role = role(id);
			title(player, mystery ? Component.literal("???").withStyle(ChatFormatting.LIGHT_PURPLE) : Component.literal(role.name()).withColor(role.color()),
					Component.literal(mystery ? "Press things and find out" : role.shortControls()).withStyle(ChatFormatting.GRAY), 40);
			sound(player, SoundEvents.PLAYER_LEVELUP, 1.4F);
		}
		fun.onRound(b, swapped);
		tellState();
	}

	private void tellState() {
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				Role role = role(id);
				boolean mystery = settings.has(Extra.MYSTERY_ROLES);
				StringBuilder others = new StringBuilder();
				for (UUID other : players) {
					if (!other.equals(id) && !mystery) {
						others.append(others.isEmpty() ? "" : "\n").append(role(other).name()).append(": ").append(name(other));
					}
				}
				Net.send(player, new Net.State(true, id.equals(body), role.mask(), mystery ? "???" : role.name(), mystery ? 0xFF55FF : role.color(),
						mystery ? "" : role.controls(), others.toString(), clock.seconds(), frozen()));
			}
		}
	}

	public @Nullable String mutiny(ServerPlayer player) {
		if (role(player.getUUID()) == null) {
			return "You're not in a game";
		}
		if (!settings.has(Extra.MUTINY)) {
			return "Mutiny is turned off";
		}
		if (frozen()) {
			return "Wait until everyone's back";
		}
		if (!votes.add(player.getUUID())) {
			return "You already voted";
		}
		marks(player.getUUID()).mutinies++;
		if (votes.passed(players.size())) {
			swap("Mutiny! Roles swapped.");
		} else {
			tellAll(Component.literal(name(player.getUUID()) + " wants a mutiny! (" + votes.count() + " of " + Votes.needed(players.size()) + ") ").withStyle(ChatFormatting.RED)
					.append(command("[Join in]", "/onebrain mutiny")));
		}
		return null;
	}

	// What happens to the body.

	void onHurt(ServerPlayer b, DamageSource source, float taken) {
		for (Rider rider : riders.values()) {
			rider.player.connection.send(new ClientboundHurtAnimationPacket(rider.player));
			sound(rider.player, SoundEvents.PLAYER_HURT, 1);
		}
		marks(owner(Part.WALK)).drivingDamage += taken;
		fun.onHurt(source, taken);
		if (settings.has(Extra.SWAP_WHEN_HURT) && taken >= 6 && b.isAlive()) {
			swapSoon = true;
		}
	}

	void onDeath(DamageSource source) {
		boolean driving = source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_DROWNING);
		UUID guilty = owner(driving ? Part.WALK : Part.ATTACK);
		marks(guilty).deaths++;
		tellAll(Component.literal("You all died. " + name(guilty) + (driving ? " was walking." : " was meant to be fighting.")).withStyle(ChatFormatting.RED));
		bodyDead = true;
	}

	void onDragonDead() {
		tellAll(Component.literal("The dragon is dead! One brain was enough.").withStyle(ChatFormatting.GOLD));
		report();
	}

	/** Someone threw the held item away. */
	void onDrop(ServerPlayer player) {
		UUID who = isBody(player) ? owner(Part.INVENTORY) : player.getUUID();
		marks(who).drops++;
		fun.onDrop();
	}

	void onHit() {
		ReportCard.Marks marks = marks(owner(Part.ATTACK));
		marks.hits++;
		marks.swings++;
		swingCounted = true;
	}

	/** The swing of a hit arrives right after the hit, and is already counted. */
	void onPunch(boolean atNothing) {
		if (!swingCounted && atNothing) {
			marks(owner(Part.ATTACK)).swings++;
		}
		swingCounted = false;
	}

	/** The hotbar moved, by whoever is allowed to. */
	void slot(ServerPlayer from, int slot) {
		ServerPlayer b = body();
		if (b != null && b != from) {
			b.getInventory().setSelectedSlot(slot);
			b.connection.send(new ClientboundSetHeldSlotPacket(slot));
		}
		for (Rider rider : riders.values()) {
			if (rider.player != from) {
				rider.slot(slot);
			}
		}
	}

	// Every tick.

	void tick() {
		ServerPlayer b = body();
		if (b == null) {
			return;
		}
		ticks++;
		if (frozen()) {
			returning(b);
		}
		boolean frozen = frozen();
		boolean using = b.isUsingItem();
		if (b.isAlive()) {
			if (bodyDead) {
				bodyDead = false;
				sent = null;
				fun.onRespawn(b);
				if (settings.swapOnDeath) {
					swapSoon = true;
				}
			}
			for (Rider rider : riders.values()) {
				rider.tick(b);
				rider.inputs.tick(using);
			}
			if (!frozen) {
				fun.tick(b);
			}
		}
		aim(b);
		drive(b, frozen);
		if (!frozen && b.isAlive()) {
			time(b);
		}
		if (ticks % 20 == 0) {
			bar(frozen);
		}
	}

	/** Anyone who left and came back slips straight back in. */
	private void returning(ServerPlayer b) {
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (!id.equals(body) && !riders.containsKey(id) && player != null && player.isAlive() && player.connection.hasClientLoaded() && b.isAlive()) {
				riders.put(id, new Rider(player, b));
				tellAll(Component.literal(name(id) + " is back!").withStyle(ChatFormatting.GREEN));
				sent = null;
				tellState();
				Net.statusToAll(server);
			}
		}
	}

	private void time(ServerPlayer b) {
		int count = clock.countdown(settings);
		if (count > 0) {
			for (UUID id : players) {
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				if (player != null) {
					title(player, Component.literal(String.valueOf(count)).withStyle(count <= 3 ? ChatFormatting.RED : ChatFormatting.YELLOW),
							Component.literal("Swapping roles").withStyle(ChatFormatting.GRAY), 15);
					sound(player, SoundEvents.NOTE_BLOCK_HAT, count <= 3 ? 1.5F : 1);
				}
			}
		}
		if (clock.tick()) {
			swap(null);
		} else if (swapSoon) {
			swap(b.isAlive() ? "Everyone swap!" : null);
		}
	}

	/** Points every friend's view where the head is looking. */
	private void aim(ServerPlayer b) {
		Rider head = holder(Part.LOOK);
		ServerPlayer eyes = head == null ? b : head.player;
		for (Rider rider : riders.values()) {
			if (rider == head) {
				rider.look.rest();
			} else if (Net.has(rider.player, Net.Look.TYPE)) {
				rider.look.rest();
				ServerPlayer p = rider.player;
				if (p.getYRot() != eyes.getYRot() || p.getXRot() != eyes.getXRot()) {
					Net.send(p, new Net.Look(eyes.getYRot(), eyes.getXRot()));
				}
			} else {
				rider.look.aim(eyes.getYRot(), eyes.getXRot(), rider.player.getYRot(), rider.player.getXRot());
			}
		}
	}

	/** Sends the body's own game everything the friends are pressing. */
	private void drive(ServerPlayer b, boolean frozen) {
		Input walk = moves(Part.WALK);
		Input sprint = moves(Part.SPRINT);
		Input jump = moves(Part.JUMP);
		Input sneak = moves(Part.SNEAK);
		Input move = frozen ? Input.EMPTY : new Input(walk.forward(), walk.backward(), walk.left(), walk.right(), jump.jump(), sneak.shift(), sprint.sprint());
		Rider attacker = holder(Part.ATTACK);
		Rider user = holder(Part.USE);
		Rider head = holder(Part.LOOK);
		int attacks = attacker == null ? 0 : attacker.inputs.takeAttackClicks();
		int uses = user == null ? 0 : user.inputs.takeUseClicks();
		Net.Drive next = new Net.Drive(move, frozen ? 0 : attacks, !frozen && attacker != null && attacker.inputs.attackHeld(),
				frozen ? 0 : uses, !frozen && user != null && user.inputs.useHeld(),
				head != null, head == null ? 0 : head.player.getYRot(), head == null ? 0 : head.player.getXRot(),
				fun.flags(), fun.wander(), frozen);
		if (!next.equals(sent) || next.attacks() > 0 || next.uses() > 0) {
			sent = next;
			Net.send(b, next);
		}
	}

	private Input moves(Part part) {
		Rider rider = holder(part);
		return rider == null ? Input.EMPTY : rider.inputs.move;
	}

	/** The line above the hotbar. Friends with the mod have a proper display instead. */
	private void bar(boolean frozen) {
		int seconds = clock.seconds();
		String when = frozen ? "Waiting for everyone" : seconds < 0 ? "No swapping" : settings.randomTiming ? "Swap: any time now" : "Swap in " + seconds / 60 + ":" + String.format("%02d", seconds % 60);
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				continue;
			}
			if (Net.has(player, Net.Time.TYPE)) {
				Net.send(player, new Net.Time(when));
				continue;
			}
			Role role = role(id);
			MutableComponent line = settings.has(Extra.MYSTERY_ROLES) ? Component.literal("???").withStyle(ChatFormatting.LIGHT_PURPLE)
					: Component.literal(role.name()).withColor(role.color()).append(Component.literal(": " + role.controls()).withStyle(ChatFormatting.WHITE));
			player.sendOverlayMessage(line.append(Component.literal("  |  " + when).withStyle(ChatFormatting.GRAY)));
		}
	}

	// Telling people things.

	void tellAll(Component message) {
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				player.sendSystemMessage(message);
			}
		}
	}

	static Component command(String label, String command) {
		return Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(command)));
	}

	void titleAll(Component title, Component subtitle, int stay) {
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				title(player, title, subtitle, stay);
			}
		}
	}

	private static void title(ServerPlayer player, Component title, Component subtitle, int stay) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(0, stay, 10));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
	}

	void soundAll(SoundEvent sound, float pitch) {
		for (UUID id : players) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				sound(player, sound, pitch);
			}
		}
	}

	static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
		sound(player, Holder.direct(sound), pitch);
	}

	static void sound(ServerPlayer player, Holder<SoundEvent> sound, float pitch) {
		player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, player.getX(), player.getEyeY(), player.getZ(), 0.7F, pitch, player.getRandom().nextLong()));
	}

	static boolean near(Entity a, Entity b) {
		return a.level() == b.level() && a.distanceToSqr(b) < 64;
	}
}
