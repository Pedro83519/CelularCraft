package com.celularcraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.Map;

/** Ultimo estado recebido do servidor e contadores locais (nao lidas, chamadas perdidas, gravacao). */
public final class ClientState {
	private ClientState() {}

	public static JsonObject state = new JsonObject();
	public static long receivedAt = System.currentTimeMillis();
	/** Quantas mensagens de cada conversa ja foram vistas. */
	public static final Map<String, Integer> seen = new HashMap<>();
	private static boolean initialized = false;
	/** Data da chamada mais recente que o usuario ja viu na aba Chamadas. */
	public static long callsSeenTs = Long.MAX_VALUE;
	public static long recStart = 0;
	private static String lastRecConv = "";

	private static String lastJson = "";

	/** Retorna false quando o estado e identico ao anterior (evita reconstruir a tela sem necessidade). */
	public static boolean set(String json) {
		if (json.equals(lastJson)) return false;
		lastJson = json;
		try {
			state = JsonParser.parseString(json).getAsJsonObject();
			receivedAt = System.currentTimeMillis();
			if (!initialized) {
				if (state.has("convs")) {
					for (var e : state.getAsJsonArray("convs")) {
						JsonObject c = e.getAsJsonObject();
						seen.put(c.get("id").getAsString(), c.get("n").getAsInt());
					}
				}
				callsSeenTs = newestHist();
				initialized = true;
			}
			String rc = state.has("recConv") ? state.get("recConv").getAsString() : "";
			if (rc.isEmpty()) recStart = 0;
			else if (!rc.equals(lastRecConv) || recStart == 0) recStart = System.currentTimeMillis();
			lastRecConv = rc;
		} catch (Exception ignored) {
		}
		return true;
	}

	public static boolean muted(String id) {
		JsonObject s = settings();
		if (!s.has("muted")) return false;
		for (var e : s.getAsJsonArray("muted")) if (e.getAsString().equals(id)) return true;
		return false;
	}

	public static void reset() {
		state = new JsonObject();
		seen.clear();
		initialized = false;
		lastJson = "";
		callsSeenTs = Long.MAX_VALUE;
		recStart = 0;
		lastRecConv = "";
	}

	/** true quando o servidor nao tem o mod (mensagens locais por /msg). Decidido por {@link ServerSupport}. */
	public static boolean isLocal() {
		return ServerSupport.local();
	}

	public static JsonObject call() {
		return state.has("call") ? state.getAsJsonObject("call") : null;
	}

	/** Meus cosmeticos equipados (posicao -> id), como o servidor confirmou. */
	public static JsonObject equipped() {
		return state.has("cos") && state.get("cos").isJsonObject() ? state.getAsJsonObject("cos") : new JsonObject();
	}

	/** O catalogo de cosmeticos do servidor e igual ao deste cliente? (false = faltam pacotes de um dos lados.) */
	public static boolean catalogMatches() {
		if (!state.has("catd")) return true;   // servidor mais antigo: nao sabemos, nao alarma
		return state.get("catd").getAsString().equals(com.celularcraft.cosmetics.Catalog.get().digest());
	}

	public static String me() {
		return state.has("me") ? state.get("me").getAsString() : "";
	}

	public static boolean ringingIn() {
		JsonObject c = call();
		return c != null && "in".equals(c.get("s").getAsString());
	}

	// ---- ajustes
	private static JsonObject settings() {
		return state.has("settings") ? state.getAsJsonObject("settings") : new JsonObject();
	}

	public static int setInt(String k) {
		JsonObject s = settings();
		return s.has(k) ? s.get(k).getAsInt() : 0;
	}

	public static String setStr(String k) {
		JsonObject s = settings();
		return s.has(k) && s.get(k).isJsonPrimitive() ? s.get(k).getAsString() : "";
	}

	public static boolean setBool(String k, boolean def) {
		JsonObject s = settings();
		return s.has(k) ? s.get(k).getAsBoolean() : def;
	}

	public static Theme theme() {
		return Theme.get(setInt("theme"));
	}

	// ---- nao lidas / perdidas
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

	public static long newestHist() {
		long best = 0;
		if (!state.has("hist")) return best;
		for (var e : state.getAsJsonArray("hist")) best = Math.max(best, e.getAsJsonObject().get("ts").getAsLong());
		return best;
	}

	public static void markCallsSeen() {
		callsSeenTs = newestHist();
	}

	public static int missedCalls() {
		int n = 0;
		if (!state.has("hist")) return 0;
		JsonArray h = state.getAsJsonArray("hist");
		for (var e : h) {
			JsonObject c = e.getAsJsonObject();
			if ("in".equals(c.get("dir").getAsString()) && !c.get("ok").getAsBoolean() && c.get("ts").getAsLong() > callsSeenTs) n++;
		}
		return n;
	}
}
