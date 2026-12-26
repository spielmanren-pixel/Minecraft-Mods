package dev.gravity;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Gravity implements ModInitializer {
	public static final String MOD_ID = "gravitygauntlet";
	private static final int LORE_LINES = 4;

	public static final EntityType<GravityBlock> BLOCK = entity(
		"gravity_block", EntityType.Builder.<GravityBlock>of(GravityBlock::new, MobCategory.MISC).sized(0.98F, 0.98F).clientTrackingRange(8).updateInterval(1).noSummon()
	);
	public static final EntityType<Singularity> SINGULARITY = entity(
		"singularity", EntityType.Builder.<Singularity>of(Singularity::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1).noSave().noSummon().fireImmune()
	);
	public static final Item GAUNTLET = gauntlet();

	/** Set the first time a player holds a gauntlet. Survives death and relogging. */
	private static final AttachmentType<Boolean> AWAKENED = AttachmentRegistry.create(id("awakened"), b -> b.persistent(Codec.BOOL).copyOnDeath());

	public static Identifier id(final String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		Keepsake.init();
		Sounds.init();
		Telekinesis.init();
		Moves.init();
		Singularity.init();
		Net.init();
		Mastery.init();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> output.accept(GAUNTLET));

		// At the start of the tick, so positions go out in the same tick that they were worked out.
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			FallGuard.tick();
			Slam.tickAll();
			Telekinesis.tickAll(server);
			Flight.tickAll();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			!(entity instanceof ServerPlayer player && (source.is(DamageTypeTags.IS_FALL) && FallGuard.isProtected(player)
				|| !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && Telekinesis.deflect(player, source.getEntity(), amount)))
		);

		// Grab villagers and horses instead of trading with or mounting them. Someone's board is still for hopping on.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player.isSpectator() || !(player.getItemInHand(hand).getItem() instanceof GauntletItem) || entity instanceof GravityBlock) {
				return InteractionResult.PASS;
			}

			return player.getItemInHand(hand).use(level, player, hand);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			handler.getPlayer().awardRecipesByKey(List.of(ResourceKey.<Recipe<?>>create(Registries.RECIPE, id("gravity_gauntlet"))))
		);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Telekinesis.forget(handler.getPlayer());
			Fair.forgive(handler.getPlayer());
		});
		// Put everything down before the world saves, and never leak state from one singleplayer world into the next.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getPlayerList().getPlayers().forEach(Telekinesis::forget));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Telekinesis.clear();
			Flight.clear();
			FallGuard.clear();
			Slam.clear();
			Fair.clear();
		});
	}

	/** The first time someone puts it on, everyone nearby should notice. */
	static void awaken(final ServerPlayer player) {
		if (player.getAttachedOrElse(AWAKENED, false)) {
			return;
		}

		player.setAttached(AWAKENED, true);
		grant(player, "root");
		Vec3 feet = player.position().add(0.0, 0.1, 0.0);
		Net.effect(player.level(), Net.Effect.SHOCKWAVE, feet, 7.0F, 0xB58CFF);
		Net.effect(player.level(), Net.Effect.SHOCKWAVE, feet, 3.5F, 0x7FE3FF);
		Net.effect(player.level(), Net.Effect.PULSE, feet, new Vec3(0.0, 7.0, 0.0), 1.6F, 0xB58CFF);
		sound(player.level(), feet, Sounds.LEVEL_UP, 1.0F, 0.8F);
		sound(player.level(), feet, Sounds.SLAM, 0.8F, 0.9F);
	}

	/** Awards one of the mod's code-triggered advancements. */
	public static void grant(final ServerPlayer player, final String advancement) {
		AdvancementHolder holder = player.level().getServer().getAdvancements().get(id(advancement));
		if (holder != null) {
			player.getAdvancements().award(holder, "done");
		}
	}

	public static void sound(final Level level, final Vec3 pos, final SoundEvent sound, final float volume, final float pitch) {
		level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	public static void sound(final Level level, final Vec3 pos, final Holder<SoundEvent> sound, final float volume, final float pitch) {
		sound(level, pos, sound.value(), volume, pitch);
	}

	private static <T extends Entity> EntityType<T> entity(final String name, final EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	private static Item gauntlet() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("gravity_gauntlet"));
		List<Component> lore = new ArrayList<>();
		for (int line = 1; line <= LORE_LINES; line++) {
			lore.add(Component.translatable("item.gravitygauntlet.gravity_gauntlet.tip" + line).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
		}

		Item.Properties properties = new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant().component(DataComponents.LORE, new ItemLore(lore)).setId(key);
		return Registry.register(BuiltInRegistries.ITEM, key, new GauntletItem(properties));
	}
}
