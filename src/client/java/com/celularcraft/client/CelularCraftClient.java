package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class CelularCraftClient implements ClientModInitializer {
	private static KeyMapping openKey;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(CelularCraft.id("celular"));
		openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.open_phone",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_P,
			category
		));

		ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.S2C.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			ClientState.set(payload.json());
			if (mc.screen instanceof PhoneScreen ps) {
				ps.onState();
			} else if (mc.screen == null && ClientState.ringingIn()) {
				mc.setScreen(new PhoneScreen());
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openKey.consumeClick()) {
				if (mc.player != null && mc.screen == null) {
					PhoneScreen.open(mc);
				}
			}
		});
	}
}
