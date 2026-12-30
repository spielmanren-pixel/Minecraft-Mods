package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The rules of one way to play. Every goal that came with 4.0 is one of these: it says what everyone gets, what a hit
 * does, when someone is out and who wins, and {@link Game} does the rest. Older goals live in Game and {@link Goals}.
 */
abstract class Play {
	/** What makes someone bigger or smaller for a goal. */
	static final Identifier SIZE = Matchpoint.id("goal_size");
	final Game game;

	Play(Game game) {
		this.game = game;
	}

	/** The rules for a goal, or null for the ones the game knows by itself. */
	static Play of(Settings.Goal goal, Game game) {
		return switch (goal) {
			case ONE_SHOT -> new OneShot(game);
			case ZONES -> new Zones(game);
			case SMASH -> new Shoves.Smash(game);
			case SUMO -> new Shoves.Sumo(game);
			case SPLEEF -> new Floors.Spleef(game);
			case CRUMBLE -> new Floors.Crumble(game);
			case COLORS -> new Floors.Colors(game);
			case PAINT -> new Paint(game);
			case RISING -> new Rising(game);
			case BUILD -> new Build(game);
			case FREEZE -> new Freeze(game);
			case DISGUISE -> new Disguise(game);
			case MYSTERY -> new Mystery(game);
			case BOSS -> new Boss(game);
			case BEDWARS -> new BedWars(game);
			case SKYWARS -> new SkyWars(game);
			case BRIDGE -> new Bridges(game);
			case SOCCER -> new Soccer(game);
			case DODGEBALL -> new Dodge(game);
			case BOATS -> new Boats(game);
			case LASER -> new Lasers(game);
			case ANVILS -> new Anvils(game);
			case SIMON -> new Simon(game);
			case GLASS -> new Glass(game);
			default -> null;
		};
	}

	/** Up a wall, for whoever walks into it. Sneaking lets go. */
	static void climb(ServerPlayer p) {
		if (p.isShiftKeyDown() || p.isPassenger() || p.getAbilities().flying || !p.getLastClientInput().forward()) return;
		Vec3 look = p.getLookAngle();
		// Something as high as a step doesn't count, or stairs would throw everyone into the air. But once they climb,
		// they go on until their feet are over the edge.
		double flat = Math.max(0.01, look.horizontalDistance());
		var reach = p.getBoundingBox().move(look.x / flat * 0.14, 0, look.z / flat * 0.14).setMinY(p.getY() + (p.onGround() ? 0.7 : 0.02));
		if (p.level().noCollision(p, reach)) return;
		push(p, look.x * 0.08, 0.24, look.z * 0.08);
		p.resetFallDistance();
	}

	// What it looks like

	/** Under "GO!". */
	abstract String subtitle();

	/** What the bar at the top says. */
	abstract String barText();

	/** How full the bar is, or -1 for how much time or how many players are left. */
	float progress() {
		return -1;
	}

	/** How far someone got, such as "12 blocks". Empty when kills say it all. */
	String score(Contestant c) {
		return "";
	}

	/** The same in a few signs, for the list at the side. Empty when kills say it all. */
	String mark(Contestant c) {
		return "";
	}

	/** Who is on which side is for the players to find out. */
	boolean secret() {
		return false;
	}

	// The round

	/** Changes this round's settings to what this way of playing needs. The ones you chose stay as they are. */
	void settle(Settings s) {
	}

	/** Blocks from the middle to the edge, in a place of its own. */
	int radius(int players) {
		return 20;
	}

	/** Everyone has their things and the fight begins. */
	void start() {
	}

	void tick() {
	}

	/** The round is over. Takes back everything that shouldn't stay. */
	void end() {
	}

	/** What a fighter gets, when it starts and every time they come back. */
	void equip(Contestant c, ServerPlayer p) {
	}

	/** Creative, survival or adventure. Null leaves it to the building setting. */
	GameType mode() {
		return GameType.ADVENTURE;
	}

	/** Where someone comes back, or null for the safest start. */
	Vec3 backAt(Contestant c) {
		return null;
	}

