package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import com.celularcraft.cosmetics.Catalog;
import com.celularcraft.cosmetics.Slot;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Interface do celular. Toda a parte visual e desenhada por "ops" (retangulos, texto, icones) e os cliques
 * usam botoes invisiveis por cima. O estado vem sempre do servidor (ClientState).
 */
public class PhoneScreen extends Screen {
	private enum Page { HOME, MESSAGES, CHAT, CONTACTS, CALLS, GROUP, APPEARANCE, COSMETICS, SETTINGS, CALL }

	private interface Op {
		void draw(GuiGraphics g, int mx, int my);
	}

	private static final int PW = 150;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREEN = 0xFF34C759;
	private static final int RED = 0xFFFF453A;
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DM = DateTimeFormatter.ofPattern("dd/MM");
	private static final String[] WEEK = {"SEG", "TER", "QUA", "QUI", "SEX", "SAB", "DOM"};
	private static final String[] MONTH = {"jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"};

	private Page page = Page.HOME;
	private String convId = "", convTitle = "";
	private int scroll = 0, listScroll = 0, maxScroll = 0;
	private String draft = "", search = "", groupName = "";
	private final Set<String> picked = new HashSet<>();
	private final List<Op> ops = new ArrayList<>();
	private long pageAt = System.currentTimeMillis();
	private int px, py, ph, cx0, cx1, cw, y0, y1;
	private Theme t = Theme.get(0);
	/** true depois do primeiro init(): no 1.21.11 `minecraft` nunca e null, entao este flag substitui essa checagem. */
	private boolean built = false;
	/** Havia chamada no ultimo estado visto (para detectar o inicio de uma chamada). */
	private boolean hadCall = false;

	public PhoneScreen() {
		super(Component.literal("Celular"));
	}

	/** Abre o celular (o cliente o mantem "na mao" ao fechar) e atualiza o estado. */
	public static void open(Minecraft mc) {
		PhoneHud.out = true;
		PhoneHud.snap();
		mc.setScreen(PhoneHud.instance());
		send("sync", null);
	}

	private static void send(String action, JsonObject extra) {
		JsonObject o = extra == null ? new JsonObject() : extra;
		o.addProperty("a", action);
		// O modo vem de ServerSupport (handshake no JOIN), nunca de um canSend() isolado: uma conexao ainda iniciando
		// nao pode ser confundida com servidor sem o mod.
		switch (ServerSupport.status()) {
			case SUPPORTED -> {
				if (ClientPlayNetworking.canSend(PhonePayloads.C2S.TYPE)) ClientPlayNetworking.send(new PhonePayloads.C2S(o.toString()));
				else ServerSupport.notice("Sem comunicacao com o CelularCraft do servidor");
			}
			case UNSUPPORTED -> LocalPhone.handle(o);   // servidor sem o mod: so mensagens por /msg
			case CONNECTING -> {
				if (!action.equals("sync")) ServerSupport.notice("Conectando ao servidor... tente de novo em instantes");
			}
			case FAILED -> {
				ServerSupport.retryNow();
				if (!action.equals("sync")) ServerSupport.notice("O servidor nao respondeu ao CelularCraft. Tentando reconectar...");
			}
			default -> { }
		}
	}

	private static void set(String key, int value) {
		JsonObject o = new JsonObject();
		o.addProperty("k", key);
		o.addProperty("v", value);
		send("set", o);
	}

