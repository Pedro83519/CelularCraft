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
	}

	private static Store store;
	private static Srv srv;
	private static long lastSend;
	private static String lastTarget = "";
	private static LocalCall call;
	private static boolean warnedWire;
	/** Instantes dos ultimos codigos de chamada enviados (limite: 6 a cada 10 s, para nao inundar o chat do servidor). */
	private static final java.util.ArrayDeque<Long> WIRE = new java.util.ArrayDeque<>();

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
		call = null;
		lastTarget = "";
		warnedWire = false;
		WIRE.clear();
	}

	private static LocalCall call() {
		if (call == null) call = new LocalCall(new LocalCall.Out() {
			@Override
			public void whisper(String peer, String code) {
				sendWire(peer, code);
			}

			@Override
			public void notice(String text) {
				Toasts.push("Chamada", text);
				HandNotice.set("Chamada", text, System.currentTimeMillis());
			}
		});
		return call;
	}

	/** Envia o codigo de chamada como /msg (com limite de frequencia). */
	private static void sendWire(String peer, String code) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || peer == null || !peer.matches("[A-Za-z0-9_.]{1,17}")) return;
		long now = System.currentTimeMillis();
		while (!WIRE.isEmpty() && now - WIRE.peekFirst() > 10_000) WIRE.pollFirst();
		if (WIRE.size() >= 6) return;
		WIRE.addLast(now);
		lastSend = now;
		lastTarget = peer;
		mc.getConnection().sendCommand("msg " + peer + " " + code);
	}

	private static boolean known(Minecraft mc, String name) {
		if (name == null || name.isBlank()) return false;
		try {
			if (mc.getConnection().getSuggestionsProvider().getOnlinePlayerNames().contains(name)) return true;
		} catch (Exception ignored) {
		}
		return srv != null && srv.names.contains(name);
	}

	/** Todo tick do cliente: a chamada que toca ha 30 s ou cujo outro lado saiu do servidor termina. */
	public static void tick(Minecraft mc) {
		if (call == null || mc.player == null || mc.getConnection() == null || !active()) return;
		long now = System.currentTimeMillis();
		boolean changed = call.tick(now);
		if (!changed && call.inCall()) {
			boolean online = true;
			try {
				online = mc.getConnection().getSuggestionsProvider().getOnlinePlayerNames().contains(call.peer());
			} catch (Exception ignored) {
			}
			if (!online) {
				Toasts.push("Chamada", call.peer() + " saiu do servidor");
				call.drop(now);
				changed = true;
			}
		}
		if (changed) push(mc);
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
			case "call" -> dial(mc, o.has("to") ? o.get("to").getAsString() : "", o.has("v") && o.get("v").getAsBoolean());
			case "accept" -> call().accept(System.currentTimeMillis());
			case "end" -> call().end(System.currentTimeMillis());
			case "mute" -> call().toggleMute();
			case "cam" -> call().toggleCam();
			case "pview" -> { }   // a vista (2a/3a pessoa) e desenhada aqui, no cliente de quem assiste
			default -> {
				ServerSupport.notice("Grupos e audios exigem o CelularCraft instalado no servidor");
				return;
			}
		}
		push(mc);
	}

	private static void dial(Minecraft mc, String to, boolean video) {
		if (to.isBlank() || to.equals(me(mc))) return;
		if (!known(mc, to)) {
			Toasts.push("Chamada", to + " nao esta online");
			return;
		}
		if (call().dial(to, video, System.currentTimeMillis()) && !warnedWire) {
			warnedWire = true;
			Toasts.push("Sem plugin", "Quem nao tem o mod ve um codigo no chat");
		}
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
		lastTarget = other;
		mc.getConnection().sendCommand("msg " + other + " " + text);
		addMsg(conv(me, other), me, text);
	}

	// ------------------------------------------------------------ mensagens recebidas do chat
	/** Retorna true se a mensagem foi consumida (nao deve aparecer no chat). */
	public static boolean onGameMessage(Component msg) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !active()) return false;
		load(mc);
		String me = me(mc);
		long now = System.currentTimeMillis();
		boolean incoming;
		String other, body;
		boolean certain;   // formato do proprio Minecraft (traducao), nao um texto que parece mensagem
		if (msg.getContents() instanceof TranslatableContents tc) {
			Object[] args = tc.getArgs();
			String key = tc.getKey();
			if (args.length >= 2 && "commands.message.display.incoming".equals(key)) {
				incoming = true;
				other = WhisperParser.strip(text(args[0]));
				body = text(args[1]);
				certain = true;
			} else if (args.length >= 2 && "commands.message.display.outgoing".equals(key)) {
				incoming = false;
				other = WhisperParser.strip(text(args[0]));
				body = text(args[1]);
				certain = true;
			} else {
				return false;
			}
		} else {
			// plugins (Essentials etc.) enviam texto pronto: so conta se o formato for reconhecido E for de um jogador conhecido
			WhisperParser.Parsed w = WhisperParser.parse(msg.getString(), me);
			if (w == null) return false;
			incoming = w.incoming();
			other = w.other();
			body = w.body();
			certain = false;
		}
		if (other.isBlank() || other.equals(me)) return false;
		LocalCall.Wire wire = LocalCall.decode(body);
		if (!incoming) {
			// eco do que EU enviei: esconde (o app ja mostra a mensagem / a chamada)
			return wire != null || (now - lastSend < 5000 && (certain || other.equals(lastTarget)));
		}
		if (!certain && !known(mc, other)) return false;
		if (wire != null) {
			if (!known(mc, other)) return false;
			PhoneData.Settings s = settings();
			if (wire.kind() == LocalCall.Kind.RING && !call().inCall() && (s.dnd || s.muted.contains(other))) {
				sendWire(other, LocalCall.encode(LocalCall.Kind.BUSY, false));
				return true;
			}
			boolean wasIn = call().inCall();
			call().onWire(other, wire, now);
			if (!wasIn && call().inCall() && !call().active()) {
				Toasts.push("Chamada de " + other, wire.flag() ? "Videochamada" : "Chamada de voz");
				HandNotice.set(other, wire.flag() ? "Videochamada recebida" : "Chamada recebida", now);
				if (s.ring && !s.dnd) CelularCraftClient.playSfx(0, s.tone);
				push(mc);
				// como no servidor com o mod: o celular da mao sobe sozinho; sem ele, abre a tela da chamada
				if (mc.screen == null) {
					if (PhoneHud.hand3dActive()) PhoneHud.out = true;
					else mc.setScreen(PhoneHud.instance());
				}
				return true;
			}
			push(mc);
			return true;
		}
		addMsg(conv(me, other), other, body);
		PhoneData.Settings s = settings();
		if (s.notif && !s.dnd && !s.muted.contains(other)) {
			Toasts.push(other, body);
			HandNotice.set(other, body, now);   // aparece na tela do celular da mao, nao no chat
			CelularCraftClient.playSfx(1, s.msgSound);
		}
		push(mc);
		return true;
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
		sj.addProperty("bio", s.bio == null ? "" : s.bio);
		sj.addProperty("banner", s.banner);
		JsonArray muted = new JsonArray();
		for (String m : s.muted) muted.add(m);
		sj.add("muted", muted);
		root.add("settings", sj);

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
		root.add("hist", call == null ? new JsonArray() : call.histJson());
		if (call != null) {
			JsonObject cj = call.callJson(System.currentTimeMillis());
			if (cj != null) root.add("call", cj);
		}
		return root;
	}
}
