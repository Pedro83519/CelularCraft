package com.celularcraft.client;

import com.celularcraft.Protocol;
import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Envio de uma foto da galeria: um anuncio (pstart) e depois as partes de 30000 bytes, uma por tick. */
public final class PhotoUpload {
	private PhotoUpload() {}

	private static final ArrayDeque<byte[]> CHUNKS = new ArrayDeque<>();
	private static int idx = 0;

	public static boolean busy() {
		return !CHUNKS.isEmpty();
	}

	/** Devolve uma mensagem de erro para mostrar ao jogador, ou null se o envio comecou. */
	public static String start(String convId, byte[] png) {
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED || !ServerSupport.hasFeature(Protocol.F_PHOTOS)) {
			return "Enviar fotos exige o CelularCraft no servidor";
		}
		if (busy()) return "Aguarde o envio anterior terminar";
		if (!Protocol.validPhoto(png)) return "Foto invalida";
		int n = (png.length + Protocol.PHOTO_CHUNK - 1) / Protocol.PHOTO_CHUNK;
		JsonObject o = new JsonObject();
		o.addProperty("c", convId);
		o.addProperty("n", n);
		o.addProperty("sz", png.length);
		PhoneScreen.action("pstart", o);
		for (int i = 0; i < n; i++) {
			CHUNKS.add(Arrays.copyOfRange(png, i * Protocol.PHOTO_CHUNK, Math.min(png.length, (i + 1) * Protocol.PHOTO_CHUNK)));
		}
		idx = 0;
		return null;
	}

	public static void tick() {
		if (CHUNKS.isEmpty()) return;
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED) {
			reset();
			return;
		}
		byte[] chunk = CHUNKS.peek();
		if (ClientNet.send(Protocol.photoChunk(idx, chunk))) {   // so avanca se o quadro saiu
			CHUNKS.poll();
			idx++;
		}
	}

	public static void reset() {
		CHUNKS.clear();
		idx = 0;
	}
}
