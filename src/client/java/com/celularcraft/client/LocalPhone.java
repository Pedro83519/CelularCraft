package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhoneData;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Modo local: usado quando o servidor NAO tem o CelularCraft. So mensagens privadas, usando /msg do proprio
 * Minecraft (mensagens de outros jogadores sao lidas do chat e guardadas neste computador).
 * Chamadas, videochamadas, audios e grupos exigem o mod no servidor.
 */
public final class LocalPhone {
	private LocalPhone() {}

	private static final Gson GSON = new Gson();

	private static class Srv {
		List<String> names = new ArrayList<>();
		List<PhoneData.Conv> convs = new ArrayList<>();
		PhoneData.Settings settings;   // ajustes deste servidor (null em arquivos antigos: herda os globais)
	}

	private static class Store {
		PhoneData.Settings settings = new PhoneData.Settings();
		Map<String, Srv> servers = new HashMap<>();
		/** Cosmeticos equipados no modo local (posicao -> id); valem em todos os servidores sem o CelularCraft deste computador. */
		Map<String, String> equipped = new java.util.LinkedHashMap<>();
	}

	private static Store store;
	private static Srv srv;
	private static long lastSend;

	/** Modo LOCAL ativo? Decidido por {@link ServerSupport} (nao por um canSend() solto no momento da acao). */
	public static boolean active() {
		return Minecraft.getInstance().getConnection() != null && ServerSupport.local();
	}

	/** Chamado quando o servidor foi identificado como sem CelularCraft: carrega os dados deste servidor e monta o estado. */
	public static void activate(Minecraft mc) {
		if (mc.player == null) return;
		load(mc);
		push(mc);
	}

	public static void reset() {
		store = null;
		srv = null;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("celularcraft-local.json");
	}

	private static void load(Minecraft mc) {
		if (store != null && srv != null) return;
		try {
			Path f = file();
			if (Files.exists(f)) store = GSON.fromJson(Files.readString(f), Store.class);
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao carregar dados locais", e);
		}
		if (store == null) store = new Store();
		if (store.servers == null) store.servers = new HashMap<>();
		if (store.equipped == null) store.equipped = new java.util.LinkedHashMap<>();
		String raw = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "local";
		String key = normalizeKey(raw);
		Srv found = store.servers.get(key);
		if (found == null && !raw.equals(key)) {   // migra dados salvos com a chave antiga (sem normalizar)
			found = store.servers.remove(raw);
			if (found != null) store.servers.put(key, found);
		}
		if (found == null) {
			found = new Srv();
			store.servers.put(key, found);
		}
		if (found.names == null) found.names = new ArrayList<>();
		if (found.convs == null) found.convs = new ArrayList<>();
		srv = found;
	}

	/**
	 * Mesmo servidor digitado de formas diferentes (maiusculas, ponto final, porta padrao) usa a mesma chave; antes cada
	 * variacao criava um conjunto novo de conversas e ajustes, e os dados pareciam "sumir".
	 */
	static String normalizeKey(String ip) {
		String k = ip == null ? "" : ip.trim().toLowerCase(Locale.ROOT);
		if (k.endsWith(":25565")) k = k.substring(0, k.length() - 6);
		while (k.endsWith(".")) k = k.substring(0, k.length() - 1);
		return k.isEmpty() ? "local" : k;
	}

	/** Ajustes do servidor atual (a primeira vez herda os ajustes globais do formato antigo). */
	private static PhoneData.Settings settings() {
		if (srv.settings == null) {
			PhoneData.Settings base = store.settings != null ? store.settings : new PhoneData.Settings();
			srv.settings = GSON.fromJson(GSON.toJson(base), PhoneData.Settings.class);
		}
		return srv.settings;
	}

	private static void save() {
		try {
			Files.writeString(file(), GSON.toJson(store));
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao salvar dados locais", e);
		}
	}

	private static String me(Minecraft mc) {
		return mc.player.getName().getString();
	}

