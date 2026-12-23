package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Cat;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Monta o {@link ScreenFace.Model} da tela do celular 3D a partir do ULTIMO aplicativo aberto ({@link LiveSession}) e dos
 * dados reais ({@link ClientState}, galeria, ajustes, looks). Nao desenha nada: so le e resume.
 */
public final class ScreenSnapshots {
	private ScreenSnapshots() {}

	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	private static final String[] WEEK = {"SEG", "TER", "QUA", "QUI", "SEX", "SAB", "DOM"};
	private static final int[] PALETTE = {0xFF3B82F6, 0xFF34C759, 0xFFFF9F0A, 0xFFAF52DE, 0xFFFF2D55, 0xFF14B8A6, 0xFF6B7280, 0xFFFFB020};

	/** Chave da pagina atual (muda => a tela 3D anima a abertura do app). */
	public static String pageKey() {
		if (ClientState.call() != null) return "CALL:" + ClientState.call().get("s").getAsString();
		PhoneSession.Entry e = LiveSession.current();
		return e.page + ":" + e.convId + ":" + e.contactId;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static JsonArray arr(String k) {
		return ClientState.state.has(k) && ClientState.state.get(k).isJsonArray() ? ClientState.state.getAsJsonArray(k) : new JsonArray();
	}

	private static int colorOf(String name) {
		return PALETTE[Math.floorMod(name.hashCode(), PALETTE.length)];
	}

	public static ScreenFace.Model build(boolean standby) {
		ScreenFace.Model m = new ScreenFace.Model();
		Theme t = Looks.theme();
		m.bg = t.bg();
		m.surface = t.surface();
		m.surface2 = t.surface2();
		m.text = t.text();
		m.sub = t.sub();
		m.accent = t.accent();
		m.clock = LocalTime.now().format(HM);
		LocalDate d = LocalDate.now();
		m.dateLine = WEEK[d.getDayOfWeek().getValue() - 1] + " " + d.getDayOfMonth();
		int[] w = Theme.wallpaper(ClientState.setInt("wallpaper"));
		m.wall1 = w[0];
		m.wall2 = w[1];
		m.wallpaperLook = Looks.selected(Cat.WALLPAPER);
		m.wallpaperPix = CustomImages.wallpaperPix(ScreenFace.W, ScreenFace.H);
		m.avatarPix = CustomImages.profileCircle(31);
		m.effectLook = Looks.selected(Cat.EFFECT);
		m.iconShape = Looks.iconShape();
		m.dnd = ClientState.setBool("dnd", false);
		m.local = ClientState.isLocal();
		m.unread = ClientState.totalUnread();
		PhoneSession.Entry e = standby ? new PhoneSession.Entry() : LiveSession.current();
		m.key = standby ? "STANDBY" : pageKey();
		String page = e.page;
		long nowMs = System.currentTimeMillis();
		if (!standby) {
			m.noticeTitle = HandNotice.title(nowMs);
			m.noticeBody = HandNotice.body(nowMs);
			if (ClientState.call() != null) page = "CALL";   // uma chamada (recebida, feita ou em andamento) aparece sempre na tela da mao
		}
		m.title = pageTitle(page);
		switch (page) {
			case "MESSAGES", "GROUP" -> {
				m.kind = "LIST";
				m.empty = "Nenhuma conversa ainda";
				boolean groups = page.equals("GROUP");
				for (JsonElement el : arr("convs")) {
					JsonObject c = el.getAsJsonObject();
					boolean group = c.has("group") && c.get("group").getAsBoolean();
					if (groups && !group) continue;
					m.rows.add(ScreenFace.Row.of(str(c, "name"), lastText(c), ClientState.unread(c), group ? m.accent : colorOf(str(c, "name"))));
				}
			}
			case "CHAT" -> {
				m.kind = "CHAT";
				m.title = e.convTitle.isEmpty() ? "Conversa" : e.convTitle;
				m.empty = "Sem mensagens";
				for (JsonElement el : arr("convs")) {
					JsonObject c = el.getAsJsonObject();
					if (!str(c, "id").equals(e.convId)) continue;
					JsonArray msgs = c.getAsJsonArray("msgs");
					for (int i = Math.max(0, msgs.size() - 10); i < msgs.size(); i++) {
						JsonObject mm = msgs.get(i).getAsJsonObject();
						boolean mine = str(mm, "fid").equals(ClientState.me());
						String txt = str(mm, "t");
						String stk = "";
						var look = PhoneLooks.stickerOf(txt);
						if (look != null) stk = look.id();
						else if (!str(mm, "ph").isEmpty()) txt = "[Foto]";
						else if (mm.has("a") && mm.get("a").getAsInt() > 0) txt = "[Audio]";
						m.rows.add(new ScreenFace.Row(txt, "", 0, 0, mine ? 1 : 2, stk));
					}
				}
			}
			case "CONTACTS" -> {
				m.kind = "LIST";
				m.empty = "Nenhum contato";
				for (JsonElement el : arr("contacts")) {
					JsonObject c = el.getAsJsonObject();
					boolean on = c.has("on") && c.get("on").getAsBoolean();
					m.rows.add(ScreenFace.Row.of(str(c, "name"), on ? "Online" : "Offline", 0, colorOf(str(c, "name"))));
				}
			}
			case "CALLS" -> {
				m.kind = "LIST";
				m.empty = "Sem chamadas";
				for (JsonElement el : arr("hist")) {
					JsonObject h = el.getAsJsonObject();
					boolean in = "in".equals(str(h, "dir"));
					boolean ok = h.has("ok") && h.get("ok").getAsBoolean();
					m.rows.add(ScreenFace.Row.of(str(h, "name"), in ? (ok ? "Recebida" : "Perdida") : "Feita", 0, in && !ok ? 0xFFFF453A : 0xFF34C759));
				}
			}
			case "CALL" -> {
				m.kind = "CALL";
				JsonObject call = ClientState.call();
				m.lines.addAll(callLines(call));
			}
			case "CAMERA" -> {
				m.kind = "CAMERA";
				m.count = photoCount();
			}
			case "GALLERY", "PHOTO" -> {
				m.kind = "GALLERY";
				m.title = "Galeria";
				m.count = photoCount();
				m.empty = "Nenhuma foto ainda";
			}
			case "PROFILE", "CONTACT" -> {
				m.kind = "PROFILE";
				var mc = net.minecraft.client.Minecraft.getInstance();
				m.lines.add(page.equals("CONTACT") ? contactName(e.contactId) : mc.player != null ? mc.player.getName().getString() : "Perfil");
				m.lines.add(ClientState.isLocal() ? "Modo local" : "Online");
			}
			case "SETTINGS" -> {
				m.kind = "TOGGLES";
				m.rows.add(new ScreenFace.Row("Notificacoes", "", ClientState.setBool("notif", true) ? 1 : 0, 0, 0, ""));
				m.rows.add(new ScreenFace.Row("Som de chamada", "", ClientState.setBool("ring", true) ? 1 : 0, 0, 0, ""));
				m.rows.add(new ScreenFace.Row("Nao perturbe", "", ClientState.setBool("dnd", false) ? 1 : 0, 0, 0, ""));
				m.rows.add(new ScreenFace.Row("Celular 3D na mao", "", ClientConfig.hand3d ? 1 : 0, 0, 0, ""));
			}
			case "APPEARANCE", "LOOKS", "STICKERS", "SHARE" -> {
				m.kind = "TEXT";
				LookState ls = Looks.state();
				if (page.equals("SHARE")) {
					m.lines.add("Compartilhar fotos");
					m.lines.add("pelas mensagens");
				} else {
					m.lines.add("Capa:");
					m.lines.add(ls.effectiveCase().name());
					var wl = ls.selected(Cat.WALLPAPER);
					m.lines.add("Papel de parede:");
					m.lines.add(wl != null ? wl.name() : Theme.WALLPAPER_NAMES[Math.max(0, Math.min(3, ClientState.setInt("wallpaper")))]);
					m.lines.add("Tema:");
					m.lines.add(t.name());
				}
			}
			default -> {
				m.kind = "HOME";
				m.title = standby ? "" : "Inicio";
				m.banner = "";
				if (!standby) {
					boolean local = m.local;
					m.apps.add(new ScreenFace.App("message", 0xFF3B82F6, ClientState.totalUnread()));
					if (!local) m.apps.add(new ScreenFace.App("phone", 0xFF34C759, ClientState.missedCalls()));
					m.apps.add(new ScreenFace.App("user", 0xFFFF9F0A, 0));
					if (!local) m.apps.add(new ScreenFace.App("group", 0xFFAF52DE, 0));
					m.apps.add(new ScreenFace.App("camera", 0xFF2B2E38, 0));
					m.apps.add(new ScreenFace.App("image", 0xFFFF5C8A, 0));
					m.apps.add(new ScreenFace.App("idcard", 0xFF5E5CE6, 0));
					m.apps.add(new ScreenFace.App("palette", 0xFFFF2D55, 0));
					m.apps.add(new ScreenFace.App("sparkle", 0xFFFFB020, 0));
					m.apps.add(new ScreenFace.App("gear", 0xFF8E8E93, 0));
				}
			}
		}
		return m;
	}

	/** Linhas da tela de chamada (veja ScreenFace.call): nome, estado, cronometro, aviso extra, botao verde, botao vermelho. */
	static java.util.List<String> callLines(JsonObject call) {
		java.util.List<String> l = new java.util.ArrayList<>();
		if (call == null) {
			l.add("");
			l.add("Chamada encerrada");
			return l;
		}
		String st = str(call, "s");
		boolean video = call.has("video") && call.get("video").getAsBoolean();
		l.add(str(call, "name"));
		l.add(switch (st) {
			case "in" -> video ? "Videochamada recebida" : "Chamada recebida";
			case "out" -> video ? "Chamando (video)..." : "Chamando...";
			default -> video ? "Em videochamada" : "Em chamada";
		});
		if ("active".equals(st)) {
			int dur = (call.has("dur") ? call.get("dur").getAsInt() : 0) + (int) ((System.currentTimeMillis() - ClientState.receivedAt) / 1000);
			l.add(String.format("%02d:%02d", Math.max(0, dur) / 60, Math.max(0, dur) % 60));
			boolean muted = call.has("mute") && call.get("mute").getAsBoolean();
			boolean cam = call.has("cam") && call.get("cam").getAsBoolean();
			l.add(muted ? "Microfone mudo" : video && cam ? "Camera ligada" : "");
		} else {
			l.add("");
			l.add("");
		}
		l.add("in".equals(st) ? "[" + CelularCraftClient.answerKeyLabel() + "] Atender" : "");
		l.add("[" + CelularCraftClient.hangupKeyLabel() + "] " + ("in".equals(st) ? "Recusar" : "out".equals(st) ? "Cancelar" : "Desligar"));
		return l;
	}

	private static String lastText(JsonObject c) {
		JsonArray msgs = c.getAsJsonArray("msgs");
		if (msgs == null || msgs.size() == 0) return "";
		JsonObject mm = msgs.get(msgs.size() - 1).getAsJsonObject();
		String t = str(mm, "t");
		if (PhoneLooks.stickerOf(t) != null) return "[Adesivo]";
		if (!str(mm, "ph").isEmpty()) return "[Foto]";
		return mm.has("a") && mm.get("a").getAsInt() > 0 ? "[Audio]" : t;
	}

	private static String contactName(String id) {
		for (JsonElement el : arr("contacts")) {
			JsonObject c = el.getAsJsonObject();
			if (str(c, "id").equals(id)) return str(c, "name");
		}
		return "Contato";
	}

	private static int photoCountCache = -1;
	private static long photoCountAt = 0;

	/** Quantidade de fotos da galeria (listagem em disco no maximo a cada 5 s). */
	static int photoCount() {
		long now = System.currentTimeMillis();
		if (photoCountCache < 0 || now - photoCountAt > 5000) {
			photoCountCache = Gallery.store().list().size();
			photoCountAt = now;
		}
		return photoCountCache;
	}

	static void invalidatePhotoCount() {
		photoCountCache = -1;
	}

	static String pageTitle(String page) {
		return switch (page) {
			case "MESSAGES" -> "Conversas";
			case "CHAT" -> "Conversa";
			case "CONTACTS" -> "Contatos";
			case "CALLS" -> "Chamadas";
			case "GROUP" -> "Grupos";
			case "APPEARANCE" -> "Aparencia";
			case "LOOKS" -> "Cosmeticos";
			case "STICKERS" -> "Adesivos";
			case "SETTINGS" -> "Config.";
			case "CALL" -> "Chamada";
			case "CAMERA" -> "Camera";
			case "GALLERY", "PHOTO" -> "Galeria";
			case "PROFILE", "CONTACT" -> "Perfil";
			case "SHARE" -> "Compartilhar";
			default -> "Inicio";
		};
	}
}
