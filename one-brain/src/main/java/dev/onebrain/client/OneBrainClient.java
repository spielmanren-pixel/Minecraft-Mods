package dev.onebrain.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.onebrain.Net;
import dev.onebrain.OneBrain;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

public class OneBrainClient implements ClientModInitializer {
	static KeyMapping key;
	private static boolean greeted;

	static String keyName() {
		return key.getTranslatedKeyMessage().getString();
	}

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (state, context) -> Controls.state(state));
		ClientPlayNetworking.registerGlobalReceiver(Net.Drive.TYPE, (drive, context) -> Controls.drive(drive));
		ClientPlayNetworking.registerGlobalReceiver(Net.Look.TYPE, (look, context) -> Controls.look(look));
		ClientPlayNetworking.registerGlobalReceiver(Net.Time.TYPE, (time, context) -> RoleDisplay.time(time.text()));
		ClientPlayNetworking.registerGlobalReceiver(Net.Status.TYPE, (status, context) -> BrainScreen.facts(Net.Facts.read(status.json())));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, mc) -> {
			Controls.off();
			greeted = false;
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, OneBrain.id("role"), RoleDisplay::draw);
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("One Brain Menu", InputConstants.KEY_B, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(OneBrainClient::tick);
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && ClientPlayNetworking.canSend(Net.Ask.TYPE)) {
				Screens.getWidgets(screen).add(Button.builder(Component.literal("One Brain"), b -> open(mc)).bounds(4, height - 24, 80, 20).build());
			}
		});
	}

	private static void tick(Minecraft mc) {
		Controls.after(mc);
		while (key.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				open(mc);
			}
		}
		if (!greeted && mc.player != null && mc.player.tickCount > 60) {
			greeted = true;
			if (mc.hasSingleplayerServer()) {
				mc.player.sendSystemMessage(Component.literal("One Brain is ready. Press " + keyName() + " for the menu.").withColor(0x5CC8FF));
			}
		}
	}

	private static void open(Minecraft mc) {
		if (ClientPlayNetworking.canSend(Net.Ask.TYPE)) {
			mc.gui.setScreen(new BrainScreen());
		} else {
			mc.player.sendOverlayMessage(Component.literal("The host of this world doesn't have One Brain"));
		}
	}
}
