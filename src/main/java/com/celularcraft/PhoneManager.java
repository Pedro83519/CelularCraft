package com.celularcraft;

import com.celularcraft.voice.PhoneVoicePlugin;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.storage.LevelResource;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Toda a logica do celular no servidor: contatos, conversas, grupos, chamadas e audios. */
public class PhoneManager {
	public static final PhoneManager I = new PhoneManager();
	private static final Gson GSON = new Gson();
	private static final int MAX_FRAMES = 1500;   // 30 s de audio (20 ms por frame)
	private static final int MIN_FRAMES = 10;     // 0,2 s
	private static final int STATE_MSGS = 25;
	private static final int STATE_CONVS = 20;
	private static final int RING_TICKS = 600;    // 30 s tocando

	// ---------- dados salvos ----------
	public static class Msg {
		public String from;   // uuid
		public String text;
		public int frames;    // >0 = mensagem de audio
		public String audio;  // id do arquivo de audio
	}

	public static class Conv {
		public String id;
		public String name;           // so grupos
		public boolean group;
		public List<String> members = new ArrayList<>();
		public List<Msg> msgs = new ArrayList<>();
		public long last;
		public int total;             // total de mensagens ja enviadas (so cresce)
	}

	public static class Data {
		public Map<String, String> names = new LinkedHashMap<>();
		public List<Conv> convs = new ArrayList<>();
	}

	// ---------- estado em memoria ----------
	static class Call {
		UUID caller, callee;
		boolean video, active;
		long startTick, activeTick;
		boolean muteCaller, muteCallee;
		boolean camCaller = true, camCallee = true;

		UUID other(UUID me) { return me.equals(caller) ? callee : caller; }
		boolean isMuted(UUID me) { return me.equals(caller) ? muteCaller : muteCallee; }
		boolean cam(UUID me) { return me.equals(caller) ? camCaller : camCallee; }
	}

	static class Rec {
		String conv;
		final List<byte[]> frames = Collections.synchronizedList(new ArrayList<>());
	}

	private MinecraftServer server;
	private Data data = new Data();
	private Path dir;
	private long tick;
	private final Map<UUID, Call> calls = new ConcurrentHashMap<>();
	private final Map<UUID, Rec> recs = new ConcurrentHashMap<>();

	// ---------- ciclo de vida ----------
	public void onServerStart(MinecraftServer s) {
		server = s;
		dir = s.getWorldPath(LevelResource.ROOT).resolve("celularcraft");
		try {
			Files.createDirectories(dir.resolve("audio"));
			Path f = dir.resolve("data.json");
			if (Files.exists(f)) {
				Data d = GSON.fromJson(Files.readString(f), Data.class);
				if (d != null) data = d;
			}
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao carregar dados do celular", e);
		}
	}

	public void onServerStop(MinecraftServer s) {
		save();
		calls.clear();
		recs.clear();
		server = null;
	}

	private synchronized void save() {
		if (dir == null) return;
		try {
			Files.writeString(dir.resolve("data.json"), GSON.toJson(data));
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao salvar dados do celular", e);
		}
	}

	public void onJoin(ServerPlayer p) {
		data.names.put(p.getUUID().toString(), p.getName().getString());
		save();
		for (ServerPlayer o : server.getPlayerList().getPlayers()) sendState(o);
	}

	public void onLeave(ServerPlayer p) {
		UUID id = p.getUUID();
		recs.remove(id);
		PhoneVoicePlugin.stop(id);
		if (calls.containsKey(id)) endCall(id);
		if (server != null) {
			for (ServerPlayer o : server.getPlayerList().getPlayers()) {
				if (!o.getUUID().equals(id)) sendState(o);
			}
		}
	}

