package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class CelularCraftClient implements ClientModInitializer {
	private static KeyMapping openKey;
	private static KeyMapping toggleKey;

	private static final Holder<SoundEvent>[] RING = sounds(
		SoundEvents.NOTE_BLOCK_BELL, SoundEvents.NOTE_BLOCK_CHIME, SoundEvents.NOTE_BLOCK_PLING);
	private static final float[] RING_PITCH = {1.3f, 1.0f, 1.2f};
	private static final Holder<SoundEvent>[] MSG = sounds(
		Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP), SoundEvents.NOTE_BLOCK_HARP, Holder.direct(SoundEvents.AMETHYST_BLOCK_CHIME));
	private static final float[] MSG_PITCH = {1.5f, 1.4f, 1.0f};

	@SafeVarargs
	private static Holder<SoundEvent>[] sounds(Holder<SoundEvent>... h) {
		return h;
	}

	/** kind 0 = toque de chamada, 1 = som de mensagem. */
	public static void playSfx(int kind, int variant) {
		int v = Math.max(0, Math.min(2, variant));
		Minecraft mc = Minecraft.getInstance();
		if (kind == 0) mc.getSoundManager().play(SimpleSoundInstance.forUI(RING[v], RING_PITCH[v]));
		else mc.getSoundManager().play(SimpleSoundInstance.forUI(MSG[v], MSG_PITCH[v]));
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(CelularCraft.id("celular"));
		openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.open_phone",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_P,
			category
		));

		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.toggle_phone",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_O,
			category
		));

		PhoneHud.register();

		// inicia a deteccao de suporte do servidor (CONNECTING) assim que o cliente entra no mundo
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ServerSupport.onJoin());

		ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.S2C.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			// o servidor respondeu: ele tem o CelularCraft (vale mesmo que o estado seja identico ao anterior)
			ServerSupport.onServerState();
			if (!ClientState.set(payload.json())) return;
			if (mc.screen instanceof PhoneScreen ps) ps.onState();
			else if (mc.screen == null && ClientState.ringingIn()) mc.setScreen(PhoneHud.instance());
			else PhoneHud.refresh();
		});

		ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.FrameS2C.TYPE, (payload, context) -> PhoneVideo.onFrame(payload.data()));

		ClientPlayNetworking.registerGlobalReceiver(PhonePayloads.Sfx.TYPE, (payload, context) -> playSfx(payload.kind(), payload.variant()));

		// servidores sem o mod: mensagens privadas via /msg
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !LocalPhone.onGameMessage(message));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ServerSupport.onDisconnect();
			ClientState.reset();
			LocalPhone.reset();
			PhoneHud.reset();
			PhoneVideo.reset();
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ServerSupport.tick(mc);
			while (openKey.consumeClick()) {
				if (mc.player != null && mc.screen == null) PhoneScreen.open(mc);
			}
			while (toggleKey.consumeClick()) {
				if (mc.player != null && mc.screen == null) PhoneHud.out = !PhoneHud.out;
			}
		});
	}
}
