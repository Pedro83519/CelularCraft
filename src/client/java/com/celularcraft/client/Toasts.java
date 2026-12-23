package com.celularcraft.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Notificacoes do celular (canto superior direito): mensagem nova, foto salva, etc. Desenhadas pelo HUD. */
public final class Toasts {
	private Toasts() {}

	private record Toast(String title, String body, long at) {}

	private static final List<Toast> LIST = new ArrayList<>();
	private static final long LIFE_MS = 3600, ANIM_MS = 220;
	private static final int MAX = 3;

	public static void push(String title, String body) {
		LIST.add(new Toast(title == null ? "" : title, body == null ? "" : body, System.currentTimeMillis()));
		while (LIST.size() > MAX) LIST.remove(0);
	}

	public static void reset() {
		LIST.clear();
		HandNotice.clear();
	}

	public static void render(GuiGraphics g, Font font, int screenW) {
		if (LIST.isEmpty()) return;
		long now = System.currentTimeMillis();
		LIST.removeIf(t -> now - t.at() > LIFE_MS);
		int w = 128, h = 26, y = 6;
		for (Toast t : LIST) {
			long age = now - t.at();
			float in = Math.min(1f, age / (float) ANIM_MS);
			float out = Math.min(1f, (LIFE_MS - age) / (float) ANIM_MS);
			float k = Math.min(in, out);
			float e = 1f - (1f - k) * (1f - k);
			int x = screenW - 6 - Math.round(w * e) - 0;
			int a = (int) (240 * e);
			if (a < 8) continue;
			Draw.rrect(g, x, y, w, h, (a << 24) | 0x14151A);
			Draw.rrect(g, x, y, 3, h, (a << 24) | 0x0A84FF);
			g.drawString(font, font.plainSubstrByWidth(t.title(), w - 12), x + 8, y + 4, (a << 24) | 0xFFFFFF, false);
			g.drawString(font, font.plainSubstrByWidth(t.body(), w - 12), x + 8, y + 15, (a << 24) | 0xA8AEBB, false);
			y += h + 4;
		}
	}

	public static boolean active() {
		return !LIST.isEmpty();
	}

	/** Atalho para mensagens de sistema (foto salva etc.). */
	public static void info(String text) {
		push("CelularCraft", text);
	}

	/** Quantidade de mensagens de cada conversa no estado. */
	public static Map<String, Integer> counts(JsonObject state) {
		Map<String, Integer> m = new HashMap<>();
		if (state == null || !state.has("convs")) return m;
		for (var e : state.getAsJsonArray("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (c.has("id") && c.has("n")) m.put(c.get("id").getAsString(), c.get("n").getAsInt());
		}
		return m;
	}

	/** Cria um aviso para cada conversa que ganhou mensagem de outra pessoa (respeita Notificacoes, Nao perturbe e silenciados). */
	public static void onState(Map<String, Integer> before, JsonObject state) {
		if (before.isEmpty() || !state.has("convs")) return;   // primeiro estado: nada e "novo"
		if (!ClientState.setBool("notif", true) || ClientState.setBool("dnd", false)) return;
		String me = ClientState.me();
		for (var e : state.getAsJsonArray("convs")) {
			JsonObject c = e.getAsJsonObject();
			String id = c.get("id").getAsString();
			Integer old = before.get(id);
			int n = c.get("n").getAsInt();
			if (old == null || n <= old) continue;
			JsonArray msgs = c.getAsJsonArray("msgs");
			if (msgs.size() == 0) continue;
			JsonObject m = msgs.get(msgs.size() - 1).getAsJsonObject();
			if (m.has("fid") && m.get("fid").getAsString().equals(me)) continue;
			if (!c.get("group").getAsBoolean() && ClientState.muted(otherOf(id, me))) continue;
			String body;
			if (m.has("ph")) body = "Enviou uma foto";
			else if (m.has("a") && m.get("a").getAsInt() > 0) body = "Enviou um audio";
			else body = m.has("t") ? m.get("t").getAsString() : "";
			String who = c.has("name") ? c.get("name").getAsString() : "Mensagem";
			push(who, body);
			HandNotice.set(who, body, System.currentTimeMillis());
		}
	}

	private static String otherOf(String dmId, String me) {
		if (!dmId.startsWith("dm:")) return "";
		String[] p = dmId.split(":");
		return p.length == 3 ? (p[1].equals(me) ? p[2] : p[1]) : "";
	}
}
