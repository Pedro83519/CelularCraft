package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Preferencias deste computador (nao sao enviadas ao servidor): config/celularcraft/client.json. */
public final class ClientConfig {
	private ClientConfig() {}

	/** Desenha o celular 3D na mao (1a e 3a pessoa). Desligado, volta ao celular no canto da tela. */
	public static boolean hand3d = true;
	/** Atraso do temporizador da camera em segundos (0 = foto imediata). */
	public static int cameraTimer = 0;

	private static boolean loaded = false;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("celularcraft").resolve("client.json");
	}

	public static void load() {
		if (loaded) return;
		loaded = true;
		try {
			Path f = file();
			if (!Files.exists(f)) return;
			JsonObject o = new Gson().fromJson(Files.readString(f), JsonObject.class);
			if (o == null) return;
			if (o.has("hand3d")) hand3d = o.get("hand3d").getAsBoolean();
			if (o.has("cameraTimer")) cameraTimer = Math.max(0, Math.min(10, o.get("cameraTimer").getAsInt()));
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Nao foi possivel ler client.json; usando padroes", e);
		}
	}

	public static void save() {
		try {
			Path f = file();
			Files.createDirectories(f.getParent());
			JsonObject o = new JsonObject();
			o.addProperty("hand3d", hand3d);
			o.addProperty("cameraTimer", cameraTimer);
			Files.writeString(f, new Gson().toJson(o));
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Nao foi possivel salvar client.json", e);
		}
	}
}
