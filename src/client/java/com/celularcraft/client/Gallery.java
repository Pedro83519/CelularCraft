package com.celularcraft.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** Acesso a galeria do servidor atual: .minecraft/celularcraft/photos/&lt;servidor&gt;/ */
public final class Gallery {
	private Gallery() {}

	private static PhotoStore store;
	private static String key = "";

	public static PhotoStore store() {
		Minecraft mc = Minecraft.getInstance();
		String raw = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "singleplayer";
		String k = PhotoStore.serverKey(LocalPhone.normalizeKey(raw));
		if (store == null || !k.equals(key)) {
			key = k;
			store = new PhotoStore(FabricLoader.getInstance().getGameDir().resolve("celularcraft").resolve("photos").resolve(k));
			PhotoTextures.clear();
		}
		return store;
	}

	public static void reset() {
		store = null;
		key = "";
		PhotoTextures.clear();
	}
}