	private static void setBool(String key, boolean value) {
		JsonObject o = new JsonObject();
		o.addProperty("k", key);
		o.addProperty("v", value);
		send("set", o);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public void onState() {
		if (!built) return; // ainda nao inicializada (HUD): init(w, h) ainda nao rodou
		syncCallPage();
		rebuildWidgets();
	}

	/**
	 * A tela de chamada aparece sozinha quando uma chamada comeca (quem liga ve "Chamando...", quem recebe ve Atender /
	 * Recusar) e some quando ela termina. Antes so a chamada recebida com a tela ja aberta trocava de pagina: quem ligava
	 * ficava na conversa sem ver a chamada, e quem recebia com o celular guardado via a tela inicial sem os botoes.
	 */
	private void syncCallPage() {
		boolean has = ClientState.call() != null;
		if (!has && page == Page.CALL) page = Page.HOME;
		else if (has && (!hadCall || ClientState.ringingIn())) page = Page.CALL;
		hadCall = has;
	}

	// ====================================================================== infraestrutura
	private void op(Op o) {
		ops.add(o);
	}

	private void hit(int x, int y, int w, int h, Runnable r) {
		Button b = Button.builder(Component.empty(), btn -> r.run()).bounds(x, y, w, h).build();
		b.setAlpha(0f);
		addRenderableWidget(b);
	}

	private static boolean over(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private void text(String s, int x, int y, int c) {
		op((g, mx, my) -> g.drawString(font, s, x, y, c, false));
	}

	private void bold(String s, int x, int y, int c) {
		Component comp = Component.literal(s).withStyle(ChatFormatting.BOLD);
		op((g, mx, my) -> g.drawString(font, comp, x, y, c, false));
	}

	private void textC(String s, int cx, int y, int c) {
		text(s, cx - font.width(s) / 2, y, c);
	}

	private void rrect(int x, int y, int w, int h, int c) {
		op((g, mx, my) -> Draw.rrect(g, x, y, w, h, c));
	}

	private void circle(int cx, int cy, int r, int c) {
		op((g, mx, my) -> Draw.circle(g, cx, cy, r, c));
	}

	private void icon(String name, int x, int y, int size, boolean dark) {
		op((g, mx, my) -> Draw.icon(g, name, x, y, size, dark));
	}

	private void avatar(String uuid, String name, int cx, int cy, int r) {
		int ring = Draw.withAlpha(t.text(), 0x30);
		op((g, mx, my) -> Draw.avatar(g, font, uuid, name, cx, cy, r, ring));
	}

	private void groupAvatar(int cx, int cy, int r) {
		circle(cx, cy, r, t.accent());
		int s = r + 2;
		icon("group", cx - s / 2, cy - s / 2, s, false);
	}

	private String clip(String s, int w) {
		return font.plainSubstrByWidth(s, w);
	}

	private void button(String label, int x, int y, int w, int h, int bg, int fg, Runnable r) {
		op((g, mx, my) -> {
			Draw.rrect(g, x, y, w, h, over(mx, my, x, y, w, h) ? Draw.lighten(bg) : bg);
			g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, fg, false);
		});
		hit(x, y, w, h, r);
	}

	/** Botao redondo com icone; "dark" escolhe o icone escuro (para fundos claros). */
	private void iconBtn(String icon, int cx, int cy, int d, int bg, boolean dark, Runnable r) {
		op((g, mx, my) -> {
			Draw.circle(g, cx, cy, d / 2, over(mx, my, cx - d / 2, cy - d / 2, d, d) ? Draw.lighten(bg) : bg);
			int s = d * 5 / 8;
			Draw.icon(g, icon, cx - s / 2, cy - s / 2, s, dark);
		});
		hit(cx - d / 2, cy - d / 2, d, d, r);
	}

	private void badge(int cx, int cy, int n) {
		if (n <= 0) return;
		String s = n > 9 ? "9+" : String.valueOf(n);
		circle(cx, cy, 6, RED);
		textC(s, cx, cy - 3, WHITE);
	}

	private JsonArray arr(String key) {
		return ClientState.state.has(key) ? ClientState.state.getAsJsonArray(key) : new JsonArray();
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsString() : "";
	}

	private static String fmtSec(int s) {
		return String.format("%d:%02d", s / 60, s % 60);
	}

	private static String fmtTs(long ts) {
		LocalDateTime d = LocalDateTime.ofInstant(Instant.ofEpochMilli(ts), ZoneId.systemDefault());
		return d.toLocalDate().equals(LocalDate.now()) ? d.format(HM) : d.format(DM);
	}

	private void go(Page p) {
		page = p;
		scroll = 0;
		listScroll = 0;
		search = "";
		pageAt = System.currentTimeMillis();
		if (p == Page.CALLS) ClientState.markCallsSeen();
		rebuildWidgets();
	}

	// ====================================================================== layout base
	@Override
	protected void init() {
		ops.clear();
		maxScroll = 0;
		t = ClientState.theme();
		// celular "na mao": canto inferior esquerdo, acima da hotbar
		ph = Math.min(272, this.height - 36);
		px = Math.max(6, this.width / 2 - 91 - PW - 14);
		py = this.height - ph - 24;
		cx0 = px + 8;
		cx1 = px + PW - 8;
		cw = cx1 - cx0;
		y0 = py + 42;
		y1 = py + ph - 16;

		syncCallPage();
		JsonObject call = ClientState.call();
		chrome();
		switch (page) {
			case HOME -> homePage(call);
			case MESSAGES -> messagesPage();
			case CHAT -> chatPage();
			case CONTACTS -> contactsPage();
			case CALLS -> callsPage();
			case GROUP -> groupPage();
			case APPEARANCE -> appearancePage();
			case COSMETICS -> cosmeticsPage();
			case SETTINGS -> settingsPage();
			case CALL -> callPage(call);
		}
		if (page == Page.CALLS) ClientState.markCallsSeen();
		built = true;
	}

	private void chrome() {
		final Page p = page;
		final Theme th = t;
		final int[] wall = Theme.wallpaper(ClientState.setInt("wallpaper"));
		op((g, mx, my) -> {
			Draw.rrect(g, px - 4, py - 4, PW + 8, ph + 8, 0xFF08080B);
			if (p == Page.HOME) g.fillGradient(px + 1, py + 1, px + PW - 1, py + ph - 1, wall[0], wall[1]);
			else if (p == Page.CALL) g.fillGradient(px + 1, py + 1, px + PW - 1, py + ph - 1, 0xFF1F2A33, 0xFF080C10);
			else Draw.rrect(g, px, py, PW, ph, th.bg());
			Draw.circle(g, px + PW / 2, py + 6, 2, 0xFF000000);
		});
		final boolean onDark = p == Page.HOME || p == Page.CALL || !t.light();
		final int bar = (p == Page.HOME || p == Page.CALL) ? WHITE : t.text();
		op((g, mx, my) -> g.drawString(font, LocalTime.now().format(HM), px + 8, py + 3, bar, false));
		if (ClientState.isLocal()) text("LOCAL", px + 46, py + 3, bar);
		if (ClientState.setBool("dnd", false)) icon("bell_off", px + PW - 20, py + 2, 10, !onDark || (p != Page.HOME && p != Page.CALL && t.light()));
		// barra inferior = botao "inicio"
		op((g, mx, my) -> Draw.rrect(g, px + PW / 2 - 20, py + ph - 8, 40, 3, Draw.withAlpha(bar, over(mx, my, px + PW / 2 - 24, py + ph - 13, 48, 13) ? 0xFF : 0x99)));
		hit(px + PW / 2 - 24, py + ph - 13, 48, 13, () -> {
			if (page != Page.HOME) go(Page.HOME);
		});
	}

	private void header(String title, boolean back) {
		if (back) iconBtn("back", cx0 + 8, py + 27, 16, t.surface2(), t.light(), () -> go(page == Page.CHAT ? Page.MESSAGES : Page.HOME));
		bold(title, cx0 + (back ? 22 : 0), py + 23, t.text());
	}

	private EditBox searchBox(int y) {
		rrect(cx0, y, cw, 16, t.surface2());
		icon("search", cx0 + 4, y + 3, 10, t.light());
		EditBox b = new EditBox(font, cx0 + 18, y + 4, cw - 22, 10, Component.empty());
		b.setBordered(false);
		b.setMaxLength(20);
		b.setTextColor(t.text());
		b.setHint(Component.literal("Buscar"));
		b.setValue(search);
		b.setResponder(s -> {
			search = s;
			listScroll = 0;
			rebuildWidgets();
		});
		addRenderableWidget(b);
		setInitialFocus(b);
		return b;
	}

	/** Setas de rolagem no cabecalho (alem da roda do mouse). */
	private void scrollArrows(int cxRight) {
		if (maxScroll <= 0) return;
		iconBtn("up", cxRight - 16, py + 27, 14, t.surface2(), t.light(), () -> {
			listScroll = Math.max(0, listScroll - 1);
			rebuildWidgets();
		});
		iconBtn("down", cxRight, py + 27, 14, t.surface2(), t.light(), () -> {
			listScroll = Math.min(maxScroll, listScroll + 1);
			rebuildWidgets();
		});
	}

	private int visibleRows(int total, int rowH, int top, int bottom) {
		int vis = Math.max(1, (bottom - top) / rowH);
		maxScroll = Math.max(0, total - vis);
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		return vis;
	}

	// ====================================================================== INICIO
	private void homePage(JsonObject call) {
		int wy = py + 20;
		// cartao: data e hora
		rrect(cx0, wy, cw, 44, 0x66000000);
		LocalDate d = LocalDate.now();
		text(WEEK[d.getDayOfWeek().getValue() - 1], cx0 + 8, wy + 7, 0xFFFFC9C9);
		bold(String.valueOf(d.getDayOfMonth()), cx0 + 8, wy + 19, WHITE);
		text(MONTH[d.getMonthValue() - 1], cx0 + 8 + font.width(String.valueOf(d.getDayOfMonth())) + 6, wy + 19, 0xFFDDDDDD);
		op((g, mx, my) -> {
			String time = LocalTime.now().format(HM);
			Component c = Component.literal(time).withStyle(ChatFormatting.BOLD);
			g.drawString(font, c, cx1 - 8 - font.width(c), wy + 14, WHITE, false);
		});
		// cartao: jogador
		int iy = wy + 50;
		// em telas baixas o cartao do jogador some para caber as tres fileiras de apps
		boolean compact = ph < 240;
		if (!compact) {
			rrect(cx0, iy, cw, 24, 0x66000000);
			op((g, mx, my) -> {
				var p = Minecraft.getInstance().player;
				if (p == null) return;
				g.drawString(font, clip(p.getName().getString(), cw - 16), cx0 + 8, iy + 4, WHITE, false);
				g.drawString(font, "X " + p.getBlockX() + "  Y " + p.getBlockY() + "  Z " + p.getBlockZ(), cx0 + 8, iy + 14, 0xFFCCCCCC, false);
			});
		}

		int ty = compact ? iy : iy + 34;
		int rows = 3;
		int pitch = Math.max(40, Math.min(56, (y1 - ty - (call != null ? 22 : 0)) / rows));
		String[] names = {"Mensagens", "Chamadas", "Contatos", "Grupos", "Aparencia", "Cosmeticos", "Config."};
		String[] icons = {"message", "phone", "user", "group", "palette", "sparkle", "gear"};
		int[] colors = {0xFF3B82F6, 0xFF34C759, 0xFFFF9F0A, 0xFFAF52DE, 0xFFFF2D55, 0xFFFFB020, 0xFF8E8E93};
		Page[] pages = {Page.MESSAGES, Page.CALLS, Page.CONTACTS, Page.GROUP, Page.APPEARANCE, Page.COSMETICS, Page.SETTINGS};
		int[] badges = {ClientState.totalUnread(), ClientState.missedCalls(), 0, 0, 0, 0, 0};
		int size = 30;
		int gap = (cw - 3 * size) / 2;
		boolean local = ClientState.isLocal();
		int slot = 0;
		for (int i = 0; i < pages.length; i++) {
			if (local && (pages[i] == Page.CALLS || pages[i] == Page.GROUP)) continue;
			int tx = cx0 + (slot % 3) * (size + gap);
			int tyy = ty + (slot / 3) * pitch;
			slot++;
			final int bg = colors[i];
			final String ic = icons[i];
			final Page target = pages[i];
			op((g, mx, my) -> {
				Draw.rrect(g, tx, tyy, size, size, over(mx, my, tx, tyy, size, size) ? Draw.lighten(bg) : bg);
				Draw.icon(g, ic, tx + 6, tyy + 6, 18, false);
			});
			hit(tx, tyy, size, size, () -> go(target));
			textC(names[i], tx + size / 2, tyy + size + 4, WHITE);
			badge(tx + size - 2, tyy + 2, badges[i]);
		}
		String banner = switch (ServerSupport.status()) {
			case UNSUPPORTED -> "Sem CelularCraft no servidor: so /msg";
			case CONNECTING -> "Conectando ao servidor...";
			case FAILED -> "Servidor sem resposta (tentando)";
			default -> null;
		};
		if (banner != null) text(clip(banner, cw), cx0, y1 - 8, 0xAAFFFFFF);
		if (call != null) {
			int by = y1 - 18;
			String label = "Em chamada: " + clip(str(call, "name"), 70);
			button(label, cx0, by, cw, 16, GREEN, WHITE, () -> go(Page.CALL));
		}
	}

	// ====================================================================== MENSAGENS (lista)
	private void messagesPage() {
		header("Conversas", true);
		if (!ClientState.isLocal()) iconBtn("plus", cx1 - 8, py + 27, 16, t.accent(), false, () -> go(Page.GROUP));
		searchBox(py + 40);

		List<JsonObject> rows = new ArrayList<>();
		for (var e : arr("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (matchesConv(c, search)) rows.add(c);
		}
		int top = py + 62, rowH = 28;
		int vis = visibleRows(rows.size(), rowH, top, y1);
		scrollArrows(cx1 - 20);
		for (int i = 0; i < vis && listScroll + i < rows.size(); i++) {
			JsonObject c = rows.get(listScroll + i);
			String id = str(c, "id"), name = str(c, "name");
			boolean group = c.get("group").getAsBoolean();
			int ry = top + i * rowH;
			int un = ClientState.unread(c);
			op((g, mx, my) -> {
				if (over(mx, my, cx0, ry, cw, rowH - 2)) Draw.rrect(g, cx0, ry, cw, rowH - 2, t.surface());
			});
			if (group) groupAvatar(cx0 + 12, ry + 12, 10);
			else avatar(otherOf(id), name, cx0 + 12, ry + 12, 10);
			if (un > 0) bold(clip(name, cw - 52), cx0 + 28, ry + 3, t.text());
			else text(clip(name, cw - 52), cx0 + 28, ry + 3, t.text());
			text(clip(search.isEmpty() ? preview(c) : snippet(c, search), cw - 52), cx0 + 28, ry + 14, t.sub());
			if (!group && ClientState.muted(otherOf(id))) icon("bell_off", cx1 - 22, ry + 3, 9, t.light());
			badge(cx1 - 8, ry + 12, un);
			hit(cx0, ry, cw, rowH - 2, () -> openChat(id, name));
		}
		if (rows.isEmpty()) text("Nenhuma conversa ainda", cx0, top + 6, t.sub());
	}

	/** Busca por nome da conversa ou por texto das mensagens. */
	private static boolean matchesConv(JsonObject c, String q) {
		if (q.isEmpty()) return true;
		String s = q.toLowerCase(Locale.ROOT);
		if (str(c, "name").toLowerCase(Locale.ROOT).contains(s)) return true;
		for (var e : c.getAsJsonArray("msgs")) {
			if (str(e.getAsJsonObject(), "t").toLowerCase(Locale.ROOT).contains(s)) return true;
		}
		return false;
	}

	private static String snippet(JsonObject c, String q) {
		String s = q.toLowerCase(Locale.ROOT);
		JsonArray msgs = c.getAsJsonArray("msgs");
		for (int i = msgs.size() - 1; i >= 0; i--) {
			String t = str(msgs.get(i).getAsJsonObject(), "t");
			if (t.toLowerCase(Locale.ROOT).contains(s)) return t;
		}
		return "";
	}

	private void muteContact(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		send("mutec", o);
	}

	private String preview(JsonObject conv) {
		JsonArray msgs = conv.getAsJsonArray("msgs");
		if (msgs.size() == 0) return "";
		JsonObject m = msgs.get(msgs.size() - 1).getAsJsonObject();
		int a = m.get("a").getAsInt();
		return a > 0 ? "[Audio " + fmtSec(a / 50) + "]" : str(m, "t");
	}

	private static String otherOf(String dmId) {
		if (!dmId.startsWith("dm:")) return "";
		String[] p = dmId.split(":");
		return p.length == 3 ? (p[1].equals(ClientState.me()) ? p[2] : p[1]) : "";
	}

	private void openChat(String id, String name) {
		convId = id;
		convTitle = name;
		draft = "";
		go(Page.CHAT);
	}

	// ====================================================================== CHAT
	private JsonObject findConv() {
		for (var e : arr("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (str(c, "id").equals(convId)) return c;
		}
		return null;
	}

	private void chatPage() {
		JsonObject conv = findConv();
		JsonArray msgs = conv != null ? conv.getAsJsonArray("msgs") : new JsonArray();
		if (conv != null) ClientState.seen.put(convId, conv.get("n").getAsInt());
		boolean dm = convId.startsWith("dm:");
		boolean group = !dm;
		String other = otherOf(convId);
		boolean rec = convId.equals(str(ClientState.state, "recConv"));

		// cabecalho
		iconBtn("back", cx0 + 8, py + 27, 16, t.surface2(), t.light(), () -> go(Page.MESSAGES));
		int hc = (cx0 + cx1) / 2;
		if (group) groupAvatar(hc, py + 24, 9);
		else avatar(other, convTitle, hc, py + 24, 9);
		textC(clip(convTitle, cw - 90), hc, py + 36, t.text());
		if (dm) {
			iconBtn(ClientState.muted(other) ? "bell_off" : "bell", cx0 + 28, py + 27, 16, t.surface2(), t.light(), () -> muteContact(other));
			if (!ClientState.isLocal()) {
				iconBtn("phone", cx1 - 8, py + 27, 16, GREEN, false, () -> startCall(other, false));
				iconBtn("video", cx1 - 26, py + 27, 16, t.accent(), false, () -> startCall(other, true));
			}
		} else {
			button("Sair", cx1 - 26, py + 20, 26, 14, t.surface2(), t.text(), () -> {
				JsonObject o = new JsonObject();
				o.addProperty("c", convId);
				send("leave", o);
				go(Page.MESSAGES);
			});
		}

		int top = py + 48;
		int bottom = y1 - 26;
		int maxTextW = (int) (cw * 0.72) - 10;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, msgs.size() - 1)));
		int cy = bottom;
		for (int idx = msgs.size() - 1 - scroll; idx >= 0; idx--) {
			JsonObject m = msgs.get(idx).getAsJsonObject();
			boolean mine = str(m, "fid").equals(ClientState.me());
			String who = (!mine && group) ? str(m, "f") : "";
			int frames = m.get("a").getAsInt();
			String time = m.has("ts") ? fmtTs(m.get("ts").getAsLong()) : "";
			int tw = font.width(time);
			int bubble = mine ? t.accent() : t.surface2();
			int fg = mine ? WHITE : t.text();
			int subc = mine ? 0xCCFFFFFF : t.sub();
			int nameH = who.isEmpty() ? 0 : 10;
			if (frames > 0) {
				int bw = 90, bh = nameH + 24;
				if (cy - bh < top) break;
				int by = cy - bh;
				int bx = mine ? cx1 - bw : cx0;
				String audioId = str(m, "id");
				String dur = fmtSec(frames / 50);
				op((g, mx, my) -> Draw.rrect(g, bx, by, bw, bh, bubble));
				if (nameH > 0) text(clip(who, bw - 10), bx + 5, by + 3, t.accent());
				int ay = by + nameH + 12;
				iconBtn("play", bx + 14, ay, 16, mine ? 0x44FFFFFF : t.accent(), false, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", audioId);
					send("play", o);
				});
				text("Audio " + dur, bx + 28, ay - 4, fg);
				text(time, bx + bw - tw - 5, by + bh - 10, subc);
				cy = by - 3;
			} else {
				List<FormattedCharSequence> lines = font.split(Component.literal(str(m, "t")), maxTextW);
				int textW = 0;
				for (FormattedCharSequence l : lines) textW = Math.max(textW, font.width(l));
				int bw = Math.max(Math.max(textW, tw), who.isEmpty() ? 0 : font.width(who)) + 10;
				int bh = 4 + nameH + lines.size() * 10 + 10;
				if (cy - bh < top) break;
				int by = cy - bh;
				int bx = mine ? cx1 - bw : cx0;
				op((g, mx, my) -> Draw.rrect(g, bx, by, bw, bh, bubble));
				if (nameH > 0) text(who, bx + 5, by + 3, t.accent());
				for (int i = 0; i < lines.size(); i++) {
					FormattedCharSequence line = lines.get(i);
					int ly = by + 4 + nameH + i * 10;
					op((g, mx, my) -> g.drawString(font, line, bx + 5, ly, fg, false));
				}
				text(time, bx + bw - tw - 5, by + bh - 10, subc);
				cy = by - 3;
			}
		}
		if (msgs.size() == 0) text("Sem mensagens ainda", cx0, top + 6, t.sub());
		// rolagem
		maxScroll = Math.max(0, msgs.size() - 1);
		if (msgs.size() > 3) {
			iconBtn("up", cx1 - 7, top + 4, 12, Draw.withAlpha(t.surface2(), 0xCC), t.light(), () -> {
				scroll++;
				rebuildWidgets();
			});
			iconBtn("down", cx1 - 7, bottom - 6, 12, Draw.withAlpha(t.surface2(), 0xCC), t.light(), () -> {
				scroll = Math.max(0, scroll - 1);
				rebuildWidgets();
			});
		}

