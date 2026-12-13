package com.celularcraft.voice;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

/** Fachada: so toca no Simple Voice Chat se ele estiver instalado (assim o mod roda sem ele). */
public final class Voice {
	private Voice() {}

	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("voicechat");

	public static boolean available() {
		return LOADED && PhoneVoicePlugin.available();
	}

	/** O jogador esta conectado ao Simple Voice Chat (mod no cliente + conexao de voz estabelecida)? */
	public static boolean connected(UUID player) {
		return LOADED && PhoneVoicePlugin.connected(player);
	}

	public static void forward(UUID from, ServerPlayer to, byte[] opus) {
		if (LOADED) PhoneVoicePlugin.forward(from, to, opus);
	}

	public static void dropChannels(UUID player) {
		if (LOADED) PhoneVoicePlugin.dropChannels(player);
	}

	public static boolean play(ServerPlayer p, List<byte[]> frames) {
		return LOADED && PhoneVoicePlugin.play(p, frames);
	}

	public static void stop(UUID id) {
		if (LOADED) PhoneVoicePlugin.stop(id);
	}
}
