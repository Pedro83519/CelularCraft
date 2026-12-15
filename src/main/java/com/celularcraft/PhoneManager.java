package com.celularcraft;

import com.celularcraft.PhoneData.CallLog;
import com.celularcraft.PhoneData.Conv;
import com.celularcraft.PhoneData.Msg;
import com.celularcraft.PhoneData.Settings;
import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Fx;
import com.celularcraft.PhonePayloads.PhotoS2C;
import com.celularcraft.voice.Voice;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Toda a logica do celular no servidor: contatos, conversas, grupos, chamadas, audios e ajustes. */
public class PhoneManager {
	public static final PhoneManager I = new PhoneManager();
	private static final Gson GSON = new Gson();

	private static final int MAX_FRAMES = 1500;   // 30 s de audio (20 ms por frame)
	private static final int MIN_FRAMES = 10;     // 0,2 s
	private static final int STATE_MSGS = 30;
	private static final int STATE_CONVS = 25;
	private static final int STATE_HIST = 30;
	private static final int MAX_MSGS = 150;
	private static final int RING_TICKS = 600;    // 30 s tocando
	private static final int MAX_ACTIONS_PER_SECOND = 30;

	static class Call {
		UUID caller, callee;
		boolean video, active;
		long startTick, activeTick;
		boolean muteCaller, muteCallee;
		boolean camCaller = false, camCallee = false;   // a camera so liga por escolha do jogador

		UUID other(UUID me) { return me.equals(caller) ? callee : caller; }
		boolean isMuted(UUID me) { return me.equals(caller) ? muteCaller : muteCallee; }
		boolean cam(UUID me) { return me.equals(caller) ? camCaller : camCallee; }
	}

	static class Rec {
		String conv;
		final List<byte[]> frames = Collections.synchronizedList(new ArrayList<>());
	}

	private MinecraftServer server;
	private PhoneData.Data data = new PhoneData.Data();
	private Path dir;
	private long tick;
	private volatile boolean dirty;
	private final Map<UUID, Call> calls = new ConcurrentHashMap<>();
	private final Map<UUID, Rec> recs = new ConcurrentHashMap<>();
	private final Map<UUID, long[]> rate = new HashMap<>();
	private final Map<UUID, Long> lastFrame = new ConcurrentHashMap<>();
	private final Map<UUID, Long> lastEquip = new HashMap<>();
	/** Jogadores no meio da saida: o evento de desconexao pode rodar com o jogador ainda na lista do servidor. */
	private final Set<UUID> leaving = ConcurrentHashMap.newKeySet();
	/** Jogadores com o celular na mao (so avisa quem tem o mod, para o modelo 3D aparecer). */
	private final Set<UUID> holding = ConcurrentHashMap.newKeySet();

	// ---- fotos
	static final int PHOTO_COOLDOWN_TICKS = 200;      // 10 s entre fotos
	static final int MAX_PHOTOS_PER_PLAYER = 40;
	static final int MAX_PHOTOS_TOTAL = 2000;
	static final int UPLOAD_TIMEOUT_TICKS = 600;      // 30 s para concluir o envio
	private static final int MAX_DOWNLOADS_PER_SECOND = 4;

	private static final class Upload {
		String conv;
		int n, size, next, got;
		byte[] buf;
		long start;
	}

	private final Map<UUID, Upload> uploads = new ConcurrentHashMap<>();
	private final Map<UUID, Long> lastPhoto = new HashMap<>();
	private final Map<UUID, Long> lastShare = new HashMap<>();
	private final Map<UUID, long[]> dlRate = new HashMap<>();
	/** Jogadores que ja enviaram um pacote do CelularCraft (prova de que o cliente tem o mod). */
	private final Set<UUID> modded = ConcurrentHashMap.newKeySet();
	/** Jogadores cujo suporte ao mod ja foi comunicado aos demais (evita reenviar o estado a cada sync). */
	private final Set<UUID> announced = ConcurrentHashMap.newKeySet();