	// What happens

	/** Whether this hurts them. Null leaves it to the usual rules. */
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return null;
	}

	/** Someone was hurt by an enemy and lived. */
	void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
	}

	void onKill(Contestant killer, Contestant victim) {
	}

	/** Someone went down, and their lives are counted. */
	void onDown(Contestant c, ServerPlayer p) {
	}

	/** Whether this death isn't the end for them. Null leaves it to the lives. */
	Boolean comesBack(Contestant c) {
		return null;
	}

	/** They still have their items, and are about to lose them: they die or leave. */
	void beforeDeath(Contestant c, ServerPlayer p) {
	}

	/** Someone breaks a block. Returns whether the game may do it the normal way. */
	boolean breaks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		return true;
	}

	/** Someone right-clicks a block. True when that was all there is to it. */
	boolean clicks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
		return false;
	}

	/** Someone uses what they hold. True when that was all there is to it. */
	boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		return false;
	}

	/** Someone right-clicks a block with something in hand. True: that was it. False: refused. Null: nothing special. */
	Boolean usesOn(Contestant c, ServerPlayer p, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
		return null;
	}

	/** Someone clicks someone else who isn't playing, such as a shopkeeper. True when that was all there is to it. */
	boolean meets(Contestant c, ServerPlayer p, net.minecraft.world.entity.Entity who) {
		return false;
	}

	/** Whether these two can't hurt each other. */
	boolean spares(net.minecraft.world.entity.Entity who, net.minecraft.world.entity.Entity by) {
		return false;
	}

	/** A mob hurt someone, and maybe that counts for whoever it belongs to. */
	void credit(ServerPlayer victim, net.minecraft.world.entity.Mob by) {
	}

	/** Whether this may lie on the ground after it's thrown away. */
	boolean mayDrop(ItemStack stack) {
		return true;
	}

	/** The list at the side, or null for the usual one. */
	List<Board.Row> board() {
		return null;
	}

	/** Lines of that list which are different for everyone. */
	List<Board.Row> board(ServerPlayer p) {
		return List.of();
	}

	/** This game has the list at the side everyone knows, and nothing at the top of the screen. */
	boolean plain() {
		return false;
	}

	/** What someone reads when they come back, or null for the usual. */
	Component backText() {
		return null;
	}

	/** Where someone starts, or null for the next free spot. */
	Vec3 startAt(Contestant c) {
		return null;
	}

	/** Which way someone looks from there when it starts, or null for the middle. */
	Float looks(Vec3 from) {
		return null;
	}

	/** Someone swings their arm, whatever they hit. */
	void swings(Contestant c, ServerPlayer p) {
	}

	/** Someone hits a block. */
	void knocks(Contestant c, ServerPlayer p, BlockPos pos) {
	}

	/** Something someone threw reaches something. */
	void lands(net.minecraft.world.entity.projectile.Projectile what, net.minecraft.world.phys.HitResult hit) {
	}

	/** Someone says something in the chat. True when it was meant for the game, so nobody else has to read it. */
	boolean says(Contestant c, ServerPlayer p, String text) {
		return false;
	}

	/** Said instead of who took out whom, or null for the usual line. */
	Component deathText(Contestant c) {
		return null;
	}

	/** Late, or back after being out: gives them a place in this. */
	void joined(Contestant c, ServerPlayer p) {
	}

	// Who wins

	/** Works out the end by itself. Otherwise the last side with someone left wins. */
	boolean decides() {
		return false;
	}

	/** The owner gives a minute more or less. Returns whether this keeps its own time. */
	boolean addTime(int minutes) {
		return false;
	}

	/** Time is up. Null leaves it to the usual rules. */
	Optional<Object> timeUp() {
		return null;
	}

	/** How well someone did, higher is better, or null for the usual. */
	Long rank(Contestant c) {
		return null;
	}

	/** For goals you win or lose together: the big words at the end. */
	String verdict(boolean won) {
		return won ? "You did it!" : "Not this time";
	}

	/** For goals you win or lose together: how it went, such as "3 waves beaten". */
	String together(boolean won) {
		return "";
	}

	// Tools

	/** What a bot does this tick. False leaves it to the usual: find someone, and fight them. */
	boolean bot(Brain b) {
		return false;
	}

	/** How much a bot would rather stay away from a place. */
	double risk(BlockPos at) {
		return 0;
	}

	/** Blocks that nobody can break, so a bot doesn't try. */
	boolean firm(BlockPos at) {
		return false;
	}

	Settings settings() {
		return game.settings;
	}

	boolean every(int ticks) {
		return game.clock % ticks == 0;
	}

	/** Players still in, in a random order. */
	List<Contestant> shuffled() {
		List<Contestant> all = new ArrayList<>(game.contestants.values().stream().filter(c -> c.lives > 0 && game.player(c) != null).toList());
		Collections.shuffle(all);
		return all;
	}

	/** How many hunt the others: what was chosen, or one for every so many players. Never everyone. */
	int hunters(int players, int each) {
		int wanted = settings().hunters == 0 ? Math.max(1, players / each) : settings().hunters;
		return Math.clamp(wanted, 1, Math.max(1, players - 1));
	}

	static void empty(ServerPlayer p) {
		p.getInventory().clearContent();
	}

	static void put(ServerPlayer p, int slot, ItemStack stack) {
		p.getInventory().setItem(slot, stack);
	}

	/** A tool that belongs to the goal: it has a name, never breaks, and can't be banned. */
	static ItemStack tool(Item item, String name, ChatFormatting color) {
		ItemStack stack = Goals.mark(new ItemStack(item), "tool");
		stack.set(DataComponents.ITEM_NAME, Component.literal(name).withStyle(color));
		stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		return stack;
	}

	static ItemStack enchanted(ServerPlayer p, ItemStack stack, ResourceKey<Enchantment> what, int level) {
		stack.enchant(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(what), level);
		return stack;
	}

	static int count(ServerPlayer p, java.util.function.Predicate<ItemStack> what) {
		int count = 0;
		Inventory inventory = p.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (what.test(inventory.getItem(i))) count += inventory.getItem(i).getCount();
		return count;
	}

	/** A block by its name, such as "red_wool". */
	static Block block(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id));
	}

	static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** The next hit counts, however short ago the last one was. */
	static void exposed(net.minecraft.world.entity.LivingEntity who) {
		who.setInvulnerableTime(0);
		who.damageCooldownTime = 0;
	}

	static void push(ServerPlayer p, double x, double y, double z) {
		p.setDeltaMovement(x, y, z);
		p.connection.send(new ClientboundSetEntityMotionPacket(p));
	}

	/** The way from one to the other over the ground, one block long. */
	static Vec3 away(Vec3 from, Vec3 to) {
		Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
		double length = Math.sqrt(d.x * d.x + d.z * d.z);
		return length < 0.01 ? new Vec3(1, 0, 0) : new Vec3(d.x / length, 0, d.z / length);
	}

	/** How big the place was built, for as many as there were then. */
	int reach() {
		return radius(game.starts == null ? game.contestants.size() : game.starts.size());
	}

	/** A sound by its name, for everyone near it. */
	void noise(Vec3 at, String sound, float volume, float pitch) {
		BuiltInRegistries.SOUND_EVENT.get(Identifier.withDefaultNamespace(sound)).ifPresent(s -> game.arenaLevel().playSound(null, at.x, at.y, at.z, s.value(), SoundSource.PLAYERS, volume, pitch));
	}

	void set(BlockPos pos, Block block) {
		game.arenaLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
	}

	/** Every block of floor a player touches with their feet. */
	List<BlockPos> under(ServerPlayer p) {
		List<BlockPos> found = new ArrayList<>();
		int y = (int) Math.floor(p.getY() - 0.2);
		for (double dx : new double[] {-0.29, 0.29}) for (double dz : new double[] {-0.29, 0.29}) {
			BlockPos at = BlockPos.containing(p.getX() + dx, y, p.getZ() + dz);
			if (!found.contains(at)) found.add(at);
		}
		return found;
	}
}
