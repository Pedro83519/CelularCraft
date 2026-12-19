package com.celularcraft.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;

/**
 * Acesso a galeria do jogador atual: .minecraft/celularcraft/photos/&lt;servidor&gt;/&lt;uuid do jogador&gt;/ (3.3.0: uma pasta por
 * jogador, entao contas diferentes no mesmo computador/servidor nao misturam fotos). Fotos da pasta antiga (3.1/3.2, direto
 * em photos/&lt;servidor&gt;/) sao movidas, sem perda, para a pasta do primeiro jogador que abrir a galeria.
 */
public final class Gallery {
	private Gallery() {}

	private static PhotoStore store;
	private static String key = "";

	/** Chave segura do servidor/mundo atual. */
	public static String serverKey() {
		Minecraft mc = Minecraft.getInstance();
		String raw = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "singleplayer";
		return PhotoStore.serverKey(LocalPhone.normalizeKey(raw));
	}

	private static String playerKey() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? PhotoStore.playerKey(mc.player.getUUID().toString()) : "sem_jogador";
	}

	public static PhotoStore store() {
		String k = serverKey() + "/" + playerKey();
		if (store == null || !k.equals(key)) {
			key = k;
			Path serverDir = FabricLoader.getInstance().getGameDir().resolve("celularcraft").resolve("photos").resolve(serverKey());
			Path playerDir = serverDir.resolve(playerKey());
			store = new PhotoStore(playerDir);
			PhotoStore.migrateLegacy(serverDir, playerDir);
			PhotoTextures.clear();
		}
		return store;
	}

	public static void reset() {
		store = null;
		key = "";
		PhotoTextures.clear();
		PixTextures.clear();
	}
}