	// ------------------------------------------------------------ acoes vindas da interface
	public static void handle(JsonObject o) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) return;
		load(mc);
		String a = o.has("a") ? o.get("a").getAsString() : "";
		switch (a) {
			case "sync" -> { }
			case "set" -> setSetting(o.has("k") ? o.get("k").getAsString() : "", o.get("v"));
			case "profile" -> setProfile(o);
			case "mutec" -> muteContact(o.has("id") ? o.get("id").getAsString() : "");
			case "msg" -> sendMsg(mc, o.has("c") ? o.get("c").getAsString() : "", o.has("t") ? o.get("t").getAsString() : "");
			case "equip" -> equip(o.has("id") && o.get("id").isJsonPrimitive() ? o.get("id").getAsString() : "");
			case "unequip" -> unequip(o.has("s") && o.get("s").isJsonPrimitive() ? o.get("s").getAsString() : "");
			default -> {
				ServerSupport.notice("Chamadas, grupos e audios exigem o CelularCraft instalado no servidor");
				return;
			}
		}
		push(mc);
	}

	/** Cosmetico no modo local: a posicao vem do catalogo (como no servidor); id desconhecido e recusado. Os efeitos so aparecem para voce. */
	private static void equip(String id) {
		com.celularcraft.cosmetics.Catalog.Item it = com.celularcraft.cosmetics.Catalog.get().item(id);
		if (it == null) {
			ServerSupport.notice("Cosmetico desconhecido");
			return;
		}
		store.equipped.put(it.slot.key(), it.id);
		save();
	}

	private static void unequip(String slot) {
		if ("all".equals(slot)) store.equipped.clear();
		else if (com.celularcraft.cosmetics.Slot.of(slot) != null) store.equipped.remove(slot);
		else return;
		save();
	}

	/** Cosmeticos equipados validos (so ids que existem e batem com a posicao), para o desenho local e a interface. */
	public static Map<String, String> equippedLocal() {
		Map<String, String> out = new java.util.LinkedHashMap<>();
		if (store == null || store.equipped == null) return out;
		com.celularcraft.cosmetics.Catalog cat = com.celularcraft.cosmetics.Catalog.get();
		for (Map.Entry<String, String> e : store.equipped.entrySet()) {
			com.celularcraft.cosmetics.Catalog.Item it = cat.item(e.getValue());
			if (it != null && it.slot.key().equals(e.getKey())) out.put(e.getKey(), it.id);
		}
		return out;
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	private static void setSetting(String k, JsonElement v) {
		if (v == null || !v.isJsonPrimitive()) return;
		PhoneData.Settings s = settings();
		try {
			switch (k) {
				case "theme" -> s.theme = clamp(v.getAsInt(), 0, 3);
				case "wallpaper" -> s.wallpaper = clamp(v.getAsInt(), 0, 3);
				case "tone" -> {
					s.tone = clamp(v.getAsInt(), 0, 2);
					CelularCraftClient.playSfx(0, s.tone);
				}
				case "msgSound" -> {
					s.msgSound = clamp(v.getAsInt(), 0, 2);
					CelularCraftClient.playSfx(1, s.msgSound);
				}
				case "notif" -> s.notif = v.getAsBoolean();
				case "ring" -> s.ring = v.getAsBoolean();
				case "dnd" -> s.dnd = v.getAsBoolean();
				case "fx" -> s.fx = v.getAsBoolean();
				default -> { return; }
			}
		} catch (Exception e) {
			return;
		}
		save();
	}

	/** Perfil local (so neste computador): frase e cor do banner. A mesma limpeza que o servidor faz. */
	private static void setProfile(JsonObject o) {
		PhoneData.Settings s = settings();
		if (o.has("bio") && o.get("bio").isJsonPrimitive()) s.bio = cleanBio(o.get("bio").getAsString());
		if (o.has("banner") && o.get("banner").isJsonPrimitive()) {
			try {
				s.banner = clamp(o.get("banner").getAsInt(), 0, 7);
			} catch (Exception ignored) {
			}
		}
		save();
	}

	static String cleanBio(String raw) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char ch = raw.charAt(i);
			sb.append(ch < 32 || ch == 127 || ch == '\u00a7' ? ' ' : ch);
		}
		String t = sb.toString().trim().replaceAll(" {2,}", " ");
		return t.length() > 40 ? t.substring(0, 40).trim() : t;
	}

	private static void muteContact(String id) {
		if (id.isBlank() || id.length() > 32) return;
		PhoneData.Settings st = settings();
		if (!st.muted.remove(id)) st.muted.add(id);
		save();
	}

	private static PhoneData.Conv conv(String me, String other) {
		String id = CelularCraft.dmId(me, other);
		for (PhoneData.Conv c : srv.convs) if (c.id.equals(id)) return c;
		PhoneData.Conv c = new PhoneData.Conv();
		c.id = id;
		c.members.add(me);
		c.members.add(other);
		srv.convs.add(c);
		if (!srv.names.contains(other)) srv.names.add(other);
		return c;
	}

	private static void addMsg(PhoneData.Conv c, String from, String text) {
		PhoneData.Msg m = new PhoneData.Msg();
		m.from = from;
		m.text = text;
		m.ts = System.currentTimeMillis();
		c.msgs.add(m);
		c.total++;
		while (c.msgs.size() > 150) c.msgs.remove(0);
		c.last = m.ts;
		save();
	}

	private static void sendMsg(Minecraft mc, String convId, String text) {
		text = text.trim();
		if (text.isEmpty() || text.length() > 120 || !convId.startsWith("dm:")) return;
		String me = me(mc);
		String[] p = convId.split(":");
		if (p.length != 3) return;
		String other = p[1].equals(me) ? p[2] : p[1];
		if (!convId.equals(CelularCraft.dmId(me, other)) || other.isBlank() || other.equals(me)) return;
		lastSend = System.currentTimeMillis();
		mc.getConnection().sendCommand("msg " + other + " " + text);
		addMsg(conv(me, other), me, text);
	}

	// ------------------------------------------------------------ mensagens recebidas do chat
	/** Retorna true se a mensagem foi consumida (nao deve aparecer no chat). */
	public static boolean onGameMessage(Component msg) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !active()) return false;
		if (!(msg.getContents() instanceof TranslatableContents tc)) return false;
		Object[] args = tc.getArgs();
		if (args.length < 2) return false;
		String key = tc.getKey();
		if ("commands.message.display.incoming".equals(key)) {
			load(mc);
			String from = text(args[0]);
			String body = text(args[1]);
			if (from.isBlank()) return false;
			addMsg(conv(me(mc), from), from, body);
			PhoneData.Settings s = settings();
			if (s.notif && !s.dnd && !s.muted.contains(from)) {
				mc.player.displayClientMessage(Component.literal("Mensagem de " + from + ": " + body), true);
				CelularCraftClient.playSfx(1, s.msgSound);
			}
			push(mc);
			return true;
		}
		// eco do /msg enviado pelo celular: esconde (o app ja mostra a mensagem)
		return "commands.message.display.outgoing".equals(key) && System.currentTimeMillis() - lastSend < 4000;
	}

	private static String text(Object o) {
		return o instanceof Component c ? c.getString() : String.valueOf(o);
	}

	// ------------------------------------------------------------ estado para a interface
	private static void push(Minecraft mc) {
		ClientState.set(buildState(mc).toString());
		if (mc.screen instanceof PhoneScreen ps) ps.onState();
		else PhoneHud.refresh();
	}

	private static JsonObject buildState(Minecraft mc) {
		String me = me(mc);
		JsonObject root = new JsonObject();
		root.addProperty("me", me);
		root.addProperty("phone", true);
		root.addProperty("local", true);

		PhoneData.Settings s = settings();
		JsonObject sj = new JsonObject();
		sj.addProperty("theme", s.theme);
		sj.addProperty("wallpaper", s.wallpaper);
		sj.addProperty("tone", s.tone);
		sj.addProperty("msgSound", s.msgSound);
		sj.addProperty("notif", s.notif);
		sj.addProperty("ring", s.ring);
		sj.addProperty("dnd", s.dnd);
		sj.addProperty("fx", s.fx);
		sj.addProperty("bio", s.bio == null ? "" : s.bio);
		sj.addProperty("banner", s.banner);
		JsonArray muted = new JsonArray();
		for (String m : s.muted) muted.add(m);
		sj.add("muted", muted);
		root.add("settings", sj);
		JsonObject cos = new JsonObject();
		for (Map.Entry<String, String> e : equippedLocal().entrySet()) cos.addProperty(e.getKey(), e.getValue());
		root.add("cos", cos);

		List<String> online = new ArrayList<>();
		try {
			online.addAll(mc.getConnection().getSuggestionsProvider().getOnlinePlayerNames());
		} catch (Exception ignored) {
		}
		JsonArray contacts = new JsonArray();
		List<String> all = new ArrayList<>(online);
		for (String n : srv.names) if (!all.contains(n)) all.add(n);
		for (String n : all) {
			if (n.equals(me)) continue;
			JsonObject c = new JsonObject();
			c.addProperty("id", n);
			c.addProperty("name", n);
			c.addProperty("on", online.contains(n));
			c.addProperty("busy", false);
			c.addProperty("dnd", false);
			contacts.add(c);
		}
		root.add("contacts", contacts);

		List<PhoneData.Conv> list = new ArrayList<>(srv.convs);
		list.sort((x, y) -> Long.compare(y.last, x.last));
		JsonArray convs = new JsonArray();
		for (PhoneData.Conv c : list) {
			if (convs.size() >= 25) break;
			JsonObject j = new JsonObject();
			j.addProperty("id", c.id);
			j.addProperty("group", false);
			String title = "?";
			for (String m : c.members) if (!m.equals(me)) title = m;
			j.addProperty("name", title);
			j.addProperty("n", Math.max(c.total, c.msgs.size()));
			JsonArray msgs = new JsonArray();
			for (int i = Math.max(0, c.msgs.size() - 30); i < c.msgs.size(); i++) {
				PhoneData.Msg m = c.msgs.get(i);
				JsonObject mj = new JsonObject();
				mj.addProperty("fid", m.from);
				mj.addProperty("f", m.from);
				mj.addProperty("t", m.text == null ? "" : m.text);
				mj.addProperty("a", 0);
				mj.addProperty("id", "");
				mj.addProperty("ts", m.ts);
				msgs.add(mj);
			}
			j.add("msgs", msgs);
			convs.add(j);
		}
		root.add("convs", convs);
		root.add("hist", new JsonArray());
		return root;
	}
}
