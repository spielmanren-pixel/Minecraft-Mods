package dev.gravity.client;

import dev.gravity.GauntletItem;
import dev.gravity.Gravity;
import dev.gravity.Moves;
import dev.gravity.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.InputConstants;

public class GravityClient implements ClientModInitializer {
	private static final int RAPID_FIRE_DELAY = 7;
	private static final int RAPID_FIRE_INTERVAL = 3;
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(Gravity.id("gauntlet"));
	public static final KeyMapping STANCE = key("stance", InputConstants.KEY_V);
	public static final KeyMapping SURF = key("surf", InputConstants.KEY_B);
	public static final KeyMapping SINGULARITY = key("singularity", InputConstants.KEY_H);
	public static final KeyMapping ZIP = key("zip", InputConstants.KEY_R);
	private static final SwingAnimation PUNCH = new SwingAnimation(SwingAnimationType.STAB, 7);
	private static int fireHeldFor;
	private static int zipHeldFor = -1;
	private static final int DIVE_DELAY = 4;
	private static int diveHeldFor = -1;

	private static boolean canDive(final LocalPlayer player) {
		if (player.onGround() || player.isPassenger() || player.getAbilities().flying || player.isInWater() || player.getDeltaMovement().y >= 0.0
			|| player.getLookAngle().y > Moves.DIVE_LOOK || player.hasAttached(Moves.ZIP_TO) || player.getAttachedOrElse(Moves.LAUNCHED, false)) {
			return false;
		}

		Vec3 feet = player.position();
		return player.level().clip(new ClipContext(feet, feet.add(0.0, -3.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
	}

	private static void endDive(final Minecraft client) {
		if (diveHeldFor < 0 || client.player != null && client.options.keyAttack.isDown() && !client.player.onGround()) {
			return;
		}

		boolean dived = diveHeldFor >= DIVE_DELAY;
		diveHeldFor = -1;
		if (dived) {
			// Down already: the server lands the hit when it sees that too.
			if (client.player == null || !client.player.onGround()) {
				press(Net.Button.DIVE_END);
			}
		} else if (client.player != null && !client.options.keyAttack.isDown()) {
			shoot(client.player);
		}
	}

	private static KeyMapping key(final String name, final int code) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gravitygauntlet." + name, code, KEYS));
	}

	@Override
	public void onInitializeClient() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Gravity.BLOCK, GravityBlockRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Gravity.SINGULARITY, SingularityRenderer::new);
		Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, Gravity.id("grip"), Grip.CODEC);
		LevelRenderEvents.COLLECT_SUBMITS.register(Effects::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Gravity.id("hud"), Hud::render);

		ClientPlayNetworking.registerGlobalReceiver(Net.Hud.TYPE, (payload, context) -> Hud.update(payload));
		ClientPlayNetworking.registerGlobalReceiver(Net.Fx.TYPE, (payload, context) -> Effects.add(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> Effects.clear());

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean ready = client.player != null && GauntletItem.isHolding(client.player);
			drain(STANCE, ready, Net.Button.STANCE);
			Coast.tick(client.player);
			zip(client, ready);
			endDive(client);
			drain(SURF, ready, Net.Button.SURF);
			drain(SINGULARITY, ready, Net.Button.SINGULARITY);
			Flair.tick(client);
			Effects.tick(client);
		});
		ClientPreAttackCallback.EVENT.register((client, player, clicks) -> fire(player, clicks));
	}

	/** How long the zip has been wound up for, or -1. */
	static int zipHeldFor() {
		return zipHeldFor;
	}

	private static void zip(final Minecraft client, final boolean ready) {
		boolean pressed = false;
		while (ZIP.consumeClick()) {
			pressed = true;
		}

		if (zipHeldFor >= 0) {
			zipHeldFor++;
		} else if (pressed && ready) {
			zipHeldFor = 0;
			press(Net.Button.ZIP_CHARGE);
		} else {
			return;
		}

		if (!ready || client.gui.screen() != null) {
			zipHeldFor = -1;
			press(Net.Button.ZIP_CANCEL);
		} else if (!ZIP.isDown()) {
			float power = Hud.wound();
			GloveMotion.punch(0.6F + power * 0.6F);
			CameraFeel.recoil(1.0F + power * 2.5F);
			zipHeldFor = -1;
			press(Net.Button.ZIP);
		}
	}

	private static void drain(final KeyMapping key, final boolean ready, final Net.Button button) {
		while (key.consumeClick()) {
			if (ready) {
				press(button);
				if (button == Net.Button.STANCE) {
					GloveMotion.flourish();
				}
			}
		}
	}

	private static void press(final Net.Button button) {
		if (ClientPlayNetworking.canSend(Net.Press.TYPE)) {
			ClientPlayNetworking.send(new Net.Press(button.ordinal()));
		}
	}

	private static void shoot(final LocalPlayer player) {
		boolean loaded = Hud.state().held() > 0;
		fireHeldFor = 0;
		press(player.isShiftKeyDown() ? Net.Button.THROW_ALL : Net.Button.THROW);
		player.swing(player.getMainHandItem().getItem() instanceof GauntletItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, PUNCH, false);
		GloveMotion.punch(loaded ? 1.0F : 0.75F);
		CameraFeel.recoil(loaded ? player.isShiftKeyDown() ? 2.6F : 1.7F : 0.9F);
	}

	/** Returns true to replace the normal attack. A gauntlet in the off hand only takes over while it holds something. */
	private static boolean fire(final LocalPlayer player, final int clicks) {
		boolean mainHand = player.getMainHandItem().getItem() instanceof GauntletItem;
		boolean loaded = Hud.state().held() > 0;
		if (player.isSpectator() || !mainHand && !(GauntletItem.isHolding(player) && loaded)) {
			return false;
		}

		// On the way down, a hold dives and only a quick click throws. So wait and see which it is.
		if (diveHeldFor >= 0 || canDive(player)) {
			if (++diveHeldFor == DIVE_DELAY) {
				press(Net.Button.DIVE);
			}

			return true;
		}

		if (clicks > 0) {
			shoot(player);
		} else if (++fireHeldFor >= RAPID_FIRE_DELAY && fireHeldFor % RAPID_FIRE_INTERVAL == 0 && loaded) {
			press(Net.Button.THROW);
			player.swing(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, PUNCH, false);
			GloveMotion.punch(0.8F);
			CameraFeel.recoil(1.1F);
		}

		return true;
	}
}