		// barra inferior
		int by = y1 - 21;
		if (rec) {
			rrect(cx0, by, cw, 18, 0xFF4A1C1F);
			op((g, mx, my) -> {
				int secs = (int) ((System.currentTimeMillis() - ClientState.recStart) / 1000);
				boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
				if (blink) Draw.circle(g, cx0 + 9, by + 9, 3, RED);
				g.drawString(font, "Gravando " + fmtSec(secs) + " / 0:30", cx0 + 17, by + 5, WHITE, false);
			});
			iconBtn("stop", cx1 - 40, by + 9, 14, 0x44FFFFFF, false, () -> send("reccancel", null));
			iconBtn("send", cx1 - 12, by + 9, 16, t.accent(), false, () -> send("recstop", null));
		} else {
			int ew = cw - 44;
			rrect(cx0, by, ew, 18, t.surface2());
			EditBox box = new EditBox(font, cx0 + 6, by + 5, ew - 10, 10, Component.empty());
			box.setBordered(false);
			box.setMaxLength(120);
			box.setTextColor(t.text());
			box.setHint(Component.literal("Mensagem"));
			box.setValue(draft);
			box.setResponder(s -> draft = s);
			addRenderableWidget(box);
			setInitialFocus(box);
			if (!ClientState.isLocal()) iconBtn("mic", cx1 - 30, by + 9, 16, t.surface2(), t.light(), () -> {
				JsonObject o = new JsonObject();
				o.addProperty("c", convId);
				send("rec", o);
			});
			iconBtn("send", cx1 - 9, by + 9, 16, t.accent(), false, () -> {
				String s = draft.trim();
				if (s.isEmpty()) return;
				JsonObject o = new JsonObject();
				o.addProperty("c", convId);
				o.addProperty("t", s);
				send("msg", o);
				draft = "";
				box.setValue("");
				scroll = 0;
			});
		}
	}

	private void startCall(String id, boolean video) {
		JsonObject o = new JsonObject();
		o.addProperty("to", id);
		o.addProperty("v", video);
		send("call", o);
	}

	// ====================================================================== CONTATOS
	private void contactsPage() {
		header("Contatos", true);
		searchBox(py + 40);
		List<JsonObject> rows = new ArrayList<>();
		for (var e : arr("contacts")) {
			JsonObject c = e.getAsJsonObject();
			if (search.isEmpty() || str(c, "name").toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) rows.add(c);
		}
		rows.sort((a, b) -> {
			boolean oa = a.get("on").getAsBoolean(), ob = b.get("on").getAsBoolean();
			if (oa != ob) return oa ? -1 : 1;
			return str(a, "name").compareToIgnoreCase(str(b, "name"));
		});
		int top = py + 62, rowH = 28;
		int vis = visibleRows(rows.size(), rowH, top, y1);
		scrollArrows(cx1 - 2);
		for (int i = 0; i < vis && listScroll + i < rows.size(); i++) {
			JsonObject c = rows.get(listScroll + i);
			String id = str(c, "id"), name = str(c, "name");
			boolean on = c.get("on").getAsBoolean();
			boolean busy = c.has("busy") && c.get("busy").getAsBoolean();
			boolean dnd = c.has("dnd") && c.get("dnd").getAsBoolean();
			boolean mod = !c.has("mod") || c.get("mod").getAsBoolean();   // false: online mas sem o CelularCraft
			int ry = top + i * rowH;
			avatar(id, name, cx0 + 12, ry + 12, 10);
			if (on) circle(cx0 + 20, ry + 20, 3, busy ? 0xFFFF9F0A : GREEN);
			text(clip(name, cw - 90), cx0 + 28, ry + 3, t.text());
			String status = !on ? "Offline" : !mod ? "Sem CelularCraft" : busy ? "Em chamada" : dnd ? "Nao perturbe" : "Online";
			text(status, cx0 + 28, ry + 14, !on ? t.sub() : !mod ? t.sub() : busy ? 0xFFFF9F0A : dnd ? RED : GREEN);
			int nx = cx0 + 28 + font.width(clip(name, cw - 90)) + 3;
			if (ClientState.muted(id)) {
				icon("bell_off", nx, ry + 2, 9, t.light());
				nx += 11;
			}
			if (c.has("cos") && c.get("cos").isJsonObject()) {
				for (var ce : c.getAsJsonObject("cos").entrySet()) {
					Catalog.Item ci = Catalog.get().item(ce.getValue().getAsString());
					if (ci == null || nx + 9 > cx1 - 58) continue;
					final int sx = nx;
					op((g, mx, my) -> Draw.cosmetic(g, font, ci, sx, ry + 2, 9));
					nx += 10;
				}
			}
			iconBtn("message", cx1 - 54, ry + 12, 16, t.surface2(), t.light(), () -> openChat(CelularCraft.dmId(ClientState.me(), id), name));
			if (on && mod && !busy && !dnd && !ClientState.isLocal()) {
				iconBtn("phone", cx1 - 36, ry + 12, 16, GREEN, false, () -> startCall(id, false));
				iconBtn("video", cx1 - 18, ry + 12, 16, t.accent(), false, () -> startCall(id, true));
			}
		}
		if (rows.isEmpty()) text("Nenhum contato", cx0, top + 6, t.sub());
	}

	// ====================================================================== CHAMADAS (historico)
	private void callsPage() {
		header("Chamadas", true);
		JsonArray hist = arr("hist");
		int top = py + 44, rowH = 28;
		int vis = visibleRows(hist.size(), rowH, top, y1);
		scrollArrows(cx1 - 2);
		for (int i = 0; i < vis && listScroll + i < hist.size(); i++) {
			JsonObject h = hist.get(listScroll + i).getAsJsonObject();
			String peer = str(h, "peer"), name = str(h, "name");
			boolean ok = h.get("ok").getAsBoolean(), in = "in".equals(str(h, "dir")), video = h.get("video").getAsBoolean();
			int ry = top + i * rowH;
			boolean missed = in && !ok;
			avatar(peer, name, cx0 + 12, ry + 12, 10);
			text(clip(name, cw - 60), cx0 + 28, ry + 3, missed ? RED : t.text());
			String what = (video ? "Video" : "Voz") + " - " + (ok ? (in ? "Recebida " : "Efetuada ") + fmtSec(h.get("dur").getAsInt()) : (in ? "Perdida" : "Sem resposta"));
			text(clip(what, cw - 56), cx0 + 28, ry + 14, missed ? RED : t.sub());
			text(fmtTs(h.get("ts").getAsLong()), cx1 - 18 - font.width(fmtTs(h.get("ts").getAsLong())) + 18, ry + 3, t.sub());
			iconBtn(video ? "video" : "phone", cx1 - 8, ry + 17, 14, video ? t.accent() : GREEN, false, () -> startCall(peer, video));
		}
		if (hist.size() == 0) text("Sem chamadas ainda", cx0, top + 6, t.sub());
	}

	// ====================================================================== NOVO GRUPO
	private void groupPage() {
		header("Novo grupo", true);
		rrect(cx0, py + 40, cw, 16, t.surface2());
		EditBox nb = new EditBox(font, cx0 + 6, py + 44, cw - 12, 10, Component.empty());
		nb.setBordered(false);
		nb.setMaxLength(24);
		nb.setTextColor(t.text());
		nb.setHint(Component.literal("Nome do grupo"));
		nb.setValue(groupName);
		nb.setResponder(s -> groupName = s);
		addRenderableWidget(nb);

		JsonArray contacts = arr("contacts");
		int top = py + 62, rowH = 20;
		int vis = visibleRows(contacts.size(), rowH, top, y1 - 24);
		scrollArrows(cx1 - 2);
		for (int i = 0; i < vis && listScroll + i < contacts.size(); i++) {
			JsonObject c = contacts.get(listScroll + i).getAsJsonObject();
			String id = str(c, "id"), name = str(c, "name");
			int ry = top + i * rowH;
			boolean on = picked.contains(id);
			op((g, mx, my) -> {
				if (over(mx, my, cx0, ry, cw, rowH - 2)) Draw.rrect(g, cx0, ry, cw, rowH - 2, t.surface());
				Draw.rrect(g, cx1 - 14, ry + 2, 12, 12, on ? t.accent() : t.surface2());
				if (on) Draw.icon(g, "check", cx1 - 13, ry + 3, 10, false);
			});
			avatar(id, name, cx0 + 9, ry + 8, 7);
			text(clip(name, cw - 40), cx0 + 22, ry + 4, t.text());
			hit(cx0, ry, cw, rowH - 2, () -> {
				if (!picked.remove(id)) picked.add(id);
				rebuildWidgets();
			});
		}
		if (contacts.size() == 0) text("Nenhum contato ainda", cx0, top + 6, t.sub());
		boolean ready = !picked.isEmpty();
		button(ready ? "Criar grupo (" + picked.size() + ")" : "Escolha os membros", cx0, y1 - 20, cw, 18,
			ready ? t.accent() : t.surface2(), ready ? WHITE : t.sub(), () -> {
				if (picked.isEmpty()) return;
				JsonObject o = new JsonObject();
				o.addProperty("n", groupName);
				JsonArray m = new JsonArray();
				for (String s : picked) m.add(s);
				o.add("m", m);
				send("grp", o);
				picked.clear();
				groupName = "";
				go(Page.MESSAGES);
			});
	}

	// ====================================================================== APARENCIA
	private void appearancePage() {
		header("Aparencia", true);
		text("Tema", cx0, y0 - 2, t.sub());
		int cur = ClientState.setInt("theme");
		int tw = (cw - 6) / 2;
		for (int i = 0; i < Theme.ALL.length; i++) {
			Theme th = Theme.ALL[i];
			int tx = cx0 + (i % 2) * (tw + 6), ty = y0 + 10 + (i / 2) * 36;
			final int idx = i;
			final boolean sel = i == cur;
			op((g, mx, my) -> {
				if (sel) Draw.rrect(g, tx - 2, ty - 2, tw + 4, 34, t.accent());
				Draw.rrect(g, tx, ty, tw, 30, th.bg());
				Draw.rrect(g, tx + 4, ty + 4, tw - 8, 8, th.surface2());
				Draw.rrect(g, tx + 4, ty + 15, (tw - 8) / 2, 8, th.accent());
				g.drawString(font, th.name(), tx + 4 + (tw - 8) / 2 + 4, ty + 15, th.text(), false);
			});
			hit(tx, ty, tw, 30, () -> set("theme", idx));
		}
		int wy = y0 + 10 + 2 * 36 + 10;
		text("Papel de parede", cx0, wy - 12, t.sub());
		int curW = ClientState.setInt("wallpaper");
		int ww = (cw - 6) / 2;
		int wh = Math.min(60, Math.max(36, (y1 - wy - 14) / 2 - 4));
		for (int i = 0; i < Theme.WALLPAPERS.length; i++) {
			int[] c = Theme.WALLPAPERS[i];
			int wx = cx0 + (i % 2) * (ww + 6), wyy = wy + (i / 2) * (wh + 12);
			final int idx = i;
			final boolean sel = i == curW;
			op((g, mx, my) -> {
				if (sel) g.fill(wx - 2, wyy - 2, wx + ww + 2, wyy + wh + 2, t.accent());
				g.fillGradient(wx, wyy, wx + ww, wyy + wh, c[0], c[1]);
				g.drawString(font, Theme.WALLPAPER_NAMES[idx], wx + 3, wyy + wh - 10, WHITE, false);
			});
			hit(wx, wyy, ww, wh, () -> set("wallpaper", idx));
		}
	}

	// ====================================================================== COSMETICOS
	private int cosSlot = 0;

	private void cosmeticsPage() {
		header("Cosmeticos", true);
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED) {
			String[] msg = {"Os cosmeticos precisam do", "CelularCraft instalado no", "servidor (ou no mundo", "local). Neste servidor o", "celular so envia /msg."};
			for (int i = 0; i < msg.length; i++) text(msg[i], cx0, y0 + 6 + i * 11, t.sub());
			return;
		}
		Catalog cat = Catalog.get();
		Slot[] slots = Slot.values();
		cosSlot = Math.max(0, Math.min(slots.length - 1, cosSlot));
		final Slot cur = slots[cosSlot];
		List<Catalog.Item> items = cat.items(cur);
		JsonObject eq = ClientState.equipped();
		String wearing = eq.has(cur.key()) ? eq.get(cur.key()).getAsString() : "";

		// seletor de posicao
		int sy = py + 40;
		button("<", cx0, sy, 18, 16, t.surface2(), t.text(), () -> {
			cosSlot = (cosSlot + slots.length - 1) % slots.length;
			listScroll = 0;
			rebuildWidgets();
		});
		button(">", cx1 - 18, sy, 18, 16, t.surface2(), t.text(), () -> {
			cosSlot = (cosSlot + 1) % slots.length;
			listScroll = 0;
			rebuildWidgets();
		});
		rrect(cx0 + 20, sy, cw - 40, 16, t.surface());
		textC(cur.label + "  " + (cosSlot + 1) + "/" + slots.length, cx0 + cw / 2, sy + 4, t.text());

		int top = sy + 22, rowH = 26, bottom = y1 - 22;
		int vis = visibleRows(items.size(), rowH, top, bottom);
		scrollArrows(cx1 - 2);
		for (int i = 0; i < vis && listScroll + i < items.size(); i++) {
			Catalog.Item it = items.get(listScroll + i);
			Catalog.Collection col = cat.collection(it.collection);
			boolean on = it.id.equals(wearing);
			int ry = top + i * rowH;
			rrect(cx0, ry, cw, rowH - 2, on ? Draw.withAlpha(t.accent(), 0x40) : t.surface());
			op((g, mx, my) -> Draw.cosmetic(g, font, it, cx0 + 4, ry + 4, 16));
			text(clip(it.name, cw - 66), cx0 + 26, ry + 3, t.text());
			text(clip(col == null ? "" : (col.tag().isEmpty() ? "" : col.tag() + ": ") + col.name, cw - 66), cx0 + 26, ry + 13, col == null ? t.sub() : Draw.withAlpha(col.color, 0xFF));
			if (on) button("Tirar", cx1 - 36, ry + 4, 34, 16, t.surface2(), t.text(), () -> unequip(cur.key()));
			else button("Usar", cx1 - 36, ry + 4, 34, 16, t.accent(), WHITE, () -> equip(it.id));
		}
		if (items.isEmpty()) text("Nenhum item nesta posicao", cx0, top + 6, t.sub());

		// rodape: tirar tudo / efeitos
		int by = y1 - 18, bw = (cw - 4) / 2;
		boolean fx = ClientState.setBool("fx", true);
		button("Tirar tudo", cx0, by, bw, 16, t.surface2(), t.text(), () -> unequip("all"));
		button(fx ? "Efeitos: sim" : "Efeitos: nao", cx0 + bw + 4, by, bw, 16, fx ? t.accent() : t.surface2(), fx ? WHITE : t.text(), () -> setBool("fx", !fx));
	}

	private static void equip(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		send("equip", o);
	}

	private static void unequip(String slot) {
		JsonObject o = new JsonObject();
		o.addProperty("s", slot);
		send("unequip", o);
	}

	// ====================================================================== CONFIGURACOES
	private void settingsPage() {
		header("Config.", true);
		int y = y0 - 2;
		toggle("Notificacoes", "notif", y);
		toggle("Som de chamada", "ring", y + 24);
		toggle("Nao perturbe", "dnd", y + 48);
		String[] tones = {"Sino", "Carrilhao", "Pling"};
		String[] msgs = {"Orbe", "Harpa", "Ametista"};
		picker("Toque", tones, "tone", y + 80);
		picker("Mensagem", msgs, "msgSound", y + 112);
		int fy = y + 146;
		if (fy + 36 < y1) {
			text("Dicas", cx0, fy, t.sub());
			text("P: abrir o celular", cx0, fy + 11, t.text());
			text("O: mostrar / guardar", cx0, fy + 21, t.text());
		}
	}

	private void toggle(String label, String key, int y) {
		boolean on = ClientState.setBool(key, !key.equals("dnd"));
		rrect(cx0, y, cw, 20, t.surface());
		text(label, cx0 + 6, y + 6, t.text());
		op((g, mx, my) -> {
			Draw.rrect(g, cx1 - 28, y + 4, 22, 12, on ? t.accent() : t.surface2());
			Draw.circle(g, on ? cx1 - 12 : cx1 - 22, y + 10, 4, WHITE);
		});
		hit(cx0, y, cw, 20, () -> setBool(key, !on));
	}

	private void picker(String label, String[] options, String key, int y) {
		int cur = ClientState.setInt(key);
		text(label, cx0, y - 1, t.sub());
		int bw = (cw - 8) / 3;
		for (int i = 0; i < options.length; i++) {
			final int idx = i;
			int bx = cx0 + i * (bw + 4);
			button(options[i], bx, y + 9, bw, 16, i == cur ? t.accent() : t.surface2(), i == cur ? WHITE : t.text(), () -> set(key, idx));
		}
	}

	// ====================================================================== CHAMADA
	private void callPage(JsonObject call) {
		if (call == null) return;
		String s = str(call, "s");
		boolean video = call.get("video").getAsBoolean();
		String who = str(call, "name");
		String uuid = str(call, "with");
		boolean muted = call.get("mute").getAsBoolean();
		boolean cam = call.get("cam").getAsBoolean();
		boolean pcam = call.get("pcam").getAsBoolean();
		int cx = (cx0 + cx1) / 2;
		boolean activeVideo = video && s.equals("active");

		// chamada de video ativa: imagem ao vivo do outro jogador ocupa a tela
		int infoY = 0;
		if (activeVideo) {
			int fy = py + 16;
			int fh = Math.max(70, ph - 112);
			int fx = px + 3, fw = PW - 6;
			op((g, mx, my) -> {
				Draw.rrect(g, fx, fy, fw, fh, 0xFF05080C);
				boolean live = pcam && PhoneVideo.draw(g, fx, fy, fw, fh);
				if (!live) {
					int r = Math.max(14, Math.min(24, (fh - 36) / 2));
					Draw.avatar(g, font, uuid, who, cx, fy + fh / 2 - 6, r, 0x33FFFFFF);
					String m = pcam ? "Aguardando imagem..." : "Camera desligada";
					g.drawString(font, m, cx - font.width(m) / 2, fy + fh / 2 + r - 2, 0xFF9AA5B1, false);
				}
				// barra superior com nome e tempo
				g.fill(fx, fy, fx + fw, fy + 18, 0x99000000);
				Component nm = Component.literal(clip(who, fw - 50)).withStyle(ChatFormatting.BOLD);
				g.drawString(font, nm, fx + 5, fy + 5, WHITE, false);
				int dur = call.get("dur").getAsInt() + (int) ((System.currentTimeMillis() - ClientState.receivedAt) / 1000);
				String tm = fmtSec(dur);
				g.drawString(font, tm, fx + fw - 5 - font.width(tm), fy + 5, 0xFFDDDDDD, false);
				// indicador de privacidade: sua camera esta enviando a sua tela
				if (cam) {
					if ((System.currentTimeMillis() / 600) % 2 == 0) Draw.circle(g, fx + 7, fy + fh - 8, 3, RED);
					g.drawString(font, PhoneVideo.failed() ? "Captura indisponivel (veja o log)" : "AO VIVO: sua tela", fx + 14, fy + fh - 12, 0xFFFFFFFF, false);
				} else {
					g.drawString(font, "Ligue a camera para enviar sua tela", fx + 4, fy + fh - 12, 0xAAFFFFFF, false);
				}
			});
		} else {
			int ay = py + 74;
			circle(cx, ay, 42, 0x18FFFFFF);
			circle(cx, ay, 38, 0x22FFFFFF);
			op((g, mx, my) -> Draw.avatar(g, font, uuid, who, cx, ay, 33, 0x33FFFFFF));
			infoY = ay + 50;
			final int iy = infoY;
			op((g, mx, my) -> {
				String status = switch (s) {
					case "in" -> video ? "Videochamada recebida" : "Chamada recebida";
					case "out" -> video ? "Chamando (video)..." : "Chamando...";
					default -> {
						int dur = call.get("dur").getAsInt() + (int) ((System.currentTimeMillis() - ClientState.receivedAt) / 1000);
						yield fmtSec(dur);
					}
				};
				g.drawString(font, status, cx - font.width(status) / 2, iy, 0xCCFFFFFF, false);
				Component nm = Component.literal(clip(who, cw)).withStyle(ChatFormatting.BOLD);
				g.drawString(font, nm, cx - font.width(nm) / 2, iy + 11, WHITE, false);
			});
		}

		int by = py + ph - 44;
		if (s.equals("in")) {
			iconBtn("phone", cx - 32, by, 32, GREEN, false, () -> send("accept", null));
			iconBtn("hangup", cx + 32, by, 32, RED, false, () -> send("end", null));
			textC("Atender", cx - 32, by + 20, 0xCCFFFFFF);
			textC("Recusar", cx + 32, by + 20, 0xCCFFFFFF);
		} else if (s.equals("out")) {
			iconBtn("hangup", cx, by, 32, RED, false, () -> send("end", null));
		} else {
			int ty = by - 36;
			int n = video ? 3 : 2;
			int x = cx - (n - 1) * 18;
			iconBtn(muted ? "mic_off" : "mic", x, ty, 24, muted ? WHITE : 0x44FFFFFF, muted, () -> send("mute", null));
			int next = x + 36;
			if (video) {
				iconBtn(cam ? "video" : "video_off", next, ty, 24, cam ? 0x44FFFFFF : WHITE, !cam, () -> send("cam", null));
				next += 36;
			}
			iconBtn("message", next, ty, 24, 0x44FFFFFF, false, () -> {
				convId = CelularCraft.dmId(ClientState.me(), uuid);
				convTitle = who;
				go(Page.CHAT);
			});
			iconBtn("hangup", cx, by, 32, RED, false, () -> send("end", null));
		}
	}

	// ====================================================================== desenho
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// sem blur do jogo: o escurecimento e desenhado em render()
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		for (Op o : ops) o.draw(g, mouseX, mouseY);
		super.render(g, mouseX, mouseY, delta);
		// transicao suave entre telas (fade-in)
		long dt = System.currentTimeMillis() - pageAt;
		if (dt < 180) {
			int a = (int) (255 * (1f - dt / 180f));
			int base = (page == Page.HOME || page == Page.CALL) ? 0x101820 : (t.bg() & 0xFFFFFF);
			g.fill(px + 1, py + 1, px + PW - 1, py + ph - 1, (a << 24) | base);
		}
	}

	/** Desenho passivo (celular na mao, sem cursor). */
	public void renderHud(GuiGraphics g, float e) {
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		float cx = px + PW / 2f, cy = py + ph / 2f;
		pose.translate(0f, (1f - e) * (ph + 40));   // sobe de baixo ao sacar, desce ao guardar
		pose.translate(cx, cy);
		pose.rotate(0.09f * e);                     // leve inclinacao, como segurando o aparelho
		pose.translate(-cx, -cy);
		for (Op o : ops) o.draw(g, -1, -1);
		pose.popMatrix();
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (page == Page.CHAT) {
			scroll = Math.max(0, scroll + (scrollY > 0 ? 1 : -1));
			rebuildWidgets();
			return true;
		}
		if (maxScroll > 0) {
			listScroll = Math.max(0, Math.min(maxScroll, listScroll + (scrollY > 0 ? -1 : 1)));
			rebuildWidgets();
			return true;
		}
		return false;
	}
}
