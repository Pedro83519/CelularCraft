package com.celularcraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.Map;

/** Ultimo estado recebido do servidor. */
public final class ClientState {
	private ClientState() {}

	public static JsonObject state = new JsonObject();
	public static long receivedAt = System.currentTimeMillis();
	/** Quantas mensagens de cada conversa ja foram vistas (para o contador de nao lidas). */
	public static final Map<String, Integer> seen = new HashMap<>();
	private static boolean initialized = false;

	public static void set(String json) {
		try {
			state = JsonParser.parseString(json).getAsJsonObject();
			receivedAt = System.currentTimeMillis();
			if (!initialized && state.has("convs")) {
				JsonArray convs = state.getAsJsonArray("convs");
				for (int i = 0; i < convs.size(); i++) {
					JsonObject c = convs.get(i).getAsJsonObject();
					seen.put(c.get("id").getAsString(), c.get("n").getAsInt());
				}
				initialized = true;
			}
		} catch (Exception ignored) {
		}
	}

	public static JsonObject call() {
		return state.has("call") ? state.getAsJsonObject("call") : null;
	}

	public static int unread(JsonObject conv) {
		int n = conv.get("n").getAsInt();
		return Math.max(0, n - seen.getOrDefault(conv.get("id").getAsString(), 0));
	}

	public static int totalUnread() {
		int sum = 0;
		if (!state.has("convs")) return 0;
		for (var e : state.getAsJsonArray("convs")) sum += unread(e.getAsJsonObject());
		return sum;
	}

	public static String me() {
		return state.has("me") ? state.get("me").getAsString() : "";
	}

	public static boolean ringingIn() {
		JsonObject c = call();
		return c != null && "in".equals(c.get("s").getAsString());
	}
}
