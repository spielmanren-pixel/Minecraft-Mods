package dev.matchpoint;

import java.util.List;
import java.util.regex.Pattern;

/** The sounds of the game that everybody knows, to swap them for something else. */
public enum Noise {
	// Player
	STEPS("Footsteps", "iron_boots", 0, "block.*.step"),
	HURT("Getting hurt", "iron_sword", 0, "entity.player.hurt"),
	DEATH("Dying", "skeleton_skull", 0, "entity.player.death"),
	FALL("Falling", "feather", 0, "entity.player.small_fall entity.player.big_fall entity.generic.small_fall entity.generic.big_fall"),
	EAT("Eating", "cooked_beef", 0, "entity.generic.eat"),
	BURP("Burp", "bread", 0, "entity.player.burp"),
	DRINK("Drinking", "potion", 0, "entity.generic.drink"),
	SPLASH("Splash", "water_bucket", 0, "entity.player.splash entity.player.splash.high_speed"),
	SWIM("Swimming", "turtle_helmet", 0, "entity.player.swim"),
	PICKUP("Picking something up", "hopper", 0, "entity.item.pickup"),
	XP("Experience", "experience_bottle", 0, "entity.experience_orb.pickup"),
	LEVEL("Level up", "emerald", 0, "entity.player.levelup"),
	BREAKS("A tool breaks", "stone_pickaxe", 0, "entity.item.break"),
	ARMOR("Putting armor on", "iron_chestplate", 0, "item.armor.equip_*"),
	BREATH("Out of breath", "pufferfish", 0, "entity.player.breath"),
	// Fighting
	HIT("Normal hit", "stone_sword", 1, "entity.player.attack.strong entity.player.attack.weak entity.player.attack.nodamage"),
	CRIT("Critical hit", "diamond_sword", 1, "entity.player.attack.crit"),
	SWEEP("Sweep hit", "golden_sword", 1, "entity.player.attack.sweep"),
	KNOCK("Knockback hit", "wooden_sword", 1, "entity.player.attack.knockback"),
	BLOCK("Shield blocks", "shield", 1, "item.shield.block"),
	DISABLE("Shield is out", "iron_axe", 1, "item.shield.break"),
	BOW("Bow", "bow", 1, "entity.arrow.shoot"),
	ARROW("Arrow lands", "arrow", 1, "entity.arrow.hit"),
	DING("Arrow hits someone", "spectral_arrow", 1, "entity.arrow.hit_player"),
	CROSSBOW("Crossbow", "crossbow", 1, "item.crossbow.shoot item.crossbow.loading_end"),
	TRIDENT("Trident", "trident", 1, "item.trident.throw item.trident.hit item.trident.return"),
	MACE("Mace", "mace", 1, "item.mace.smash_*"),
	TOTEM("Totem", "totem_of_undying", 1, "item.totem.use"),
	TNT("TNT hisses", "tnt", 1, "entity.tnt.primed"),
	BOOM("Explosion", "gunpowder", 1, "entity.generic.explode"),
	ROCKET("Firework starts", "firework_rocket", 1, "entity.firework_rocket.launch"),
	BANG("Firework bangs", "firework_star", 1, "entity.firework_rocket.blast entity.firework_rocket.large_blast entity.firework_rocket.blast_far entity.firework_rocket.large_blast_far"),
	PEARL("Ender pearl", "ender_pearl", 1, "entity.ender_pearl.throw"),
	SNOWBALL("Snowball and egg", "snowball", 1, "entity.snowball.throw entity.egg.throw"),
	WIND("Wind charge", "wind_charge", 1, "entity.wind_charge.*"),
	ELYTRA("Flying", "elytra", 1, "item.elytra.flying"),
	SPYGLASS("Spyglass", "spyglass", 1, "item.spyglass.*"),
	// Blocks
	BREAK("Breaking a block", "diamond_pickaxe", 2, "block.*.break"),
	PLACE("Placing a block", "grass_block", 2, "block.*.place"),
	MINE("Mining", "iron_pickaxe", 2, "block.*.hit"),
	GLASS("Glass breaks", "glass", 2, "block.glass.break"),
	DOOR("Doors", "oak_door", 2, "block.*door.open block.*door.close"),
	GATE("Gates", "oak_fence_gate", 2, "block.*fence_gate.open block.*fence_gate.close"),
	CHEST("Chest opens", "chest", 2, "block.chest.open"),
	CHESTCLOSE("Chest closes", "trapped_chest", 2, "block.chest.close"),
	BARREL("Barrel", "barrel", 2, "block.barrel.*"),
	ENDER("Ender chest", "ender_chest", 2, "block.ender_chest.open block.ender_chest.close"),
	SHULKER("Shulker box", "shulker_box", 2, "block.shulker_box.open block.shulker_box.close"),
	BUTTON("Buttons", "stone_button", 2, "block.*button.click_*"),
	PLATE("Pressure plates", "oak_pressure_plate", 2, "block.*pressure_plate.click_*"),
	LEVER("Lever", "lever", 2, "block.lever.click"),
	PISTON("Pistons", "piston", 2, "block.piston.*"),
	DISPENSER("Dispenser", "dispenser", 2, "block.dispenser.*"),
	FURNACE("Furnace", "furnace", 2, "block.furnace.fire_crackle"),
	ANVIL("Anvil", "anvil", 2, "block.anvil.use"),
	ANVILLAND("Anvil lands", "chipped_anvil", 2, "block.anvil.land"),
	ENCHANT("Enchanting", "enchanting_table", 2, "block.enchantment_table.use"),
	BREWING("Brewing", "brewing_stand", 2, "block.brewing_stand.brew"),
	TABLE("Cutting stone", "stonecutter", 2, "ui.stonecutter.take_result"),
	NOTE("Note block", "note_block", 2, "block.note_block.*"),
	BELL("Bell", "bell", 2, "block.bell.use"),
	BEACON("Beacon", "beacon", 2, "block.beacon.*"),
	PORTAL("Portal hums", "obsidian", 2, "block.portal.ambient"),
	TRAVEL("Going through a portal", "crying_obsidian", 2, "block.portal.trigger block.portal.travel"),
	FIRE("Fire", "campfire", 2, "block.fire.ambient block.campfire.crackle"),
	FIZZ("Fire goes out", "charcoal", 2, "block.fire.extinguish"),
	FLINT("Flint and steel", "flint_and_steel", 2, "item.flintandsteel.use"),
	BUCKET("Buckets", "bucket", 2, "item.bucket.*"),
	WATER("Water", "prismarine_shard", 2, "block.water.ambient"),
	LAVA("Lava", "lava_bucket", 2, "block.lava.ambient block.lava.pop"),
	// Mobs
	ZOMBIE("Zombie", "zombie_head", 3, "entity.zombie.ambient"),
	ZOMBIEHURT("Zombie gets hurt", "rotten_flesh", 3, "entity.zombie.hurt entity.zombie.death"),
	SKELETON("Skeleton", "bone", 3, "entity.skeleton.ambient"),
	SKELETONHURT("Skeleton gets hurt", "bone_meal", 3, "entity.skeleton.hurt entity.skeleton.death"),
	CREEPER("Creeper hisses", "creeper_head", 3, "entity.creeper.primed"),
	SPIDER("Spider", "spider_eye", 3, "entity.spider.ambient"),
	ENDERMAN("Enderman", "ender_eye", 3, "entity.enderman.ambient"),
	STARE("Enderman is angry", "carved_pumpkin", 3, "entity.enderman.stare entity.enderman.scream"),
	TELEPORT("Teleporting", "chorus_fruit", 3, "entity.enderman.teleport entity.player.teleport"),
	VILLAGER("Villager", "villager_spawn_egg", 3, "entity.villager.ambient"),
	VILLAGERYES("Villager says yes", "wheat", 3, "entity.villager.yes entity.villager.trade entity.villager.celebrate"),
	VILLAGERNO("Villager says no", "beetroot", 3, "entity.villager.no"),
	COW("Cow", "beef", 3, "entity.cow.ambient"),
	PIG("Pig", "porkchop", 3, "entity.pig.ambient*"),
	SHEEP("Sheep", "white_wool", 3, "entity.sheep.ambient"),
	CHICKEN("Chicken", "egg", 3, "entity.chicken.ambient*"),
	WOLF("Dog", "wolf_armor", 3, "entity.wolf*.ambient"),
	CAT("Cat", "cod", 3, "entity.cat*.ambient*"),
	HORSE("Horse", "saddle", 3, "entity.horse.ambient"),
	BEE("Bee", "honeycomb", 3, "entity.bee.loop entity.bee.loop_aggressive"),
	GOAT("Goat", "goat_horn", 3, "entity.goat.ambient entity.goat.screaming.ambient"),
	SLIME("Slime", "slime_ball", 3, "entity.slime.squish entity.slime.jump"),
	GHAST("Ghast", "ghast_tear", 3, "entity.ghast.warn entity.ghast.scream entity.ghast.ambient"),
	BLAZE("Blaze", "blaze_rod", 3, "entity.blaze.ambient"),
	WITCH("Witch", "glass_bottle", 3, "entity.witch.ambient"),
	PHANTOM("Phantom", "phantom_membrane", 3, "entity.phantom.ambient entity.phantom.swoop"),
	WARDEN("Warden", "sculk_shrieker", 3, "entity.warden.roar entity.warden.ambient"),
	HEART("Warden's heartbeat", "echo_shard", 3, "entity.warden.heartbeat"),
	GOLEM("Iron golem", "iron_block", 3, "entity.iron_golem.attack entity.iron_golem.hurt"),
	DRAGON("Ender dragon", "dragon_head", 3, "entity.ender_dragon.growl"),
	WITHER("Wither", "wither_skeleton_skull", 3, "entity.wither.spawn entity.wither.ambient"),
	// Everything else
	CLICK("Menu buttons", "oak_button", 4, "ui.button.click"),
	TOAST("Achievement", "golden_apple", 4, "ui.toast.*"),
	MUSIC("Music", "jukebox", 4, "music.*"),
	DISC("Music discs", "music_disc_cat", 4, "music_disc.*"),
	CAVE("Cave sounds", "coal_ore", 4, "ambient.cave"),
	THUNDER("Thunder", "lightning_rod", 4, "entity.lightning_bolt.*"),
	RAIN("Rain", "blue_dye", 4, "weather.rain*");

	public static final List<String> GROUPS = List.of("Player", "Fighting", "Blocks", "Mobs", "Everything else");

	public final String label, icon;
	public final int group;
	/** What the game calls it, where a star can be anything. */
	private final Pattern events;

	Noise(String label, String icon, int group, String events) {
		this.label = label;
		this.icon = icon;
		this.group = group;
		this.events = Pattern.compile(events.replace(".", "\\.").replace("*", ".*").replace(" ", "|"));
	}

	/** For the tests: each of the names by itself. */
	public List<String> parts() {
		return List.of(events.pattern().split("\\|"));
	}

	/** Which one this is, or null. The special ones come before those with a star. */
	public static Noise of(String event) {
		Noise found = null;
		for (Noise noise : values()) if (noise.events.matcher(event).matches()) {
			if (!noise.wide()) return noise;
			if (found == null) found = noise;
		}
		return found;
	}

	/** Whether this is a lot of sounds at once, like every kind of footstep. */
	private boolean wide() {
		return this == STEPS || this == BREAK || this == PLACE || this == MINE || this == ARMOR;
	}

	static Noise named(String key) {
		for (Noise noise : values()) if (noise.name().equals(key)) return noise;
		return null;
	}
}