	// ---------- tick ----------
	public void tick() {
		tick++;
		if (server == null) return;
		for (Call c : new HashSet<>(calls.values())) {
			if (!c.active) {
				long age = tick - c.startTick;
				if (age > RING_TICKS) {
					endCall(c.caller);
					continue;
				}
				if (age % 40 == 0) {
					ServerPlayer callee = online(c.callee);
					ServerPlayer caller = online(c.caller);
					if (callee != null) {
						callee.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1.0f, 1.3f);
						callee.displayClientMessage(Component.literal("Chamada de " + name(c.caller) + " - abra o celular"), true);
					}
					if (caller != null) {
						caller.displayClientMessage(Component.literal("Chamando " + name(c.callee) + "..."), true);
					}
				}
			} else if (tick % 20 == 0) {
				String t = fmt((int) ((tick - c.activeTick) / 20));
				ServerPlayer a = online(c.caller);
				ServerPlayer b = online(c.callee);
				if (a != null) a.displayClientMessage(Component.literal("Em chamada com " + name(c.callee) + "  " + t), true);
				if (b != null) b.displayClientMessage(Component.literal("Em chamada com " + name(c.caller) + "  " + t), true);
			}
		}
		for (UUID id : new ArrayList<>(recs.keySet())) {
			Rec r = recs.get(id);
			if (r != null && r.frames.size() >= MAX_FRAMES) {
				ServerPlayer p = online(id);
				if (p != null) stopRec(p, true); else recs.remove(id);
			}
		}
	}

	// ---------- voz (chamado pela thread do Simple Voice Chat) ----------
	public boolean onMic(UUID id, byte[] opus) {
		Rec r = recs.get(id);
		if (r != null) {
			if (r.frames.size() < MAX_FRAMES) r.frames.add(opus.clone());
			return true;
		}
		Call c = calls.get(id);
		if (c != null && c.active) {
			if (c.isMuted(id)) return true;
			MinecraftServer s = server;
			if (s != null) {
				ServerPlayer o = s.getPlayerList().getPlayer(c.other(id));
				if (o != null) PhoneVoicePlugin.forward(id, o, opus);
			}
			return true;
		}
		return false;
	}

	// ---------- comandos vindos do cliente ----------
	public void handle(ServerPlayer p, String raw) {
		if (server == null) return;
		JsonObject o;
		try {
			o = JsonParser.parseString(raw).getAsJsonObject();
		} catch (Exception e) {
			return;
		}
		String a = str(o, "a");
		UUID me = p.getUUID();
		data.names.put(me.toString(), p.getName().getString());
		switch (a) {
			case "sync" -> sendState(p);
			case "msg" -> sendText(p, str(o, "c"), str(o, "t"));
			case "grp" -> createGroup(p, str(o, "n"), o.has("m") ? o.getAsJsonArray("m") : new JsonArray());
			case "call" -> startCall(p, parse(str(o, "to")), o.has("v") && o.get("v").getAsBoolean());
			case "accept" -> {
				Call c = calls.get(me);
				if (c != null && !c.active && c.callee.equals(me)) {
					c.active = true;
					c.activeTick = tick;
					refresh(c);
				}
			}
			case "end" -> endCall(me);
			case "mute" -> {
				Call c = calls.get(me);
				if (c != null) {
					if (me.equals(c.caller)) c.muteCaller = !c.muteCaller; else c.muteCallee = !c.muteCallee;
					refresh(c);
				}
			}
			case "cam" -> {
				Call c = calls.get(me);
				if (c != null && c.video) {
					if (me.equals(c.caller)) c.camCaller = !c.camCaller; else c.camCallee = !c.camCallee;
					refresh(c);
				}
			}
			case "rec" -> startRec(p, str(o, "c"));
			case "recstop" -> stopRec(p, true);
			case "reccancel" -> stopRec(p, false);
			case "play" -> playAudio(p, str(o, "id"));
			default -> { }
		}
	}

	// ---------- mensagens e grupos ----------
	private void sendText(ServerPlayer p, String convId, String text) {
		text = text.trim();
		if (text.isEmpty()) return;
		if (text.length() > 120) text = text.substring(0, 120);
		Conv c = findOrCreate(p.getUUID(), convId);
		if (c == null) return;
		addMsg(c, p.getUUID(), text, 0, null, true);
	}

	private void createGroup(ServerPlayer p, String name, JsonArray members) {
		name = name.trim();
		if (name.isEmpty()) name = "Grupo";
		if (name.length() > 24) name = name.substring(0, 24);
		Conv c = new Conv();
		c.id = "g:" + UUID.randomUUID().toString().substring(0, 8);
		c.group = true;
		c.name = name;
		c.members.add(p.getUUID().toString());
		for (int i = 0; i < members.size() && i < 30; i++) {
			String m = members.get(i).getAsString();
			if (data.names.containsKey(m) && !c.members.contains(m)) c.members.add(m);
		}
		if (c.members.size() < 2) return;
		data.convs.add(c);
		addMsg(c, p.getUUID(), "Grupo criado", 0, null, false);
	}

	/** Procura a conversa; se for uma DM ainda inexistente, cria. Retorna null se o jogador nao participa. */
	private Conv findOrCreate(UUID me, String id) {
		for (Conv c : data.convs) {
			if (c.id.equals(id)) return c.members.contains(me.toString()) ? c : null;
		}
		if (id.startsWith("dm:")) {
			String[] parts = id.split(":");
			if (parts.length == 3 && (parts[1].equals(me.toString()) || parts[2].equals(me.toString()))
				&& data.names.containsKey(parts[1]) && data.names.containsKey(parts[2])
				&& id.equals(CelularCraft.dmId(parts[1], parts[2]))) {
				Conv c = new Conv();
				c.id = id;
				c.members.add(parts[1]);
				c.members.add(parts[2]);
				data.convs.add(c);
				return c;
			}
		}
		return null;
	}

	private void addMsg(Conv c, UUID from, String text, int frames, String audio, boolean notify) {
		Msg m = new Msg();
		m.from = from.toString();
		m.text = text;
		m.frames = frames;
		m.audio = audio;
		c.msgs.add(m);
		c.total++;
		while (c.msgs.size() > 100) c.msgs.remove(0);
		c.last = System.currentTimeMillis();
		save();
		for (String s : c.members) {
			ServerPlayer o = online(parse(s));
			if (o == null) continue;
			if (notify && !o.getUUID().equals(from)) {
				String pre = frames > 0 ? "[audio]" : text;
				String who = c.group ? name(from) + " em " + c.name : name(from);
				o.displayClientMessage(Component.literal("Mensagem de " + who + ": " + pre), true);
				o.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.8f, 1.5f);
			}
			sendState(o);
		}
	}

	// ---------- chamadas ----------
	private void startCall(ServerPlayer p, UUID target, boolean video) {
		UUID me = p.getUUID();
		if (target == null || target.equals(me)) return;
		ServerPlayer t = online(target);
		if (t == null) {
			p.displayClientMessage(Component.literal("Contato offline"), true);
			return;
		}
		if (calls.containsKey(me) || calls.containsKey(target)) {
			p.displayClientMessage(Component.literal("Linha ocupada"), true);
			return;
		}
		if (!PhoneVoicePlugin.available()) {
			p.displayClientMessage(Component.literal("Simple Voice Chat nao esta ativo no servidor"), true);
			return;
		}
		if (recs.containsKey(me)) stopRec(p, false);
		Call c = new Call();
		c.caller = me;
		c.callee = target;
		c.video = video;
		c.startTick = tick;
		calls.put(me, c);
		calls.put(target, c);
		refresh(c);
	}

	private void endCall(UUID who) {
		Call c = calls.get(who);
		if (c == null) return;
		calls.remove(c.caller);
		calls.remove(c.callee);
		PhoneVoicePlugin.dropChannels(c.caller);
		PhoneVoicePlugin.dropChannels(c.callee);
		String kind = c.video ? "Videochamada" : "Chamada de voz";
		String text = c.active ? "[" + kind + "] " + fmt((int) ((tick - c.activeTick) / 20)) : "[" + kind + " perdida]";
		Conv conv = findOrCreate(c.caller, CelularCraft.dmId(c.caller.toString(), c.callee.toString()));
		if (conv != null) addMsg(conv, c.caller, text, 0, null, false);
		else {
			sendIfOnline(c.caller);
			sendIfOnline(c.callee);
		}
	}

	private void refresh(Call c) {
		sendIfOnline(c.caller);
		sendIfOnline(c.callee);
	}

	// ---------- audio ----------
	private void startRec(ServerPlayer p, String convId) {
		UUID me = p.getUUID();
		if (calls.containsKey(me)) {
			p.displayClientMessage(Component.literal("Nao da para gravar durante uma chamada"), true);
			return;
		}
		if (!PhoneVoicePlugin.available()) {
			p.displayClientMessage(Component.literal("Simple Voice Chat nao esta ativo no servidor"), true);
			return;
		}
		if (findOrCreate(me, convId) == null) return;
		Rec r = new Rec();
		r.conv = convId;
		recs.put(me, r);
		sendState(p);
	}

	private void stopRec(ServerPlayer p, boolean keep) {
		Rec r = recs.remove(p.getUUID());
		if (r == null) return;
		List<byte[]> frames = new ArrayList<>(r.frames);
		if (keep && frames.size() >= MIN_FRAMES) {
			Conv c = findOrCreate(p.getUUID(), r.conv);
			if (c != null) {
				String id = UUID.randomUUID().toString();
				try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(dir.resolve("audio").resolve(id + ".bin")))) {
					for (byte[] f : frames) {
						out.writeShort(f.length);
						out.write(f);
					}
				} catch (Exception e) {
					CelularCraft.LOGGER.error("Erro ao salvar audio", e);
					sendState(p);
					return;
				}
				addMsg(c, p.getUUID(), "", frames.size(), id, true);
				return;
			}
		}
		sendState(p);
	}

	private void playAudio(ServerPlayer p, String audioId) {
		if (!audioId.matches("[a-f0-9\\-]{36}")) return;
		boolean allowed = false;
		for (Conv c : data.convs) {
			if (!c.members.contains(p.getUUID().toString())) continue;
			for (Msg m : c.msgs) if (audioId.equals(m.audio)) allowed = true;
		}
		if (!allowed) return;
		List<byte[]> frames = new ArrayList<>();
		try (DataInputStream in = new DataInputStream(Files.newInputStream(dir.resolve("audio").resolve(audioId + ".bin")))) {
			while (in.available() > 1) {
				int len = in.readUnsignedShort();
				byte[] b = new byte[len];
				in.readFully(b);
				frames.add(b);
			}
		} catch (Exception e) {
			p.displayClientMessage(Component.literal("Audio nao encontrado"), true);
			return;
		}
		if (!PhoneVoicePlugin.play(p, frames)) {
			p.displayClientMessage(Component.literal("Voce precisa do Simple Voice Chat conectado para ouvir"), true);
		}
	}

	// ---------- estado enviado ao cliente ----------
	private void sendIfOnline(UUID id) {
		ServerPlayer p = online(id);
		if (p != null) sendState(p);
	}

	public void sendState(ServerPlayer p) {
		if (server == null) return;
		UUID me = p.getUUID();
		JsonObject root = new JsonObject();
		root.addProperty("me", me.toString());

		JsonArray contacts = new JsonArray();
		for (Map.Entry<String, String> e : data.names.entrySet()) {
			if (e.getKey().equals(me.toString())) continue;
			JsonObject c = new JsonObject();
			c.addProperty("id", e.getKey());
			c.addProperty("name", e.getValue());
			c.addProperty("on", online(parse(e.getKey())) != null);
			contacts.add(c);
		}
		root.add("contacts", contacts);

		List<Conv> mine = new ArrayList<>();
		for (Conv c : data.convs) if (c.members.contains(me.toString())) mine.add(c);
		mine.sort((x, y) -> Long.compare(y.last, x.last));
		JsonArray convs = new JsonArray();
		for (Conv c : mine) {
			if (convs.size() >= STATE_CONVS) break;
			JsonObject j = new JsonObject();
			j.addProperty("id", c.id);
			j.addProperty("group", c.group);
			String title = c.name;
			if (!c.group) {
				for (String m : c.members) if (!m.equals(me.toString())) title = data.names.getOrDefault(m, "?");
			}
			j.addProperty("name", title);
			j.addProperty("n", Math.max(c.total, c.msgs.size()));
			JsonArray msgs = new JsonArray();
			int from = Math.max(0, c.msgs.size() - STATE_MSGS);
			for (int i = from; i < c.msgs.size(); i++) {
				Msg m = c.msgs.get(i);
				JsonObject mj = new JsonObject();
				mj.addProperty("fid", m.from);
				mj.addProperty("f", data.names.getOrDefault(m.from, "?"));
				mj.addProperty("t", m.text == null ? "" : m.text);
				mj.addProperty("a", m.frames);
				mj.addProperty("id", m.audio == null ? "" : m.audio);
				msgs.add(mj);
			}
			j.add("msgs", msgs);
			convs.add(j);
		}
		root.add("convs", convs);

		Call c = calls.get(me);
		if (c != null) {
			JsonObject j = new JsonObject();
			UUID other = c.other(me);
			j.addProperty("with", other.toString());
			j.addProperty("name", name(other));
			j.addProperty("video", c.video);
			j.addProperty("s", c.active ? "active" : (c.caller.equals(me) ? "out" : "in"));
			j.addProperty("dur", c.active ? (int) ((tick - c.activeTick) / 20) : 0);
			j.addProperty("mute", c.isMuted(me));
			j.addProperty("cam", c.cam(me));
			j.addProperty("pcam", c.cam(other));
			root.add("call", j);
		}
		Rec r = recs.get(me);
		if (r != null) root.addProperty("recConv", r.conv);

		ServerPlayNetworking.send(p, new PhonePayloads.S2C(root.toString()));
	}

	// ---------- utilitarios ----------
	private ServerPlayer online(UUID id) {
		return id == null || server == null ? null : server.getPlayerList().getPlayer(id);
	}

	private String name(UUID id) {
		return data.names.getOrDefault(id.toString(), "?");
	}

	private static UUID parse(String s) {
		try {
			return UUID.fromString(s);
		} catch (Exception e) {
			return null;
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	private static String fmt(int sec) {
		return String.format("%d:%02d", sec / 60, sec % 60);
	}
}
