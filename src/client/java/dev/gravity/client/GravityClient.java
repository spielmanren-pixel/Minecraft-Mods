package dev.gravity.client;

import dev.gravity.GauntletItem;
import dev.gravity.Gravity;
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
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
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
			drain(ZIP, ready, Net.Button.ZIP);
			drain(SURF, ready, Net.Button.SURF);
			drain(SINGULARITY, ready, Net.Button.SINGULARITY);
			Effects.tick(client);
		});
		ClientPreAttackCallback.EVENT.register((client, player, clicks) -> fire(player, clicks));
	}

	private static void drain(final KeyMapping key, final boolean ready, final Net.Button button) {
		while (key.consumeClick()) {
			if (ready) {
				press(button);
			}
		}
	}

	private static void press(final Net.Button button) {
		if (ClientPlayNetworking.canSend(Net.Press.TYPE)) {
			ClientPlayNetworking.send(new Net.Press(button.ordinal()));
		}
	}

	/** Returns true to replace the normal attack. A gauntlet in the off hand only takes over while it holds something. */
	private static boolean fire(final LocalPlayer player, final int clicks) {
		boolean mainHand = player.getMainHandItem().getItem() instanceof GauntletItem;
		boolean loaded = Hud.state().held() > 0;
		if (player.isSpectator() || !mainHand && !(GauntletItem.isHolding(player) && loaded)) {
			return false;
		}

		if (clicks > 0) {
			fireHeldFor = 0;
			press(player.isShiftKeyDown() ? Net.Button.THROW_ALL : Net.Button.THROW);
			player.swing(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, PUNCH, false);
			GloveMotion.punch(loaded ? 1.0F : 0.75F);
			CameraFeel.recoil(loaded ? player.isShiftKeyDown() ? 2.6F : 1.7F : 0.9F);
		} else if (++fireHeldFor >= RAPID_FIRE_DELAY && fireHeldFor % RAPID_FIRE_INTERVAL == 0 && loaded) {
			press(Net.Button.THROW);
			player.swing(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, PUNCH, false);
			GloveMotion.punch(0.8F);
			CameraFeel.recoil(1.1F);
		}

		return true;
	}
}
