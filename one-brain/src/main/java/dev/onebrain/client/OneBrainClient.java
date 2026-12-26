package dev.onebrain.client;

import dev.onebrain.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class OneBrainClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (state, context) -> Controls.state(state));
		ClientPlayNetworking.registerGlobalReceiver(Net.Drive.TYPE, (drive, context) -> Controls.drive(drive));
		ClientPlayNetworking.registerGlobalReceiver(Net.Look.TYPE, (look, context) -> Controls.look(look));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, mc) -> Controls.off());
		ClientTickEvents.END_CLIENT_TICK.register(Controls::after);
	}
}
