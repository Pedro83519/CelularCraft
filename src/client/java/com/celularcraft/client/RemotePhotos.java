package com.celularcraft.client;

import com.celularcraft.PhonePayloads;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fotos recebidas pelo servidor (nas conversas). Ficam so na memoria (no maximo 8 fotos / 2 MB) ate o jogador salvar na galeria.
 * Cada foto e pedida uma vez (com intervalo entre tentativas) e so aceita se foi pedida e e um PNG valido.
 */
public final class RemotePhotos {
	private RemotePhotos() {}

	private static final int MAX_COUNT = 8;
	private static final int MAX_TOTAL = 2_000_000;
	private static final long RETRY_MS = 6000;
	private static final int MAX_INFLIGHT = 3;

	private static final LinkedHashMap<String, byte[]> BYTES = new LinkedHashMap<>(16, 0.75f, true);
	private static final Map<String, Long> ASKED = new HashMap<>();
	private static int total = 0;

	public static boolean valid(String id) {
		return id != null && id.matches("[a-f0-9]{16}");
	}

	public static byte[] get(String id) {
		return BYTES.get(id);
	}

	public static boolean has(String id) {
		return BYTES.containsKey(id);
	}

	/** Pede a foto ao servidor se ainda nao esta na memoria. */
	public static void request(String id) {
		if (!valid(id) || BYTES.containsKey(id) || ServerSupport.status() != ServerSupport.Status.SUPPORTED) return;
		long now = System.currentTimeMillis();
		ASKED.values().removeIf(t -> now - t > 20000);
		Long last = ASKED.get(id);
		if (last != null && now - last < RETRY_MS) return;
		if (ASKED.size() >= MAX_INFLIGHT && last == null) return;
		ASKED.put(id, now);
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		PhoneScreen.action("pget", o);
	}

	public static void onReceive(String id, byte[] data) {
		if (!valid(id) || !ASKED.containsKey(id) || !PhonePayloads.validPhoto(data)) return;
		ASKED.remove(id);
		byte[] old = BYTES.put(id, data);
		if (old != null) total -= old.length;
		total += data.length;
		Iterator<Map.Entry<String, byte[]>> it = BYTES.entrySet().iterator();
		while ((BYTES.size() > MAX_COUNT || total > MAX_TOTAL) && it.hasNext()) {
			Map.Entry<String, byte[]> e = it.next();
			if (e.getKey().equals(id)) continue;
			total -= e.getValue().length;
			it.remove();
			PhotoTextures.drop("r:" + e.getKey());
		}
	}

	public static void forget(String id) {
		byte[] b = BYTES.remove(id);
		if (b != null) total -= b.length;
		PhotoTextures.drop("r:" + id);
	}

	public static void reset() {
		BYTES.clear();
		ASKED.clear();
		total = 0;
	}
}