	// ------------------------------------------------------------ ciclo de vida
	public void onServerStart(MinecraftServer s) {
		server = s;
		// Sempre comeca limpo: o singleton sobrevive entre mundos no singleplayer, e dados do mundo anterior
		// vazavam para o novo (e eram salvos nele).
		data = new PhoneData.Data();
		calls.clear();
		recs.clear();
		rate.clear();
		lastFrame.clear();
		lastEquip.clear();
		uploads.clear();
		lastPhoto.clear();
		lastShare.clear();
		dlRate.clear();
		holding.clear();
		modded.clear();
		announced.clear();
		dirty = false;
		dir = s.getWorldPath(LevelResource.ROOT).resolve("celularcraft");
		try {
			Files.createDirectories(dir.resolve("audio"));
			Path f = dir.resolve("data.json");
			if (Files.exists(f)) {
				PhoneData.Data d = GSON.fromJson(Files.readString(f), PhoneData.Data.class);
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
		rate.clear();
		lastFrame.clear();
		lastEquip.clear();
		uploads.clear();
		lastPhoto.clear();
		lastShare.clear();
		dlRate.clear();
		holding.clear();
		modded.clear();
		announced.clear();
		data = new PhoneData.Data();
		dir = null;
		server = null;
	}

	// ------------------------------------------------------------ quem tem o mod
	/**
	 * O cliente tem o CelularCraft? Vale o que ele declarou na conexao OU o fato de ja ter enviado um pacote nosso
	 * (o registro do canal pode chegar um pouco depois do JOIN). Quem nao tem recebe so avisos de barra de acao.
	 */
	private boolean hasMod(ServerPlayer p) {
		return p != null && (modded.contains(p.getUUID()) || ServerPlayNetworking.canSend(p, PhonePayloads.S2C.TYPE));
	}

	/**
	 * Chamado quando chega um pacote do jogador (prova de que ele tem o CelularCraft). Na PRIMEIRA vez que o suporte dele
	 * e reconhecido, atualiza o estado dos outros jogadores com o mod: assim o contato dele passa a aparecer como
	 * compativel (flag "mod"), disponivel para chamadas e com os botoes de ligar/video. Depois disso nao faz nada.
	 * Cobre o caso em que o registro do canal chegou depois do JOIN e o broadcast do JOIN o marcou como "sem mod".
	 */
	private void markModded(ServerPlayer p) {
		UUID id = p.getUUID();
		modded.add(id);
		if (server == null || !announced.add(id)) return;
		sendHolders(p);
		for (ServerPlayer o : server.getPlayerList().getPlayers()) {
			if (!o.getUUID().equals(id)) sendState(o);   // sendState ignora quem nao tem o mod
		}
	}

	private void sfx(ServerPlayer p, int kind, int variant) {
		if (hasMod(p)) ServerPlayNetworking.send(p, new PhonePayloads.Sfx(kind, variant));
	}

	private void markDirty() {
		dirty = true;
	}

	private synchronized void save() {
		if (dir == null) return;
		dirty = false;
		try {
			Files.writeString(dir.resolve("data.json"), GSON.toJson(data));
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao salvar dados do celular", e);
		}
	}

	public void onJoin(ServerPlayer p) {
		data.names.put(p.getUUID().toString(), p.getName().getString());
		markDirty();
		for (ServerPlayer o : server.getPlayerList().getPlayers()) sendState(o);
		if (hasMod(p)) {
			announced.add(p.getUUID());   // os demais ja receberam mod=true neste broadcast
			sendHolders(p);
		}
	}

	public void onLeave(ServerPlayer p) {
		UUID id = p.getUUID();
		recs.remove(id);
		rate.remove(id);
		lastFrame.remove(id);
		lastEquip.remove(id);
		uploads.remove(id);
		lastPhoto.remove(id);
		lastShare.remove(id);
		dlRate.remove(id);
		Voice.stop(id);
		if (calls.containsKey(id)) endCall(id);
		Voice.dropChannels(id);
		modded.remove(id);
		announced.remove(id);
		if (holding.remove(id) && server != null) broadcastHeld(id, false);
		if (server != null) {
			leaving.add(id);   // enquanto avisa os outros, este jogador ja conta como offline
			try {
				for (ServerPlayer o : server.getPlayerList().getPlayers()) {
					if (!o.getUUID().equals(id)) sendState(o);
				}
			} finally {
				leaving.remove(id);
			}
		}
	}

	// ------------------------------------------------------------ tick
	public void tick() {
		tick++;
		if (server == null) return;
		if (dirty && tick % 100 == 0) save();
		Fx.tick(server, tick, this::equippedOf, id -> settings(id).fx);
		if (tick % 40 == 0 && !uploads.isEmpty()) {
			for (Map.Entry<UUID, Upload> e : new ArrayList<>(uploads.entrySet())) {
				if (tick - e.getValue().start > UPLOAD_TIMEOUT_TICKS) uploads.remove(e.getKey());
			}
		}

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
						Settings s = settings(c.callee);
						boolean quiet = s.muted.contains(c.caller.toString());
						if (s.ring && !quiet) sfx(callee, 0, s.tone);
						if (s.notif && !quiet) callee.displayClientMessage(Component.literal("Chamada de " + name(c.caller) + " - abra o celular"), true);
					}
					if (caller != null) caller.displayClientMessage(Component.literal("Chamando " + name(c.callee) + "..."), true);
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

	// ------------------------------------------------------------ voz (thread do Simple Voice Chat)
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
				if (o != null) Voice.forward(id, o, opus);
			}
			return true;
		}
		return false;
	}

	// ------------------------------------------------------------ comandos do cliente (validados)
	public void handle(ServerPlayer p, String raw) {
		if (server == null || raw.length() > 2000 || !allow(p.getUUID())) return;
		markModded(p);
		JsonObject o;
		try {
			o = JsonParser.parseString(raw).getAsJsonObject();
		} catch (Exception e) {
			return;
		}
		String a = str(o, "a");
		UUID me = p.getUUID();
		data.names.put(me.toString(), p.getName().getString());
		try {
			switch (a) {
				case "sync" -> sendState(p);
				case "set" -> setSetting(p, str(o, "k"), o.get("v"));
				case "leave" -> leaveGroup(p, str(o, "c"));
				case "mutec" -> muteContact(p, str(o, "id"));
				default -> action(p, a, o);
			}
		} catch (RuntimeException e) {
			// pacote malformado de um cliente nao pode derrubar o servidor nem a conexao
			CelularCraft.LOGGER.warn("Pacote invalido de {} ignorado ({}): {}", p.getName().getString(), a, e.toString());
		}
	}

	private void action(ServerPlayer p, String a, JsonObject o) {
		UUID me = p.getUUID();
		switch (a) {
			case "msg" -> sendText(p, str(o, "c"), str(o, "t"));
			case "grp" -> createGroup(p, str(o, "n"), o.has("m") && o.get("m").isJsonArray() ? o.getAsJsonArray("m") : new JsonArray());
			case "call" -> startCall(p, parse(str(o, "to")), o.has("v") && o.get("v").getAsBoolean());
			case "accept" -> {
				Call c = calls.get(me);
				if (c != null && !c.active && c.callee.equals(me)) {
					if (!Voice.connected(me)) {
						notice(p, "Conecte-se ao Simple Voice Chat para atender (sem ele a chamada fica muda)");
						return;
					}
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
			case "equip" -> equip(p, str(o, "id"));
			case "hold" -> setHeld(p, o.has("v") && o.get("v").isJsonPrimitive() && o.get("v").getAsBoolean());
			case "profile" -> setProfile(p, o);
			case "block" -> toggleBlock(p, str(o, "id"));
			case "pstart" -> photoStart(p, str(o, "c"), intOf(o, "n"), intOf(o, "sz"));
			case "pget" -> photoGet(p, str(o, "id"));
			case "pdel" -> photoDelete(p, str(o, "id"));
			case "loc" -> shareLocation(p, str(o, "c"));
			case "card" -> shareCard(p, str(o, "c"));
			case "unequip" -> unequip(p, str(o, "s"));
			default -> { }
		}
	}

	/** Repassa um quadro de video para o outro jogador da chamada (validado e limitado a ~10 por segundo). */
	public void onFrame(ServerPlayer p, byte[] data) {
		if (server == null || !PhonePayloads.validFrame(data)) return;
		UUID me = p.getUUID();
		markModded(p);
		Call c = calls.get(me);
		if (c == null || !c.active || !c.video || !c.cam(me)) return;
		long now = System.currentTimeMillis();
		Long last = lastFrame.get(me);
		if (last != null && now - last < 100) return;
		lastFrame.put(me, now);
		ServerPlayer o = online(c.other(me));
		if (o != null && hasMod(o)) ServerPlayNetworking.send(o, new PhonePayloads.FrameS2C(data));
	}

	private boolean allow(UUID id) {
		long[] r = rate.computeIfAbsent(id, k -> new long[2]);
		if (tick - r[0] >= 20) {
			r[0] = tick;
			r[1] = 0;
		}
		return ++r[1] <= MAX_ACTIONS_PER_SECOND;
	}

	// ------------------------------------------------------------ ajustes
	private Settings settings(UUID id) {
		Settings s = id == null ? null : data.settings.get(id.toString());
		return s != null ? s : new Settings();
	}

	private void setSetting(ServerPlayer p, String k, JsonElement v) {
		if (v == null || !v.isJsonPrimitive()) return;
		Settings s = data.settings.computeIfAbsent(p.getUUID().toString(), x -> new Settings());
		try {
			switch (k) {
				case "theme" -> s.theme = clamp(v.getAsInt(), 0, 3);
				case "wallpaper" -> s.wallpaper = clamp(v.getAsInt(), 0, 3);
				case "tone" -> {
					s.tone = clamp(v.getAsInt(), 0, 2);
					sfx(p, 0, s.tone);
				}
				case "msgSound" -> {
					s.msgSound = clamp(v.getAsInt(), 0, 2);
					sfx(p, 1, s.msgSound);
				}
				case "notif" -> s.notif = v.getAsBoolean();
				case "ring" -> s.ring = v.getAsBoolean();
				case "dnd" -> s.dnd = v.getAsBoolean();
				case "fx" -> s.fx = v.getAsBoolean();
				case "photos" -> s.photos = clamp(v.getAsInt(), 0, 2);
				default -> { return; }
			}
		} catch (Exception e) {
			return;
		}
		markDirty();
		sendState(p);
	}

	// ------------------------------------------------------------ cosmeticos
	/** Cosmeticos equipados do jogador, ja filtrados: so ids que existem no catalogo e batem com a posicao. */
	private Map<String, String> equippedOf(UUID id) {
		Map<String, String> out = new LinkedHashMap<>();
		Map<String, String> raw = data.equipped == null || id == null ? null : data.equipped.get(id.toString());
		if (raw == null) return out;
		Catalog cat = Catalog.get();
		for (Map.Entry<String, String> e : raw.entrySet()) {
			Catalog.Item it = cat.item(e.getValue());
			if (it != null && it.slot.key().equals(e.getKey())) out.put(e.getKey(), it.id);
		}
		return out;
	}

	/** O servidor decide a posicao pelo catalogo; o cliente so informa o id. Ids desconhecidos sao recusados. */
	private void equip(ServerPlayer p, String itemId) {
		Catalog.Item it = Catalog.get().item(itemId);
		if (it == null) {
			notice(p, "Cosmetico desconhecido");
			return;
		}
		if (!cosmeticCooldown(p)) return;
		if (data.equipped == null) data.equipped = new HashMap<>();
		Map<String, String> m = data.equipped.computeIfAbsent(p.getUUID().toString(), x -> new LinkedHashMap<>());
		if (it.id.equals(m.get(it.slot.key()))) {
			sendState(p);
			return;
		}
		m.put(it.slot.key(), it.id);
		cosmeticsChanged();
	}

	/** slot = posicao a limpar, ou "all" para tirar tudo. */
	private void unequip(ServerPlayer p, String slot) {
		if (data.equipped == null || !cosmeticCooldown(p)) return;
		Map<String, String> m = data.equipped.get(p.getUUID().toString());
		if (m == null || m.isEmpty()) {
			sendState(p);
			return;
		}
		if ("all".equals(slot)) m.clear();
		else if (com.celularcraft.cosmetics.Slot.of(slot) == null || m.remove(slot) == null) {
			sendState(p);
			return;
		}
		if (m.isEmpty()) data.equipped.remove(p.getUUID().toString());
		cosmeticsChanged();
	}

	/** No maximo uma troca a cada 4 ticks por jogador. */
	private boolean cosmeticCooldown(ServerPlayer p) {
		Long last = lastEquip.get(p.getUUID());
		if (last != null && tick - last < 4) return false;
		lastEquip.put(p.getUUID(), tick);
		return true;
	}

	/** Todos os jogadores com o mod recebem o estado novo (a selecao aparece sincronizada nos contatos). */
	private void cosmeticsChanged() {
		markDirty();
		if (server == null) return;
		for (ServerPlayer o : server.getPlayerList().getPlayers()) sendState(o);
	}

	// ------------------------------------------------------------ celular na mao
	private void setHeld(ServerPlayer p, boolean on) {
		UUID id = p.getUUID();
		boolean changed = on ? holding.add(id) : holding.remove(id);
		if (changed) broadcastHeld(id, on);
	}

	private void broadcastHeld(UUID id, boolean on) {
		if (server == null) return;
		PhonePayloads.Held h = new PhonePayloads.Held(id.toString(), on);
		for (ServerPlayer o : server.getPlayerList().getPlayers()) {
			if (!o.getUUID().equals(id) && hasMod(o)) ServerPlayNetworking.send(o, h);
		}
	}

	/** Quem acabou de ser reconhecido como usuario do mod recebe a lista de quem ja esta com o celular na mao. */
	private void sendHolders(ServerPlayer p) {
		for (UUID h : holding) {
			if (!h.equals(p.getUUID()) && online(h) != null) ServerPlayNetworking.send(p, new PhonePayloads.Held(h.toString(), true));
		}
	}

	// ------------------------------------------------------------ perfil, bloqueio, compartilhar
	private static int intOf(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : -1;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/** Frase do perfil: sem caracteres de controle nem formatacao, espacos normalizados, ate 40 caracteres. */
	public static String cleanBio(String raw) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char ch = raw.charAt(i);
			if (ch < 32 || ch == 127 || ch == '\u00a7') ch = ' ';
			sb.append(ch);
		}
		String t = sb.toString().trim().replaceAll(" {2,}", " ");
		return t.length() > 40 ? t.substring(0, 40).trim() : t;
	}

	private void setProfile(ServerPlayer p, JsonObject o) {
		Settings s = data.settings.computeIfAbsent(p.getUUID().toString(), x -> new Settings());
		if (o.has("bio") && o.get("bio").isJsonPrimitive()) s.bio = cleanBio(o.get("bio").getAsString());
		int b = intOf(o, "banner");
		if (b >= 0) s.banner = clamp(b, 0, 7);
		cosmeticsChanged();   // grava e reenvia o estado a todos (a frase aparece nos contatos)
	}

	private boolean blockedBy(UUID target, UUID from) {
		Settings s = target == null ? null : data.settings.get(target.toString());
		return s != null && s.blocked != null && s.blocked.contains(from.toString());
	}

	private void toggleBlock(ServerPlayer p, String id) {
		UUID target = parse(id);
		if (target == null || target.equals(p.getUUID()) || !data.names.containsKey(id)) return;
		Settings s = data.settings.computeIfAbsent(p.getUUID().toString(), x -> new Settings());
		if (!s.blocked.remove(id)) {
			if (s.blocked.size() >= 200) return;
			s.blocked.add(id);
		}
		markDirty();
		sendState(p);
	}

	/** O outro participante de uma conversa privada; null para grupos. */
	private UUID dmPeer(Conv c, UUID me) {
		if (c.group || c.members.size() != 2) return null;
		for (String m : c.members) if (!m.equals(me.toString())) return parse(m);
		return null;
	}

	private boolean cooldown(Map<UUID, Long> map, UUID id, int ticks) {
		Long last = map.get(id);
		if (last != null && tick - last < ticks) return false;
		map.put(id, tick);
		return true;
	}

	private void shareLocation(ServerPlayer p, String convId) {
		Conv c = findOrCreate(p.getUUID(), convId);
		if (c == null) return;
		UUID peer = dmPeer(c, p.getUUID());
		if (peer != null && blockedBy(peer, p.getUUID())) {
			notice(p, "Mensagem nao entregue");
			return;
		}
		if (!cooldown(lastShare, p.getUUID(), 40)) return;
		// a posicao vem do SERVIDOR (nunca do cliente): nao da para enviar uma localizacao falsa
		addMsg(c, p.getUUID(), "Meu local: " + p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ(), 0, null, true, null, "loc");
	}

	private void shareCard(ServerPlayer p, String convId) {
		Conv c = findOrCreate(p.getUUID(), convId);
		if (c == null) return;
		UUID peer = dmPeer(c, p.getUUID());
		if (peer != null && blockedBy(peer, p.getUUID())) {
			notice(p, "Mensagem nao entregue");
			return;
		}
		if (!cooldown(lastShare, p.getUUID(), 40)) return;
		Settings s = settings(p.getUUID());
		String bio = s.bio == null ? "" : s.bio;
		addMsg(c, p.getUUID(), "Perfil de " + p.getName().getString() + (bio.isEmpty() ? "" : ": " + bio), 0, null, true, null, "prof");
	}

	// ------------------------------------------------------------ fotos
	private int countPhotos(UUID from) {
		int n = 0;
		for (Conv c : data.convs) {
			for (Msg m : c.msgs) {
				if (m.photo != null && !m.photo.isEmpty() && (from == null || from.toString().equals(m.from))) n++;
			}
		}
		return n;
	}

	private boolean hasMsgFrom(Conv c, UUID who) {
		for (Msg m : c.msgs) if (who.toString().equals(m.from)) return true;
		return false;
	}

	/** Regras de privacidade de quem recebe. Devolve o motivo da recusa (para o remetente) ou null se pode enviar. */
	private String photoRefusal(Conv c, UUID from) {
		UUID peer = dmPeer(c, from);
		if (peer == null) return "Fotos so podem ser enviadas em conversas privadas";
		if (blockedBy(peer, from)) return "Foto nao entregue";
		int policy = settings(peer).photos;
		if (policy == 2) return name(peer) + " nao recebe fotos";
		if (policy == 1 && !hasMsgFrom(c, peer)) return name(peer) + " so recebe fotos de quem ja conversou com ele";
		return null;
	}

	private void photoStart(ServerPlayer p, String convId, int n, int size) {
		UUID me = p.getUUID();
		uploads.remove(me);
		if (dir == null) return;
		Conv c = findOrCreate(me, convId);
		if (c == null) return;
		String why = photoRefusal(c, me);
		if (why != null) {
			notice(p, why);
			return;
		}
		if (size < 40 || size > PhonePayloads.MAX_PHOTO_BYTES || n < 1 || n != (size + PhonePayloads.PHOTO_CHUNK - 1) / PhonePayloads.PHOTO_CHUNK) {
			notice(p, "Foto invalida ou grande demais");
			return;
		}
		if (!cooldown(lastPhoto, me, PHOTO_COOLDOWN_TICKS)) {
			notice(p, "Aguarde alguns segundos para enviar outra foto");
			return;
		}
		if (countPhotos(me) >= MAX_PHOTOS_PER_PLAYER || countPhotos(null) >= MAX_PHOTOS_TOTAL) {
			notice(p, "Limite de fotos do servidor atingido: apague fotos antigas");
			return;
		}
		Upload u = new Upload();
		u.conv = c.id;
		u.n = n;
		u.size = size;
		u.buf = new byte[size];
		u.start = tick;
		uploads.put(me, u);
	}

	public void onPhotoChunk(ServerPlayer p, int idx, byte[] chunk) {
		if (server == null || p == null || chunk == null) return;
		markModded(p);
		UUID me = p.getUUID();
		Upload u = uploads.get(me);
		if (u == null) return;   // parte sem envio aberto (ou recusado antes): descartada
		boolean last = idx == u.n - 1;
		if (idx != u.next || chunk.length == 0 || chunk.length > PhonePayloads.PHOTO_CHUNK
			|| (!last && chunk.length != PhonePayloads.PHOTO_CHUNK) || u.got + chunk.length > u.size) {
			uploads.remove(me);
			notice(p, "Envio da foto cancelado");
			return;
		}
		System.arraycopy(chunk, 0, u.buf, u.got, chunk.length);
		u.got += chunk.length;
		u.next++;
		if (u.next < u.n) return;
		uploads.remove(me);
		finishPhoto(p, u);
	}

	private void finishPhoto(ServerPlayer p, Upload u) {
		UUID me = p.getUUID();
		if (u.got != u.size || !PhonePayloads.validPhoto(u.buf)) {
			notice(p, "Imagem invalida");
			return;
		}
		Conv c = findOrCreate(me, u.conv);
		String why = c == null ? "Conversa indisponivel" : photoRefusal(c, me);   // a privacidade pode ter mudado durante o envio
		if (why != null) {
			notice(p, why);
			return;
		}
		String id = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
		try {
			Files.createDirectories(dir.resolve("photos"));
			Files.write(dir.resolve("photos").resolve(id + ".png"), u.buf);
		} catch (Exception e) {
			CelularCraft.LOGGER.error("Erro ao salvar foto", e);
			notice(p, "Nao foi possivel salvar a foto");
			return;
		}
		addMsg(c, me, "[Foto]", 0, null, true, id, null);
		notice(p, "Foto enviada");
	}

	private static boolean validPhotoId(String id) {
		return id != null && id.matches("[a-f0-9]{16}");
	}

	private Msg findPhotoMsg(UUID me, String id) {
		for (Conv c : data.convs) {
			if (!c.members.contains(me.toString())) continue;
			for (Msg m : c.msgs) if (id.equals(m.photo)) return m;
		}
		return null;
	}

	private void photoGet(ServerPlayer p, String id) {
		if (!validPhotoId(id) || dir == null || !hasMod(p)) return;
		long[] r = dlRate.computeIfAbsent(p.getUUID(), k -> new long[2]);
		if (tick - r[0] >= 20) {
			r[0] = tick;
			r[1] = 0;
		}
		if (++r[1] > MAX_DOWNLOADS_PER_SECOND) return;
		if (findPhotoMsg(p.getUUID(), id) == null) return;   // so quem participa da conversa baixa a foto
		try {
			byte[] bytes = Files.readAllBytes(dir.resolve("photos").resolve(id + ".png"));
			if (!PhonePayloads.validPhoto(bytes)) return;
			ServerPlayNetworking.send(p, new PhotoS2C(id, bytes));
		} catch (Exception e) {
			notice(p, "Foto nao encontrada");
		}
	}

	/** Quem enviou pode apagar a foto para todos: o arquivo some do servidor e a mensagem vira "[foto apagada]". */
	private void photoDelete(ServerPlayer p, String id) {
		if (!validPhotoId(id)) return;
		for (Conv c : data.convs) {
			for (Msg m : c.msgs) {
				if (id.equals(m.photo) && p.getUUID().toString().equals(m.from)) {
					m.photo = null;
					m.text = "[foto apagada]";
					deletePhotoFile(id);
					markDirty();
					for (String mem : c.members) sendIfOnline(parse(mem));
					return;
				}
			}
		}
	}

	private void deletePhotoFile(String id) {
		if (!validPhotoId(id) || dir == null) return;
		try {
			Files.deleteIfExists(dir.resolve("photos").resolve(id + ".png"));
		} catch (Exception ignored) {
		}
	}

	private void muteContact(ServerPlayer p, String id) {
		UUID target = parse(id);
		if (target == null || target.equals(p.getUUID()) || !data.names.containsKey(id)) return;
		Settings s = data.settings.computeIfAbsent(p.getUUID().toString(), x -> new Settings());
		if (!s.muted.remove(id)) {
			if (s.muted.size() >= 200) return;
			s.muted.add(id);
		}
		markDirty();
		sendState(p);
	}

	// ------------------------------------------------------------ mensagens e grupos
	private void sendText(ServerPlayer p, String convId, String text) {
		text = text.trim();
		if (text.isEmpty()) return;
		if (text.length() > 120) text = text.substring(0, 120);
		Conv c = findOrCreate(p.getUUID(), convId);
		if (c == null) return;
		UUID peer = dmPeer(c, p.getUUID());
		if (peer != null && blockedBy(peer, p.getUUID())) {
			notice(p, "Mensagem nao entregue");
			return;
		}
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
			String m;
			try {
				m = members.get(i).getAsString();
			} catch (Exception e) {
				continue;
			}
			if (data.names.containsKey(m) && !c.members.contains(m)) c.members.add(m);
		}
		if (c.members.size() < 2) return;
		data.convs.add(c);
		addMsg(c, p.getUUID(), "Grupo criado", 0, null, false);
	}

	private void leaveGroup(ServerPlayer p, String convId) {
		for (Conv c : data.convs) {
			if (c.id.equals(convId) && c.group && c.members.contains(p.getUUID().toString())) {
				c.members.remove(p.getUUID().toString());
				if (c.members.isEmpty()) {
					data.convs.remove(c);
					markDirty();
					sendState(p);
				} else {
					addMsg(c, p.getUUID(), name(p.getUUID()) + " saiu do grupo", 0, null, false);
					sendState(p);
				}
				return;
			}
		}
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
		addMsg(c, from, text, frames, audio, notify, null, null);
	}

	private Msg addMsg(Conv c, UUID from, String text, int frames, String audio, boolean notify, String photo, String kind) {
		Msg m = new Msg();
		m.from = from.toString();
		m.text = text;
		m.frames = frames;
		m.audio = audio;
		m.photo = photo;
		m.kind = kind;
		m.ts = System.currentTimeMillis();
		c.msgs.add(m);
		c.total++;
		while (c.msgs.size() > MAX_MSGS) {
			Msg old = c.msgs.remove(0);
			if (old.audio != null && !old.audio.isEmpty()) deleteAudio(old.audio);
			if (old.photo != null && !old.photo.isEmpty()) deletePhotoFile(old.photo);
		}
		c.last = m.ts;
		markDirty();
		for (String s : c.members) {
			UUID uid = parse(s);
			ServerPlayer o = online(uid);
			if (o == null) continue;
			if (notify && !uid.equals(from)) {
				Settings st = settings(uid);
				if (st.notif && !st.dnd && !st.muted.contains(from.toString())) {
					String pre = frames > 0 ? "[audio]" : photo != null ? "[foto]" : text;
					String who = c.group ? name(from) + " em " + c.name : name(from);
					o.displayClientMessage(Component.literal("Mensagem de " + who + ": " + pre), true);
					sfx(o, 1, st.msgSound);
				}
			}
			sendState(o);
		}
		return m;
	}

	// ------------------------------------------------------------ chamadas
	private void startCall(ServerPlayer p, UUID target, boolean video) {
		UUID me = p.getUUID();
		if (target == null || target.equals(me)) return;
		if (blockedBy(target, me)) {
			notice(p, "Nao foi possivel ligar");
			return;
		}
		ServerPlayer t = online(target);
		if (t == null) {
			notice(p, "Contato offline");
			return;
		}
		if (calls.containsKey(me) || calls.containsKey(target)) {
			notice(p, "Linha ocupada");
			return;
		}
		if (!hasMod(t)) {
			notice(p, name(target) + " nao tem o CelularCraft instalado");
			return;
		}
		if (!Voice.available()) {
			notice(p, "Simple Voice Chat nao esta ativo no servidor");
			return;
		}
		// Sem conexao de voz dos dois lados a chamada "completa" mas fica muda: avisa antes de tocar.
		if (!Voice.connected(me)) {
			notice(p, "Voce nao esta conectado ao Simple Voice Chat (instale o mod e conecte-se ao servidor de voz)");
			return;
		}
		if (!Voice.connected(target)) {
			notice(p, name(target) + " nao esta conectado ao Simple Voice Chat");
			return;
		}
		if (settings(target).dnd) {
			log(me, target, video, "out", false, 0);
			log(target, me, video, "in", false, 0);
			notice(p, "Contato em modo Nao perturbe");
			sendState(p);
			sendState(t);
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
		Voice.dropChannels(c.caller);
		Voice.dropChannels(c.callee);
		int dur = c.active ? (int) ((tick - c.activeTick) / 20) : 0;
		log(c.caller, c.callee, c.video, "out", c.active, dur);
		log(c.callee, c.caller, c.video, "in", c.active, dur);
		String kind = c.video ? "Videochamada" : "Chamada de voz";
		String text = c.active ? "[" + kind + "] " + fmt(dur) : "[" + kind + " perdida]";
		Conv conv = findOrCreate(c.caller, CelularCraft.dmId(c.caller.toString(), c.callee.toString()));
		if (conv != null) addMsg(conv, c.caller, text, 0, null, false);
		else {
			sendIfOnline(c.caller);
			sendIfOnline(c.callee);
		}
	}

	private void log(UUID owner, UUID peer, boolean video, String dir, boolean ok, int dur) {
		CallLog l = new CallLog();
		l.peer = peer.toString();
		l.video = video;
		l.dir = dir;
		l.ok = ok;
		l.dur = dur;
		l.ts = System.currentTimeMillis();
		List<CallLog> list = data.history.computeIfAbsent(owner.toString(), k -> new ArrayList<>());
		list.add(0, l);
		while (list.size() > 50) list.remove(list.size() - 1);
		markDirty();
	}

	private void refresh(Call c) {
		sendIfOnline(c.caller);
		sendIfOnline(c.callee);
	}

	// ------------------------------------------------------------ audio
	private void startRec(ServerPlayer p, String convId) {
		UUID me = p.getUUID();
		if (calls.containsKey(me)) {
			notice(p, "Nao da para gravar durante uma chamada");
			return;
		}
		if (!Voice.available()) {
			notice(p, "Simple Voice Chat nao esta ativo no servidor");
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

	private void deleteAudio(String id) {
		if (!id.matches("[a-f0-9\\-]{36}") || dir == null) return;
		try {
			Files.deleteIfExists(dir.resolve("audio").resolve(id + ".bin"));
		} catch (Exception ignored) {
		}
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
			notice(p, "Audio nao encontrado");
			return;
		}
		if (!Voice.play(p, frames)) {
			notice(p, "Voce precisa do Simple Voice Chat conectado para ouvir");
		}
	}

	// ------------------------------------------------------------ estado enviado ao cliente
	private void sendIfOnline(UUID id) {
		ServerPlayer p = online(id);
		if (p != null) sendState(p);
	}

	public void sendState(ServerPlayer p) {
		if (server == null || !hasMod(p)) return;
		UUID me = p.getUUID();
		JsonObject root = new JsonObject();
		root.addProperty("me", me.toString());

		Settings s = settings(me);
		JsonObject sj = new JsonObject();
		sj.addProperty("theme", s.theme);
		sj.addProperty("wallpaper", s.wallpaper);
		sj.addProperty("tone", s.tone);
		sj.addProperty("msgSound", s.msgSound);
		sj.addProperty("notif", s.notif);
		sj.addProperty("ring", s.ring);
		sj.addProperty("dnd", s.dnd);
		sj.addProperty("fx", s.fx);
		sj.addProperty("photos", s.photos);
		sj.addProperty("bio", s.bio == null ? "" : s.bio);
		sj.addProperty("banner", s.banner);
		JsonArray blocked = new JsonArray();
		for (String b : s.blocked) blocked.add(b);
		sj.add("blocked", blocked);
		JsonArray muted = new JsonArray();
		for (String m : s.muted) muted.add(m);
		sj.add("muted", muted);
		root.add("settings", sj);
		root.add("cos", GSON.toJsonTree(equippedOf(me)));

		JsonArray contacts = new JsonArray();
		for (Map.Entry<String, String> e : data.names.entrySet()) {
			if (e.getKey().equals(me.toString())) continue;
			JsonObject c = new JsonObject();
			c.addProperty("id", e.getKey());
			c.addProperty("name", e.getValue());
			UUID cid = parse(e.getKey());
			ServerPlayer cp = online(cid);
			c.addProperty("on", cp != null);
			c.addProperty("mod", cp == null || hasMod(cp));
			c.addProperty("busy", cid != null && calls.containsKey(cid));
			c.addProperty("dnd", settings(cid).dnd);
			Settings cs = settings(cid);
			c.addProperty("bio", cs.bio == null ? "" : cs.bio);
			c.addProperty("ban", cs.banner);
			c.addProperty("blk", s.blocked.contains(e.getKey()));
			if (cp != null) {
				Map<String, String> ce = equippedOf(cid);
				if (!ce.isEmpty()) c.add("cos", GSON.toJsonTree(ce));
			}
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
			j.addProperty("name", title == null ? "?" : title);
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
				mj.addProperty("ts", m.ts);
				if (m.photo != null && !m.photo.isEmpty()) mj.addProperty("ph", m.photo);
				if (m.kind != null) mj.addProperty("k", m.kind);
				msgs.add(mj);
			}
			j.add("msgs", msgs);
			convs.add(j);
		}
		root.add("convs", convs);

		JsonArray hist = new JsonArray();
		List<CallLog> logs = data.history.get(me.toString());
		if (logs != null) {
			for (int i = 0; i < logs.size() && i < STATE_HIST; i++) {
				CallLog l = logs.get(i);
				JsonObject j = new JsonObject();
				j.addProperty("peer", l.peer);
				j.addProperty("name", data.names.getOrDefault(l.peer, "?"));
				j.addProperty("video", l.video);
				j.addProperty("dir", l.dir);
				j.addProperty("ok", l.ok);
				j.addProperty("dur", l.dur);
				j.addProperty("ts", l.ts);
				hist.add(j);
			}
		}
		root.add("hist", hist);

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

	// ------------------------------------------------------------ utilitarios
	private void notice(ServerPlayer p, String text) {
		p.displayClientMessage(Component.literal(text), true);
	}

	private ServerPlayer online(UUID id) {
		return id == null || server == null || leaving.contains(id) ? null : server.getPlayerList().getPlayer(id);
	}

	private String name(UUID id) {
		return data.names.getOrDefault(id.toString(), "?");
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	private static UUID parse(String s) {
		try {
			return UUID.fromString(s);
		} catch (Exception e) {
			return null;
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static String fmt(int sec) {
		return String.format("%d:%02d", sec / 60, sec % 60);
	}
}
