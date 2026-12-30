package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.ClientProtocol;
import com.celularcraft.CelularPayload;
import com.celularcraft.Protocol;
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

import java.util.Map;

public class CelularCraftClient implements ClientModInitializer {
	private static KeyMapping openKey;
	private static KeyMapping toggleKey;
	private static KeyMapping photoKey;
	private static KeyMapping answerKey, hangupKey;
	private static boolean callSeen;
	/** Ultimo estado "celular na mao" enviado ao servidor (so em servidores com o mod). */
	private static boolean holdSent = false;
	/** Capa anunciada junto com o estado "na mao" (3.3.0). */
	private static String holdLookSent = "";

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

	/** Nome da tecla de atender / desligar (para a tela do celular 3D). */
	static String answerKeyLabel() {
		return answerKey == null ? "Y" : answerKey.getTranslatedKeyMessage().getString();
	}

	static String hangupKeyLabel() {
		return hangupKey == null ? "U" : hangupKey.getTranslatedKeyMessage().getString();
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

		ClientConfig.load();
		CustomImages.setDir(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("celularcraft").resolve("custom"));
		photoKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.take_photo",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_N,
			category
		));

		answerKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.answer_call",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_Y,
			category
		));
		hangupKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.celularcraft.hangup_call",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_U,
			category
		));

		PhoneHud.register();
		HeldPhoneRenderer.register();

		// inicia a deteccao de suporte do servidor (CONNECTING) assim que o cliente entra no mundo
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			ServerSupport.onJoin();
			holdSent = false;
			holdLookSent = "";
			HeldPhones.reset();
			LiveSession.onJoin();
			Looks.touchDay();
		});

		// Um unico canal (celularcraft:main). Quadros fora do handshake (WELCOME) so sao aceitos se o servidor
		// ja provou suporte; o ClientProtocol valida e remonta os fragmentos.
		ClientPlayNetworking.registerGlobalReceiver(CelularPayload.TYPE,
			(payload, context) -> ClientNet.receive(payload.data(), new NetListener(context.client())));

		// servidores sem o mod: mensagens privadas via /msg
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !LocalPhone.onGameMessage(message));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ServerSupport.onDisconnect();
			LiveSession.onDisconnect();
			HeldPhoneRenderer.reset();
			ClientState.reset();
			LocalPhone.reset();
			PhoneHud.reset();
			PhoneVideo.reset();
			PhoneAvatar.reset();
			PhoneCamera.reset(client);
			callSeen = false;
			PhotoUpload.reset();
			RemotePhotos.reset();
			HeldPhones.reset();
			Gallery.reset();
			Toasts.reset();
			holdSent = false;
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ServerSupport.tick(mc);
			while (openKey.consumeClick()) {
				if (mc.player != null && mc.screen == null) PhoneScreen.open(mc);
			}
			while (toggleKey.consumeClick()) {
				if (mc.player != null && mc.screen == null) PhoneHud.out = !PhoneHud.out;
			}
			while (photoKey.consumeClick()) {
				// foto rapida: com o celular na mao (a camera esta nele) e sem nenhuma tela aberta
				if (mc.player != null && mc.screen == null) {
					if (PhoneHud.out) PhoneCamera.request(mc, false, ClientConfig.cameraTimer);
					else Toasts.push("Camera", "Pegue o celular (tecla O) para tirar foto com N");
				}
			}
			// chamadas com o celular da mao: atender/recusar/desligar sem abrir a tela cheia
			boolean hasCall = ClientState.call() != null;
			if (hasCall && !callSeen && PhoneHud.hand3dActive()) PhoneHud.out = true;   // chamada nova: o celular sobe sozinho
			callSeen = hasCall;
			while (answerKey.consumeClick()) {
				if (mc.player != null && mc.screen == null && ClientState.ringingIn()) PhoneScreen.send("accept", null);
			}
			while (hangupKey.consumeClick()) {
				if (mc.player != null && mc.screen == null && hasCall) PhoneScreen.send("end", null);
			}
			LocalPhone.tick(mc);
			PhoneCamera.tick(mc);
			PhotoUpload.tick();
			syncHold(mc);
		});
	}

	/** Eventos do servidor, na thread do cliente. */
	private record NetListener(Minecraft mc) implements ClientProtocol.Listener {
		@Override
		public void welcome(Protocol.Welcome w) {
			ServerSupport.onWelcome(w);
		}

		@Override
		public void incompat(Protocol.Incompat i) {
			ServerSupport.onIncompat(i);
		}

		@Override
		public void json(String json) {
			if (ServerSupport.status() == ServerSupport.Status.INCOMPATIBLE) return;
			// o servidor respondeu: ele tem o CelularCraft (vale mesmo que o estado seja identico ao anterior)
			ServerSupport.onServerState();
			Map<String, Integer> before = Toasts.counts(ClientState.state);
			if (!ClientState.set(json)) return;
			if (!(mc.screen instanceof PhoneScreen)) Toasts.onState(before, ClientState.state);
			if (mc.screen instanceof PhoneScreen ps) ps.onState();
			else if (mc.screen == null && ClientState.ringingIn()) {
				// celular da mao ativo: ele sobe e mostra a chamada (Y atende, U recusa); sem ele, abre a tela cheia como antes
				if (PhoneHud.hand3dActive()) PhoneHud.out = true;
				else mc.setScreen(PhoneHud.instance());
			}
			else PhoneHud.refresh();
		}

		@Override
		public void sfx(int kind, int variant) {
			if (ServerSupport.status() == ServerSupport.Status.SUPPORTED) playSfx(kind, variant);
		}

		@Override
		public void frame(byte[] png) {
			if (ServerSupport.status() == ServerSupport.Status.SUPPORTED) PhoneVideo.onFrame(png);
		}

		@Override
		public void photo(String id, byte[] png) {
			if (ServerSupport.status() == ServerSupport.Status.SUPPORTED) RemotePhotos.onReceive(id, png);
		}

		@Override
		public void held(String id, boolean on) {
			if (ServerSupport.status() == ServerSupport.Status.SUPPORTED) HeldPhones.set(id, on);
		}
	}

	/** Avisa o servidor (com o CelularCraft) quando o celular e sacado ou guardado, para os outros jogadores verem. */
	private static void syncHold(Minecraft mc) {
		if (mc.player == null) return;
		boolean want = PhoneHud.out;
		String look = want ? Looks.caseIdForNetwork() : "";
		if (want == holdSent && look.equals(holdLookSent)) return;
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED || !ServerSupport.hasFeature(Protocol.F_HELD)) return;
		com.google.gson.JsonObject o = new com.google.gson.JsonObject();
		o.addProperty("a", "hold");
		o.addProperty("v", want);
		if (!look.isEmpty()) o.addProperty("look", look);
		if (ClientNet.sendJson(o.toString())) {
			holdSent = want;
			holdLookSent = look;
		}
	}
}
