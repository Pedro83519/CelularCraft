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
	/** Tamanho visual do celular 3D em porcentagem (70..130). */
	public static int phoneScale = 100;
	/** Deslocamento do celular na primeira pessoa, em centimetros de bloco (-10..10): x = direita, y = cima. */
	public static int phoneOffX = 0, phoneOffY = 0;
	/** Efeitos animados na tela do celular 3D (desligue para economizar). */
	public static boolean screenFx = true;
	/** Mostrar o botao de fechar rapido no canto do celular. */
	public static boolean quickClose = true;
	/**
	 * Como EU quero ver o outro numa videochamada (escolha de quem assiste; a camera de quem esta sendo mostrado nunca muda):
	 * 1 = primeira pessoa (a visao do mundo dele, so com o plugin no servidor), 2 = segunda (o personagem de costas),
	 * 3 = terceira (o personagem de frente, padrao).
	 */
	public static int callView = 3;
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
			if (o.has("phoneScale")) phoneScale = Math.max(70, Math.min(130, o.get("phoneScale").getAsInt()));
			if (o.has("phoneOffX")) phoneOffX = Math.max(-10, Math.min(10, o.get("phoneOffX").getAsInt()));
			if (o.has("phoneOffY")) phoneOffY = Math.max(-10, Math.min(10, o.get("phoneOffY").getAsInt()));
			if (o.has("screenFx")) screenFx = o.get("screenFx").getAsBoolean();
			if (o.has("quickClose")) quickClose = o.get("quickClose").getAsBoolean();
			if (o.has("callView")) callView = Math.max(1, Math.min(3, o.get("callView").getAsInt()));
			else if (o.has("selfieCam")) callView = o.get("selfieCam").getAsBoolean() ? 3 : 1;   // arquivo antigo: avatar -> 3a, mundo -> 1a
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
			o.addProperty("phoneScale", phoneScale);
			o.addProperty("phoneOffX", phoneOffX);
			o.addProperty("phoneOffY", phoneOffY);
			o.addProperty("screenFx", screenFx);
			o.addProperty("quickClose", quickClose);
			o.addProperty("callView", callView);
			Files.writeString(f, new Gson().toJson(o));
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Nao foi possivel salvar client.json", e);
		}
	}
}
