package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Cat;
import com.celularcraft.looks.PhoneLooks.Look;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;

import java.nio.file.Path;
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
	private enum Page { HOME, MESSAGES, CHAT, CONTACTS, CALLS, GROUP, APPEARANCE, SETTINGS, CALL, CAMERA, GALLERY, PHOTO, PROFILE, CONTACT, SHARE, LOOKS, STICKERS, DISPLAY }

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
	/** Direcao da transicao de pagina: +1 entra pela direita (avancar), -1 pela esquerda (voltar). */
	private int slideDir = 1;
	/** Quantas ops pertencem a moldura do celular (nao deslizam na transicao). */
	private int chromeCount = 0;
	// ---- camera / galeria / perfil / compartilhar
	private String viewName = "", viewRemote = "", viewFrom = "";
	private boolean viewMine = false, favOnly = false, confirmDel = false, photoFromChat = false;
	/** Conversa de destino quando a galeria esta no modo "escolher foto para enviar" (vazio = galeria normal). */
	private String sendConv = "", sendName = "";
	private Page pickFrom = Page.CHAT;
	private String shareTo = "", shareToName = "", sharePhoto = "";
	private String contactId = "";
	private String bioDraft = null;
	private int profileTab = 0;
	private Page contactFrom = Page.CONTACTS;
	// ---- 3.3.0: sessao (ultimo aplicativo) e looks
	private int lookTab = 0, lookColl = 0;
	private boolean restored = false, restorePending = false;
	private static final Set<String> PAGE_NAMES = new HashSet<>();

	static {
		for (Page pg : Page.values()) PAGE_NAMES.add(pg.name());
	}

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

	/** Envia uma acao ao servidor (ou ao modo local) como a interface faz; usado por RemotePhotos e PhotoUpload. */
	public static void action(String action, JsonObject extra) {
		send(action, extra);
	}

	static void send(String action, JsonObject extra) {
		JsonObject o = extra == null ? new JsonObject() : extra;
		o.addProperty("a", action);
		// O modo vem de ServerSupport (handshake no JOIN), nunca de um canSend() isolado: uma conexao ainda iniciando
		// nao pode ser confundida com servidor sem o mod.
		switch (ServerSupport.status()) {
			case SUPPORTED -> {
				if (!ClientNet.sendJson(o.toString())) ServerSupport.notice("Sem comunicacao com o CelularCraft do servidor");
			}
			case UNSUPPORTED, INCOMPATIBLE -> LocalPhone.handle(o);   // servidor sem o CelularCraft (ou incompativel): recursos locais e /msg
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
		if (restorePending) finishRestore();
		rebuildWidgets();
	}

	// ====================================================================== sessao (ultimo aplicativo)
	private PhoneSession.Entry sessionEntry() {
		PhoneSession.Entry e = new PhoneSession.Entry();
		e.page = page.name();
		e.convId = convId;
		e.convTitle = convTitle;
		e.contactId = contactId;
		e.profileTab = profileTab;
		e.scroll = scroll;
		e.listScroll = listScroll;
		e.lookTab = lookTab;
		e.lookColl = lookColl;
		return e;
	}

	private void saveSession() {
		LiveSession.update(sessionEntry());
	}

	/** Paginas transitorias nao sao restauradas: voltam para a pagina "mae" do mesmo aplicativo. */
	private static Page restorable(Page p) {
		return switch (p) {
			case CALL, SHARE -> Page.HOME;
			case PHOTO -> Page.GALLERY;
			case STICKERS -> Page.CHAT;
			default -> p;
		};
	}

	/** Volta exatamente para onde o jogador parou (aplicativo, pagina, aba, rolagem), validando tudo. */
	private void restoreSession() {
		PhoneSession.Entry e = LiveSession.current();
		if (!PhoneSession.valid(e.page, PAGE_NAMES)) return;
		Page p = restorable(Page.valueOf(e.page));
		convId = e.convId;
		convTitle = e.convTitle;
		contactId = e.contactId;
		profileTab = Math.min(1, e.profileTab);
		lookTab = e.lookTab;
		lookColl = e.lookColl;
		scroll = e.scroll;
		listScroll = e.listScroll;
		page = p;
		pageAt = System.currentTimeMillis() - 1000;   // sem animacao de entrada ao restaurar
		restorePending = p == Page.CHAT || p == Page.CONTACT;
		if (restorePending) finishRestore();
	}

	/** Conversa/contato salvos so valem se ainda existirem; enquanto o estado nao chegou, espera. */
	private void finishRestore() {
		boolean haveState = ClientState.state.has("convs");
		if (page == Page.CHAT) {
			if (!haveState && ServerSupport.status() != ServerSupport.Status.UNSUPPORTED) return;
			if (findConv() == null) {
				page = Page.MESSAGES;
				convId = "";
				scroll = 0;
			}
		} else if (page == Page.CONTACT) {
			if (!haveState && ServerSupport.status() != ServerSupport.Status.UNSUPPORTED) return;
			boolean found = false;
			for (var el : arr("contacts")) if (str(el.getAsJsonObject(), "id").equals(contactId)) found = true;
			if (!found) {
				page = Page.CONTACTS;
				contactId = "";
			}
		}
		restorePending = false;
		saveSession();
	}

	@Override
	public void removed() {
		saveSession();
		LiveSession.flush();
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
		if (has && !hadCall) Looks.record(LookState.Stat.CALLS);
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

	private static int depth(Page p) {
		return switch (p) {
			case HOME -> 0;
			case CHAT, PHOTO, CONTACT, STICKERS -> 2;
			default -> 1;
		};
	}

	private void go(Page p) {
		slideDir = depth(p) >= depth(page) && p != Page.HOME ? 1 : -1;
		if (p != Page.PHOTO) confirmDel = false;
		if (p == Page.SHARE && page != Page.PHOTO && page != Page.GALLERY) {
			sharePhoto = "";
			shareTo = "";
		}
		if (p == Page.PROFILE) {
			bioDraft = null;
			profileTab = 0;
		}
		page = p;
		scroll = 0;
		listScroll = 0;
		search = "";
		pageAt = System.currentTimeMillis();
		if (p == Page.CALLS) ClientState.markCallsSeen();
		saveSession();
		rebuildWidgets();
	}

	// ====================================================================== layout base
	@Override
	protected void init() {
		ops.clear();
		maxScroll = 0;
		t = Looks.theme();
		if (!restored) {
			restored = true;
			restoreSession();
		}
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
		chromeCount = ops.size();
		switch (page) {
			case HOME -> homePage(call);
			case MESSAGES -> messagesPage();
			case CHAT -> chatPage();
			case CONTACTS -> contactsPage();
			case CALLS -> callsPage();
			case GROUP -> groupPage();
			case APPEARANCE -> appearancePage();
			case SETTINGS -> settingsPage();
			case CALL -> callPage(call);
			case CAMERA -> cameraPage();
			case GALLERY -> galleryPage();
			case PHOTO -> photoPage();
			case PROFILE -> profilePage();
			case CONTACT -> contactPage();
			case SHARE -> sharePage();
			case LOOKS -> looksPage();
			case STICKERS -> stickersPage();
			case DISPLAY -> displayPage();
		}
		if (page == Page.CALLS) ClientState.markCallsSeen();
		built = true;
	}

	private void chrome() {
		final Page p = page;
		final Theme th = t;
		final int[] wall = Theme.wallpaper(ClientState.setInt("wallpaper"));
		final Look wallLook = Looks.selected(Cat.WALLPAPER);
		final boolean wallCustom = CustomImages.hasWallpaper();
		final int wallVer = CustomImages.wallpaperVersion();
		op((g, mx, my) -> {
			Draw.rrect(g, px - 4, py - 4, PW + 8, ph + 8, 0xFF08080B);
			if (p == Page.HOME) {
				PixTextures.Tex wt = null;
				if (wallCustom) {
					// papel de parede na resolucao real da tela (nitido), com limite de tamanho
					var win = Minecraft.getInstance().getWindow();
					int sc = Math.max(1, Math.min(ImageFit.deviceScale(win.getWidth(), win.getGuiScaledWidth()), Math.min(1024 / PW, 1536 / ph)));
					final int tw = PW * sc, th2 = ph * sc;
					wt = PixTextures.get("cwall:" + wallVer, tw, th2, pxl -> {
						Pix cw2 = CustomImages.wallpaperPix(tw, th2);
						if (cw2 != null) System.arraycopy(cw2.px, 0, pxl.px, 0, tw * th2);
					});
				}
				if (wt == null && wallLook != null) wt = PixTextures.get("wall:" + wallLook.id(), PW, ph, pxl -> LookArt.wallpaper(pxl, wallLook, 0, 0, PW, ph));
				if (wt != null) PixTextures.draw(g, wt, px, py, PW, ph);
				else g.fillGradient(px + 1, py + 1, px + PW - 1, py + ph - 1, wall[0], wall[1]);
			}
			else if (p == Page.CALL) g.fillGradient(px + 1, py + 1, px + PW - 1, py + ph - 1, 0xFF1F2A33, 0xFF080C10);
			else if (p == Page.CAMERA) g.fillGradient(px + 1, py + 1, px + PW - 1, py + ph - 1, 0xFF161B22, 0xFF06080B);
			else if (p == Page.PHOTO) Draw.rrect(g, px, py, PW, ph, 0xFF050607);
			else Draw.rrect(g, px, py, PW, ph, th.bg());
			Draw.circle(g, px + PW / 2, py + 6, 2, 0xFF000000);
		});
		final boolean onDark = isDark(p) || !t.light();
		final int bar = isDark(p) ? WHITE : t.text();
		op((g, mx, my) -> g.drawString(font, LocalTime.now().format(HM), px + 8, py + 3, bar, false));
		if (ClientState.isLocal()) text("LOCAL", px + 46, py + 3, bar);
		if (ClientState.setBool("dnd", false)) icon("bell_off", px + PW - 26, py + 2, 10, !onDark || (!isDark(p) && t.light()));
		// fechar rapido (o celular continua na mao; para guardar use a tecla O)
		if (ClientConfig.quickClose) {
			final int qx = px + PW - 12, qy = py + 1;
			op((g, mx, my) -> g.drawString(font, "x", qx + 3, qy + 2, over(mx, my, qx, qy, 11, 11) ? RED : Draw.withAlpha(bar, 0xAA), false));
			hit(qx, qy, 11, 11, this::onClose);
		}
		// barra inferior = botao "inicio"
		op((g, mx, my) -> Draw.rrect(g, px + PW / 2 - 20, py + ph - 8, 40, 3, Draw.withAlpha(bar, over(mx, my, px + PW / 2 - 24, py + ph - 13, 48, 13) ? 0xFF : 0x99)));
		hit(px + PW / 2 - 24, py + ph - 13, 48, 13, () -> {
			if (page != Page.HOME) go(Page.HOME);
		});
	}

	/** Paginas com fundo escuro fixo (texto claro). */
	private static boolean isDark(Page p) {
		return p == Page.HOME || p == Page.CALL || p == Page.CAMERA || p == Page.PHOTO;
	}

	private void header(String title, boolean back) {
		if (back) iconBtn("back", cx0 + 8, py + 27, 16, t.surface2(), t.light(), this::goBack);
		bold(title, cx0 + (back ? 22 : 0), py + 23, t.text());
	}

	/** Voltar: cada pagina sabe de onde veio. */
	private void goBack() {
		switch (page) {
			case CHAT -> go(Page.MESSAGES);
			case CONTACT -> go(contactFrom);
			case GALLERY -> {
				if (sendConv.isEmpty()) go(Page.HOME);
				else {
					sendConv = "";
					go(pickFrom);
				}
			}
			case PHOTO -> go(photoFromChat ? Page.CHAT : Page.GALLERY);
			case SHARE -> go(!sharePhoto.isEmpty() && !viewName.isEmpty() ? Page.PHOTO : Page.HOME);
			case STICKERS -> go(Page.CHAT);
			case DISPLAY -> go(Page.SETTINGS);
			default -> go(Page.HOME);
		}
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
	private record AppDef(String name, String icon, int color, Page page, int badge) {}

	private void homePage(JsonObject call) {
		boolean local = ClientState.isLocal();
		boolean tall = ph >= 250, mid = ph >= 214;
		int gy = py + 22;
		if (mid) {
			// cartao: data e hora
			int wy = py + 20, cardH = tall ? 38 : 30;
			rrect(cx0, wy, cw, cardH, 0x55000000);
			LocalDate d = LocalDate.now();
			int dy = wy + (cardH - 20) / 2;
			text(WEEK[d.getDayOfWeek().getValue() - 1], cx0 + 8, dy, 0xFFFFC9C9);
			bold(String.valueOf(d.getDayOfMonth()), cx0 + 8, dy + 10, WHITE);
			text(MONTH[d.getMonthValue() - 1], cx0 + 8 + font.width(String.valueOf(d.getDayOfMonth())) + 6, dy + 10, 0xFFDDDDDD);
			op((g, mx, my) -> {
				Component c = Component.literal(LocalTime.now().format(HM)).withStyle(ChatFormatting.BOLD);
				g.drawString(font, c, cx1 - 8 - font.width(c), wy + (cardH - 8) / 2, WHITE, false);
			});
			gy = wy + cardH + 4;
			if (tall) {
				// cartao: jogador (avatar + nome + coordenadas)
				rrect(cx0, gy, cw, 24, 0x55000000);
				final int playerCardY = gy;   // gy muda logo abaixo (gy += 28): a lambda precisa de uma copia final
				op((g, mx, my) -> {
					var pl = Minecraft.getInstance().player;
					if (pl == null) return;
					Draw.avatar(g, font, pl.getUUID().toString(), pl.getName().getString(), cx0 + 13, playerCardY + 12, 9, 0x33FFFFFF);
					drawFrame(g, cx0 + 13, playerCardY + 12, 9);
					g.drawString(font, clip(pl.getName().getString(), cw - 36), cx0 + 27, playerCardY + 4, WHITE, false);
					g.drawString(font, "X " + pl.getBlockX() + "  Y " + pl.getBlockY() + "  Z " + pl.getBlockZ(), cx0 + 27, playerCardY + 14, 0xFFCCCCCC, false);
				});
				hit(cx0, gy, cw, 24, () -> go(Page.PROFILE));
				gy += 28;
			}
		}

		// aplicativos (grade 3 colunas) + dock com os mais usados
		List<AppDef> apps = new ArrayList<>();
		apps.add(new AppDef("Contatos", "user", 0xFFFF9F0A, Page.CONTACTS, 0));
		if (!local) apps.add(new AppDef("Grupos", "group", 0xFFAF52DE, Page.GROUP, 0));
		apps.add(new AppDef("Perfil", "idcard", 0xFF5E5CE6, Page.PROFILE, 0));
		if (!local) apps.add(new AppDef("Compartilhar", "share", 0xFF14B8A6, Page.SHARE, 0));
		apps.add(new AppDef("Aparencia", "palette", 0xFFFF2D55, Page.APPEARANCE, 0));
		apps.add(new AppDef("Cosmeticos", "sparkle", 0xFFFFB020, Page.LOOKS, 0));
		apps.add(new AppDef("Config.", "gear", 0xFF8E8E93, Page.SETTINGS, 0));
		List<AppDef> dock = new ArrayList<>();
		dock.add(new AppDef("Mensagens", "message", 0xFF3B82F6, Page.MESSAGES, ClientState.totalUnread()));
		dock.add(new AppDef("Chamadas", "phone", 0xFF34C759, Page.CALLS, ClientState.missedCalls()));
		dock.add(new AppDef("Camera", "camera", 0xFF2B2E38, Page.CAMERA, 0));
		dock.add(new AppDef("Galeria", "image", 0xFFFF5C8A, Page.GALLERY, 0));

		int dockH = 30;
		int dockY = y1 - dockH - (call != null ? 20 : 0);
		String banner = switch (ServerSupport.status()) {
			case UNSUPPORTED -> "Sem CelularCraft no servidor: modo local";
			case INCOMPATIBLE -> "Servidor incompativel: atualize o mod/plugin";
			case CONNECTING -> "Conectando ao servidor...";
			case FAILED -> "Servidor sem resposta (tentando)";
			default -> null;
		};
		int gridBottom = dockY - 4 - (banner != null ? 10 : 0);
		int rows = (apps.size() + 2) / 3;
		int pitch = Math.max(32, Math.min(46, (gridBottom - gy) / rows));
		int size = pitch >= 40 ? 30 : pitch >= 36 ? 26 : 24;
		int colW = cw / 3;
		final String shape = Looks.iconShape();
		for (int i = 0; i < apps.size(); i++) {
			AppDef app = apps.get(i);
			int tx = cx0 + (i % 3) * colW + (colW - size) / 2;
			int ty = gy + (i / 3) * pitch;
			final int order = i;
			op((g, mx, my) -> {
				// entrada escalonada: cada icone sobe e aparece com um pequeno atraso
				float k = Math.max(0f, Math.min(1f, (System.currentTimeMillis() - pageAt - order * 22L) / 170f));
				if (k <= 0f) return;
				float e = 1f - (1f - k) * (1f - k);
				int oy = Math.round((1f - e) * 7);
				boolean hov = over(mx, my, tx, ty, size, size);
				int a = (int) (255 * e);
				Draw.iconShape(g, shape, tx, ty + oy - (hov ? 1 : 0), size, Draw.withAlpha(hov ? Draw.lighten(app.color()) : app.color(), a));
				int is = size * 3 / 5;
				Draw.icon(g, app.icon(), tx + (size - is) / 2, ty + oy + (size - is) / 2 - (hov ? 1 : 0), is, false);
				String nm = clip(app.name(), colW);
				g.drawString(font, nm, tx + size / 2 - font.width(nm) / 2, ty + size + 3, Draw.withAlpha(WHITE, a), false);
			});
			hit(tx, ty, size, size + 10, () -> go(app.page()));
			badge(tx + size - 1, ty + 1, app.badge());
		}

		if (banner != null) text(clip(banner, cw), cx0, dockY - 11, 0xAAFFFFFF);

		// dock
		rrect(cx0 - 2, dockY, cw + 4, dockH, 0x66000000);
		int dsize = 22;
		int slotW = (cw + 4) / dock.size();
		for (int i = 0; i < dock.size(); i++) {
			AppDef app = dock.get(i);
			int tx = cx0 - 2 + i * slotW + (slotW - dsize) / 2;
			int ty = dockY + (dockH - dsize) / 2;
			op((g, mx, my) -> {
				boolean hov = over(mx, my, tx, ty, dsize, dsize);
				Draw.iconShape(g, shape, tx, ty - (hov ? 1 : 0), dsize, hov ? Draw.lighten(app.color()) : app.color());
				Draw.icon(g, app.icon(), tx + 4, ty + 4 - (hov ? 1 : 0), 14, false);
			});
			hit(tx, ty, dsize, dsize, () -> go(app.page()));
			badge(tx + dsize - 1, ty + 1, app.badge());
		}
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
		if (PhoneLooks.stickerOf(str(m, "t")) != null) return "[Adesivo]";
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
			iconBtn("phone", cx1 - 8, py + 27, 16, GREEN, false, () -> startCall(other, false));
			iconBtn("video", cx1 - 26, py + 27, 16, t.accent(), false, () -> startCall(other, true));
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
			String ph = str(m, "ph"), kind = str(m, "k");
			String time = m.has("ts") ? fmtTs(m.get("ts").getAsLong()) : "";
			int tw = font.width(time);
			int bubble = mine ? t.accent() : t.surface2();
			int fg = mine ? WHITE : t.text();
			int subc = mine ? 0xCCFFFFFF : t.sub();
			int nameH = who.isEmpty() ? 0 : 10;
			if (!ph.isEmpty()) {
				int bw = 94, th = 56, bh = nameH + th + 15;
				if (cy - bh < top) break;
				int by = cy - bh;
				int bx = mine ? cx1 - bw : cx0;
				final String pid = ph;
				final String sender = str(m, "f");
				final int imgY = by + nameH + 3;
				RemotePhotos.request(pid);
				op((g, mx, my) -> Draw.rrect(g, bx, by, bw, bh, bubble));
				if (nameH > 0) text(clip(who, bw - 10), bx + 5, by + 3, t.accent());
				op((g, mx, my) -> {
					PhotoTextures.Tex tx = RemotePhotos.has(pid) ? PhotoTextures.get("r:" + pid, () -> RemotePhotos.get(pid)) : null;
					if (tx != null) {
						PhotoTextures.cover(g, tx, bx + 3, imgY, bw - 6, th);
					} else {
						Draw.rrect(g, bx + 3, imgY, bw - 6, th, 0x33000000);
						RemotePhotos.request(pid);   // ate o fim do intervalo de tentativas nao envia nada
						String wait = "Carregando...";
						g.drawString(font, wait, bx + (bw - font.width(wait)) / 2, imgY + th / 2 - 4, fg, false);
					}
				});
				// a faixa da direita fica livre para as setas de rolagem
				hit(bx + 3, imgY, bw - 6 - (mine ? 14 : 0), th, () -> openRemotePhoto(pid, mine, sender));
				text(time, bx + bw - tw - 5, by + bh - 10, subc);
				cy = by - 3;
			} else if (frames > 0) {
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
			} else if (PhoneLooks.stickerOf(str(m, "t")) != null) {
				// adesivo (look): figura sem balao
				final Look stk = PhoneLooks.stickerOf(str(m, "t"));
				int bh = nameH + 44;
				if (cy - bh < top) break;
				int by = cy - bh;
				int bx = mine ? cx1 - 44 : cx0;
				if (nameH > 0) text(clip(who, 60), bx + 2, by + 1, t.accent());
				final int sy = by + nameH + 2;
				op((g, mx, my) -> {
					PixTextures.Tex tx = PixTextures.get("st:" + stk.id(), 40, 40, pxl -> LookArt.sticker(pxl, stk, 20, 20, 18));
					if (tx != null) PixTextures.draw(g, tx, bx, sy, 40, 40);
				});
				text(time, bx + (mine ? 44 - tw : 0), by + bh - 9, t.sub());
				cy = by - 3;
			} else {
				boolean special = kind.equals("loc") || kind.equals("prof");
				int extra = special ? 12 : 0;
				List<FormattedCharSequence> lines = font.split(Component.literal(str(m, "t")), maxTextW - extra);
				int textW = 0;
				for (FormattedCharSequence l : lines) textW = Math.max(textW, font.width(l));
				int bw = Math.max(Math.max(textW + extra, tw), who.isEmpty() ? 0 : font.width(who)) + 10;
				int bh = 4 + nameH + lines.size() * 10 + 10;
				if (cy - bh < top) break;
				int by = cy - bh;
				int bx = mine ? cx1 - bw : cx0;
				op((g, mx, my) -> Draw.rrect(g, bx, by, bw, bh, bubble));
				if (nameH > 0) text(who, bx + 5, by + 3, t.accent());
				for (int i = 0; i < lines.size(); i++) {
					FormattedCharSequence line = lines.get(i);
					int ly = by + 4 + nameH + i * 10;
					final int lx = bx + 5 + extra;
					op((g, mx, my) -> g.drawString(font, line, lx, ly, fg, false));
				}
				if (special) {
					icon(kind.equals("loc") ? "pin" : "idcard", bx + 4, by + 4 + nameH, 9, !mine && t.light());
					final String fid = str(m, "fid"), raw = str(m, "t");
					final boolean isLoc = kind.equals("loc");
					hit(bx, by, bw - (mine ? 14 : 0), bh, () -> {
						if (isLoc) copyCoords(raw);
						else openContact(fid);
					});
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
			boolean canPhoto = dm && ServerSupport.status() == ServerSupport.Status.SUPPORTED;
			int left = (canPhoto ? 20 : 0) + 20;
			int ew = cw - 44 - left;
			final int stX = cx0 + (canPhoto ? 28 : 8);
			iconBtn("sparkle", stX, by + 9, 16, t.surface2(), t.light(), () -> go(Page.STICKERS));
			if (canPhoto) {
				iconBtn("image", cx0 + 8, by + 9, 16, t.surface2(), t.light(), () -> {
					sendConv = convId;
					sendName = convTitle;
					pickFrom = Page.CHAT;
					go(Page.GALLERY);
				});
			}
			rrect(cx0 + left, by, ew, 18, t.surface2());
			EditBox box = new EditBox(font, cx0 + left + 6, by + 5, ew - 10, 10, Component.empty());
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
			chatBox = box;
			iconBtn("send", cx1 - 9, by + 9, 16, t.accent(), false, this::submitDraft);
		}
	}

	/** Campo de mensagem da conversa aberta (null fora do chat). */
	private EditBox chatBox;

	/** Envia o rascunho da conversa aberta; false se nao ha nada para enviar. Usado pelo botao e pela tecla Enter. */
	private boolean submitDraft() {
		String s = draft.trim();
		if (page != Page.CHAT || convId.isEmpty() || s.isEmpty()) return false;
		JsonObject o = new JsonObject();
		o.addProperty("c", convId);
		o.addProperty("t", s);
		send("msg", o);
		Looks.record(LookState.Stat.MESSAGES);
		draft = "";
		if (chatBox != null) chatBox.setValue("");
		scroll = 0;
		return true;
	}

	/** Enter (principal ou do teclado numerico) envia a mensagem quando a conversa esta aberta. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		int k = event.key();
		if ((k == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || k == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) && page == Page.CHAT && submitDraft()) return true;
		return super.keyPressed(event);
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
			hit(cx0, ry, cw - 60, rowH - 2, () -> openContact(id));
			if (on) circle(cx0 + 20, ry + 20, 3, busy ? 0xFFFF9F0A : GREEN);
			text(clip(name, cw - 90), cx0 + 28, ry + 3, t.text());
			String status = !on ? "Offline" : !mod ? "Sem CelularCraft" : busy ? "Em chamada" : dnd ? "Nao perturbe" : "Online";
			text(status, cx0 + 28, ry + 14, !on ? t.sub() : !mod ? t.sub() : busy ? 0xFFFF9F0A : dnd ? RED : GREEN);
			int nx = cx0 + 28 + font.width(clip(name, cw - 90)) + 3;
			if (ClientState.muted(id)) {
				icon("bell_off", nx, ry + 2, 9, t.light());
				nx += 11;
			}
			iconBtn("message", cx1 - 54, ry + 12, 16, t.surface2(), t.light(), () -> openChat(CelularCraft.dmId(ClientState.me(), id), name));
			if (on && mod && !busy && !dnd) {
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
		int wh = Math.min(60, Math.max(30, (y1 - wy - 14 - 20) / 2 - 4));
		final boolean customWall = CustomImages.hasWallpaper();
		for (int i = 0; i < Theme.WALLPAPERS.length; i++) {
			int[] c = Theme.WALLPAPERS[i];
			int wx = cx0 + (i % 2) * (ww + 6), wyy = wy + (i / 2) * (wh + 12);
			final int idx = i;
			final boolean sel = i == curW && !customWall;
			op((g, mx, my) -> {
				if (sel) g.fill(wx - 2, wyy - 2, wx + ww + 2, wyy + wh + 2, t.accent());
				g.fillGradient(wx, wyy, wx + ww, wyy + wh, c[0], c[1]);
				g.drawString(font, Theme.WALLPAPER_NAMES[idx], wx + 3, wyy + wh - 10, WHITE, false);
			});
			hit(wx, wyy, ww, wh, () -> {
				CustomImages.clearWallpaper();
				set("wallpaper", idx);
			});
		}
		int by2 = Math.min(wy + 2 * (wh + 12) - 8, y1 - 16);
		int half = (cw - 4) / 2;
		button(customWall ? "Trocar..." : "Do meu computador...", cx0, by2, customWall ? half : cw, 14, customWall ? t.accent() : t.surface2(), customWall ? WHITE : t.text(), () -> chooseImage(false));
		if (!customWall) text("ou arraste uma imagem para o jogo", cx0, by2 + 16, t.sub());
		if (customWall) button("Remover", cx0 + half + 4, by2, half, 14, t.surface2(), t.text(), () -> {
			CustomImages.clearWallpaper();
			rebuildWidgets();
		});
	}

	// ====================================================================== CONFIGURACOES
	private void settingsPage() {
		header("Config.", true);
		boolean cmp = ph < 240;
		int st = cmp ? 21 : 24;
		int y = y0 - 2;
		toggle("Notificacoes", "notif", y);
		toggle("Som de chamada", "ring", y + st);
		toggle("Nao perturbe", "dnd", y + 2 * st);
		int hy = y + 3 * st;
		boolean on3d = ClientConfig.hand3d;
		rrect(cx0, hy, cw, 20, t.surface());
		text("Celular 3D na mao", cx0 + 6, hy + 6, t.text());
		op((g, mx, my) -> {
			Draw.rrect(g, cx1 - 28, hy + 4, 22, 12, on3d ? t.accent() : t.surface2());
			Draw.circle(g, on3d ? cx1 - 12 : cx1 - 22, hy + 10, 4, WHITE);
		});
		hit(cx0, hy, cw, 20, () -> {
			ClientConfig.hand3d = !ClientConfig.hand3d;
			ClientConfig.save();
			rebuildWidgets();
		});
		String[] tones = {"Sino", "Carrilhao", "Pling"};
		String[] msgs = {"Orbe", "Harpa", "Ametista"};
		int p0 = y + 4 * st + (cmp ? 4 : 8);
		int ps = cmp ? 27 : 32;
		picker("Toque", tones, "tone", p0);
		picker("Mensagem", msgs, "msgSound", p0 + ps);
		int fy = p0 + 2 * ps + 2;
		if (fy + 20 < y1) button("Tela 3D, teclas e mais...", cx0, fy, cw, 18, t.surface2(), t.text(), () -> go(Page.DISPLAY));
	}

	// ====================================================================== LOOKS (capas, papeis de parede, icones...)
	private static final String[] CAT_HELP = {
		"A capa muda o modelo 3D na sua mao; outros jogadores a veem (com o plugin).",
		"Papel de parede da tela inicial do celular e da tela 3D.",
		"Formato dos icones dos aplicativos.",
		"Moldura ao redor do seu avatar.",
		"Adesivos: envie pelo botao de brilho no chat.",
		"Cores de toda a interface do celular.",
		"Efeito animado na tela 3D (desligue em Tela 3D, se preferir)."
	};

	private void looksPage() {
		header("Cosmeticos", true);
		Cat[] cats = Cat.values();
		lookTab = Math.max(0, Math.min(cats.length - 1, lookTab));
		final Cat cur = cats[lookTab];
		List<PhoneLooks.Collection> colls = PhoneLooks.collections();
		lookColl = Math.max(0, Math.min(colls.size(), lookColl));   // 0 = todas
		final String collId = lookColl == 0 ? "" : colls.get(lookColl - 1).id();
		LookState ls = Looks.state();

		int sy = py + 40;
		button("<", cx0, sy, 18, 16, t.surface2(), t.text(), () -> {
			lookTab = (lookTab + cats.length - 1) % cats.length;
			listScroll = 0;
			saveSession();
			rebuildWidgets();
		});
		button(">", cx1 - 18, sy, 18, 16, t.surface2(), t.text(), () -> {
			lookTab = (lookTab + 1) % cats.length;
			listScroll = 0;
			saveSession();
			rebuildWidgets();
		});
		rrect(cx0 + 20, sy, cw - 40, 16, t.surface());
		textC(cur.label + "  " + (lookTab + 1) + "/" + cats.length, cx0 + cw / 2, sy + 4, t.text());
		// filtro de colecao
		int fy = sy + 19;
		button("<", cx0, fy, 18, 14, t.surface2(), t.text(), () -> {
			lookColl = (lookColl + colls.size()) % (colls.size() + 1);
			listScroll = 0;
			saveSession();
			rebuildWidgets();
		});
		button(">", cx1 - 18, fy, 18, 14, t.surface2(), t.text(), () -> {
			lookColl = (lookColl + 1) % (colls.size() + 1);
			listScroll = 0;
			saveSession();
			rebuildWidgets();
		});
		rrect(cx0 + 20, fy, cw - 40, 14, t.surface());
		textC(clip(lookColl == 0 ? "Todas as colecoes" : colls.get(lookColl - 1).name(), cw - 44), cx0 + cw / 2, fy + 3, t.text());

		List<Look> items = collId.isEmpty() ? PhoneLooks.list(cur) : PhoneLooks.list(cur, collId);
		boolean fan = false;
		for (Look l : items) fan |= PhoneLooks.collection(l.collection()) != null && PhoneLooks.collection(l.collection()).fanMade();
		int top = fy + 18, rowH = 28, bottom = y1 - 22;
		int vis = visibleRows(items.size(), rowH, top, bottom);
		scrollArrows(cx1 - 2);
		final String wearing = ls.selectedId(cur);
		for (int i = 0; i < vis && listScroll + i < items.size(); i++) {
			final Look l = items.get(listScroll + i);
			final boolean unlocked = ls.unlocked(l);
			final boolean on = l.id().equals(wearing);
			int ry = top + i * rowH;
			rrect(cx0, ry, cw, rowH - 2, on ? Draw.withAlpha(t.accent(), 0x40) : t.surface());
			op((g, mx, my) -> {
				PixTextures.Tex tx = PixTextures.get("sw:" + l.id(), 24, 24, pxl -> LookArt.swatch(pxl, l));
				if (tx != null) PixTextures.draw(g, tx, cx0 + 3, ry + 2, 24, 24);
				if (!unlocked) g.fill(cx0 + 3, ry + 2, cx0 + 27, ry + 26, 0x99000000);
			});
			if (!unlocked) icon("pin", cx0 + 9, ry + 8, 10, false);
			PhoneLooks.Collection co = PhoneLooks.collection(l.collection());
			text(clip(l.name(), cw - 70), cx0 + 31, ry + 3, t.text());
			String sub = unlocked ? (co == null ? "" : co.name()) : l.unlock().text() + " (" + ls.progress(l) + ")";
			text(clip(sub, cw - 70), cx0 + 31, ry + 14, unlocked ? (co == null ? t.sub() : (co.color() | 0xFF000000)) : t.sub());
			if (cur == Cat.STICKER) {
				text(unlocked ? "ok" : "", cx1 - 16, ry + 9, GREEN);
			} else if (!unlocked) {
				button("Bloq.", cx1 - 36, ry + 6, 34, 15, t.surface2(), t.sub(), () -> Toasts.info(l.unlock().text() + " para liberar"));
			} else if (on) {
				button("Tirar", cx1 - 36, ry + 6, 34, 15, t.surface2(), t.text(), () -> {
					Looks.select(cur, "");
					rebuildWidgets();
				});
			} else {
				button("Usar", cx1 - 36, ry + 6, 34, 15, t.accent(), WHITE, () -> {
					if (Looks.select(cur, l.id())) {
						if (cur == Cat.WALLPAPER) CustomImages.clearWallpaper();
						rebuildWidgets();
					}
				});
			}
		}
		if (items.isEmpty()) text("Nada nesta colecao", cx0, top + 6, t.sub());
		if (fan) text(clip(PhoneLooks.FAN_LABEL + " (sem vinculo com criadores)", cw), cx0, y1 - 20, t.sub());
		else text(clip(CAT_HELP[lookTab], cw), cx0, y1 - 20, t.sub());
	}

	/** Escolher um adesivo para enviar na conversa aberta. */
	private void stickersPage() {
		header("Adesivos", true);
		LookState ls = Looks.state();
		List<Look> all = new ArrayList<>();
		for (Look l : PhoneLooks.list(Cat.STICKER)) if (ls.unlocked(l)) all.add(l);
		int cols = 3, cell = (cw - 8) / cols, top = py + 44;
		int rows = (all.size() + cols - 1) / cols;
		int vis = visibleRows(rows, cell + 2, top, y1 - 10);
		scrollArrows(cx1 - 2);
		for (int r = 0; r < vis; r++) {
			for (int c = 0; c < cols; c++) {
				int idx = (listScroll + r) * cols + c;
				if (idx >= all.size()) break;
				final Look l = all.get(idx);
				int x = cx0 + c * (cell + 4), y = top + r * (cell + 2);
				rrect(x, y, cell, cell, t.surface());
				op((g, mx, my) -> {
					PixTextures.Tex tx = PixTextures.get("st:" + l.id(), 40, 40, pxl -> LookArt.sticker(pxl, l, 20, 20, 18));
					int s = Math.min(cell - 4, 40);
					if (tx != null) PixTextures.draw(g, tx, x + (cell - s) / 2, y + (cell - s) / 2, s, s);
					if (over(mx, my, x, y, cell, cell)) g.fill(x, y, x + cell, y + 1, t.accent());
				});
				hit(x, y, cell, cell, () -> sendSticker(l));
			}
		}
		if (all.isEmpty()) text("Nenhum adesivo liberado", cx0, top + 6, t.sub());
		text(clip("Mais adesivos em Looks", cw), cx0, y1 - 8, t.sub());
	}

	private void sendSticker(Look l) {
		if (convId.isEmpty()) {
			go(Page.MESSAGES);
			return;
		}
		JsonObject o = new JsonObject();
		o.addProperty("c", convId);
		o.addProperty("t", PhoneLooks.stickerToken(l.id()));
		send("msg", o);
		Looks.record(LookState.Stat.MESSAGES);
		scroll = 0;
		go(Page.CHAT);
	}

	// ====================================================================== TELA 3D / TECLAS
	private void displayPage() {
		header("Tela 3D", true);
		int y = y0 - 2, st = 18;
		clientToggle("Celular 3D na mao", ClientConfig.hand3d, y, () -> ClientConfig.hand3d = !ClientConfig.hand3d);
		clientToggle("Efeitos na tela 3D", ClientConfig.screenFx, y + st, () -> ClientConfig.screenFx = !ClientConfig.screenFx);
		clientToggle("Botao fechar rapido", ClientConfig.quickClose, y + 2 * st, () -> ClientConfig.quickClose = !ClientConfig.quickClose);
		stepper("Vista na chamada", ClientConfig.callView + "a pessoa", y + 3 * st + 1,
			() -> ClientConfig.callView = Math.max(1, ClientConfig.callView - 1), () -> ClientConfig.callView = Math.min(3, ClientConfig.callView + 1));
		stepper("Tamanho", ClientConfig.phoneScale + "%", y + 4 * st + 2,
			() -> ClientConfig.phoneScale = Math.max(70, ClientConfig.phoneScale - 10), () -> ClientConfig.phoneScale = Math.min(130, ClientConfig.phoneScale + 10));
		stepper("Posicao: lado", String.valueOf(ClientConfig.phoneOffX), y + 5 * st + 4,
			() -> ClientConfig.phoneOffX = Math.max(-10, ClientConfig.phoneOffX - 1), () -> ClientConfig.phoneOffX = Math.min(10, ClientConfig.phoneOffX + 1));
		stepper("Posicao: altura", String.valueOf(ClientConfig.phoneOffY), y + 6 * st + 6,
			() -> ClientConfig.phoneOffY = Math.max(-10, ClientConfig.phoneOffY - 1), () -> ClientConfig.phoneOffY = Math.min(10, ClientConfig.phoneOffY + 1));
		LookState ls = Looks.state();
		boolean ua = ls.unlockAll();
		int by = y + 7 * st + 8;
		if (by + 16 <= y1) clientToggle("Liberar todos os looks (teste)", ua, by, () -> {
			ls.setUnlockAll(!ls.unlockAll());
			Looks.version++;
		});
		if (by + 58 < y1) {
			text("Teclas (mude em Controles):", cx0, by + 24, t.sub());
			text("P abrir  O guardar  N foto", cx0, by + 35, t.text());
			text("Controles > CelularCraft", cx0, by + 45, t.sub());
		}
	}

	private void clientToggle(String label, boolean on, int y, Runnable flip) {
		rrect(cx0, y, cw, 16, t.surface());
		text(clip(label, cw - 36), cx0 + 6, y + 4, t.text());
		op((g, mx, my) -> {
			Draw.rrect(g, cx1 - 28, y + 2, 22, 12, on ? t.accent() : t.surface2());
			Draw.circle(g, on ? cx1 - 12 : cx1 - 22, y + 8, 4, WHITE);
		});
		hit(cx0, y, cw, 16, () -> {
			flip.run();
			ClientConfig.save();
			rebuildWidgets();
		});
	}

	private void stepper(String label, String value, int y, Runnable dec, Runnable inc) {
		rrect(cx0, y, cw, 16, t.surface());
		text(clip(label, cw - 70), cx0 + 6, y + 4, t.text());
		button("-", cx1 - 56, y + 1, 14, 14, t.surface2(), t.text(), () -> {
			dec.run();
			ClientConfig.save();
			rebuildWidgets();
		});
		textC(value, cx1 - 30, y + 4, t.text());
		button("+", cx1 - 16, y + 1, 14, 14, t.surface2(), t.text(), () -> {
			inc.run();
			ClientConfig.save();
			rebuildWidgets();
		});
	}

	/** Moldura (look) ao redor do proprio avatar, em um quadro fixo da interface. */
	private void frameOverlay(int cx, int cy, int r) {
		op((g, mx, my) -> drawFrame(g, cx, cy, r));
	}

	private static void drawFrame(GuiGraphics g, int cx, int cy, int r) {
		final Look fl = Looks.selected(Cat.FRAME);
		if (fl == null) return;
		int s = (r + 6) * 2 + 2;
		PixTextures.Tex tx = PixTextures.get("fr:" + fl.id() + ":" + r, s, s, pxl -> LookArt.frame(pxl, fl, s / 2, s / 2, r));
		if (tx != null) PixTextures.draw(g, tx, cx - s / 2, cy - s / 2, s, s);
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
		final int view = PhoneVideo.myView();           // como EU vejo o outro
		final int theirs = PhoneVideo.theirView(call);   // como o outro quer me ver

		// chamada de video ativa: imagem ao vivo do outro jogador ocupa a tela
		int infoY = 0;
		if (activeVideo) {
			int fy = py + 16;
			int fh = Math.max(70, ph - 112);
			int fx = px + 3, fw = PW - 6;
			op((g, mx, my) -> {
				Draw.rrect(g, fx, fy, fw, fh, 0xFF05080C);
				// a vista e escolhida por QUEM ASSISTE (1a: quadros do mundo dele; 2a: personagem de costas; 3a: de frente)
				boolean live = false, world = false;
				if (pcam) {
					if (view == 1) world = live = PhoneVideo.draw(g, fx, fy, fw, fh);
					if (!live) live = PhoneAvatar.draw(g, uuid, who, fx, fy + 18, fx + fw, fy + fh, true, mx, my, view == 2);
					if (view == 1 && !world && live) g.drawString(font, "Aguardando a visao do mundo...", fx + 5, fy + 21, 0xFFB8C2CC, false);
				}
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
				// sua miniatura (como na tela de FaceTime): o seu personagem como o outro lado escolheu me ver (costas ou frente)
				if (cam && theirs != 1) {
					int pw = 34, pH = 50, pxx = fx + fw - pw - 4, pyy = fy + 22;
					g.fill(pxx - 1, pyy - 1, pxx + pw + 1, pyy + pH + 1, 0xFFFFFFFF);
					g.fill(pxx, pyy, pxx + pw, pyy + pH, 0xFF0E141C);
					PhoneAvatar.draw(g, ClientState.me(), "", pxx, pyy, pxx + pw, pyy + pH, true, mx, my, theirs == 2);
				}
				// indicador de privacidade
				if (cam) {
					if ((System.currentTimeMillis() / 600) % 2 == 0) Draw.circle(g, fx + 7, fy + fh - 8, 3, RED);
					g.drawString(font, PhoneVideo.failed() ? clip("Captura falhou: " + PhoneVideo.error(), fw - 22) : (theirs == 1 ? "AO VIVO: sua tela" : theirs == 2 ? "AO VIVO: voce de costas" : "AO VIVO: voce de frente"), fx + 14, fy + fh - 12, 0xFFFFFFFF, false);
				} else {
					g.drawString(font, "Ligue a camera: o outro lado ve voce", fx + 4, fy + fh - 12, 0xAAFFFFFF, false);
				}
			});
			// vista: escolhida por quem assiste; nao muda a camera de ninguem (so o que e desenhado nesta tela)
			button(view + "a pessoa", fx + fw - 56, fy + fh - 16, 52, 12, 0x88000000, WHITE, () -> {
				ClientConfig.callView = PhoneVideo.nextView(view, ServerSupport.status() == ServerSupport.Status.SUPPORTED);
				ClientConfig.save();
				rebuildWidgets();
			});
			if (ClientConfig.callView == 1 && view != 1) op((g, mx, my) -> g.drawString(font, "1a pessoa exige o plugin no servidor", fx + 5, fy + 21, 0xFFFFC857, false));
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

	// ====================================================================== auxiliares dos novos aplicativos
	private JsonObject findContact(String id) {
		for (var e : arr("contacts")) {
			JsonObject c = e.getAsJsonObject();
			if (str(c, "id").equals(id)) return c;
		}
		return null;
	}

	private void openContact(String id) {
		if (id == null || id.isEmpty() || id.equals(ClientState.me())) {
			go(Page.PROFILE);
			return;
		}
		if (findContact(id) == null) {
			ServerSupport.notice("Perfil indisponivel");
			return;
		}
		contactId = id;
		contactFrom = page == Page.CHAT ? Page.CHAT : Page.CONTACTS;
		go(Page.CONTACT);
	}

	private void copyCoords(String raw) {
		String c = raw.startsWith("Meu local: ") ? raw.substring("Meu local: ".length()) : raw;
		Minecraft.getInstance().keyboardHandler.setClipboard(c);
		Toasts.info("Coordenadas copiadas");
	}

	private void openRemotePhoto(String id, boolean mine, String from) {
		viewRemote = id;
		viewName = "";
		viewMine = mine;
		viewFrom = from;
		photoFromChat = true;
		go(Page.PHOTO);
	}

	private void openLocalPhoto(String name) {
		viewName = name;
		viewRemote = "";
		photoFromChat = false;
		go(Page.PHOTO);
	}

	private static byte[] readQuiet(PhotoStore st, String name) {
		try {
			return st.read(name);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private List<PhotoStore.Entry> galleryList() {
		List<PhotoStore.Entry> all = Gallery.store().list();
		if (!favOnly) return all;
		List<PhotoStore.Entry> f = new ArrayList<>();
		for (PhotoStore.Entry e : all) if (e.favorite()) f.add(e);
		return f;
	}

	private static String fmtPhotoName(String name) {
		if (name.length() < 15) return name;
		return name.substring(6, 8) + "/" + name.substring(4, 6) + "/" + name.substring(0, 4) + " " + name.substring(9, 11) + ":" + name.substring(11, 13);
	}

	/** "dd/mm" da foto (a partir do nome AAAAMMDD_HHMMSS_mmm.png); vazio se o nome nao tem data. */
	private static String fmtThumbDate(String name) {
		return name.length() < 8 ? "" : name.substring(6, 8) + "/" + name.substring(4, 6);
	}

	private static String fmtMb(long bytes) {
		return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
	}

	private void sendPhotoTo(String photoName, String conv, String title) {
		String err;
		try {
			err = PhotoUpload.start(conv, Gallery.store().read(photoName));
		} catch (java.io.IOException e) {
			err = "Nao foi possivel ler a foto";
		}
		if (err != null) {
			Toasts.push("Foto", err);
			return;
		}
		Toasts.push("Foto", "Enviando para " + title + "...");
		sendConv = "";
		sharePhoto = "";
		shareTo = "";
		openChat(conv, title);
	}

	private void sendProfile(int banner) {
		JsonObject o = new JsonObject();
		o.addProperty("bio", bioDraft == null ? "" : bioDraft);
		o.addProperty("banner", banner);
		send("profile", o);
	}

	private void banner(int top, int h, int color) {
		int c2 = Theme.darker(color);
		op((g, mx, my) -> g.fillGradient(px + 1, top, px + PW - 1, top + h, color, c2));
	}

	/** Linhas de texto simples (mensagens de "indisponivel"). */
	private void notes(int y, int color, String... lines) {
		for (int i = 0; i < lines.length; i++) text(lines[i], cx0, y + i * 11, color);
	}

	// ====================================================================== CAMERA
	private void cameraPage() {
		int cx = (cx0 + cx1) / 2;
		iconBtn("back", cx0 + 8, py + 27, 16, 0x33FFFFFF, false, this::goBack);
		bold("Camera", cx0 + 22, py + 23, WHITE);
		notes(py + 44, 0xFFB5BFCB, "Enquadre o mundo e toque", "no botao. A foto mostra o", "que voce ve, sem o celular", "e sem a interface.");

		PhotoStore st = Gallery.store();
		List<PhotoStore.Entry> list = st.list();
		int shutY = py + ph - 50;
		text("Temporizador", cx0, shutY - 58, 0xFF8A94A3);
		int[] secs = {0, 3, 5, 10};
		int bw = (cw - 9) / 4;
		for (int i = 0; i < secs.length; i++) {
			final int sv = secs[i];
			boolean sel = ClientConfig.cameraTimer == sv;
			button(sv == 0 ? "Off" : sv + "s", cx0 + i * (bw + 3), shutY - 47, bw, 15, sel ? t.accent() : 0x33FFFFFF, WHITE, () -> {
				ClientConfig.cameraTimer = sv;
				ClientConfig.save();
				rebuildWidgets();
			});
		}
		// ultima foto -> galeria
		int tx = cx0 + 2, ty = shutY - 14;
		if (list.isEmpty()) {
			rrect(tx, ty, 28, 28, 0x22FFFFFF);
		} else {
			final String last = list.get(0).name();
			op((g, mx, my) -> {
				PhotoTextures.Tex tex = PhotoTextures.get("l:" + last, () -> readQuiet(st, last));
				if (tex != null) PhotoTextures.cover(g, tex, tx, ty, 28, 28);
				else Draw.rrect(g, tx, ty, 28, 28, 0x22FFFFFF);
			});
			hit(tx, ty, 28, 28, () -> go(Page.GALLERY));
		}
		text(list.size() + (list.size() == 1 ? " foto" : " fotos"), cx1 - font.width(list.size() + (list.size() == 1 ? " foto" : " fotos")), shutY - 3, 0xFF8A94A3);
		// obturador
		op((g, mx, my) -> {
			boolean hov = over(mx, my, cx - 22, shutY - 22, 44, 44);
			Draw.circle(g, cx, shutY, 22, 0x66FFFFFF);
			Draw.circle(g, cx, shutY, 17, hov ? 0xFFE6E6E6 : WHITE);
		});
		hit(cx - 22, shutY - 22, 44, 44, () -> PhoneCamera.request(Minecraft.getInstance(), true, ClientConfig.cameraTimer));
	}

	/** Moldura de enquadramento (cantos e regra dos tercos) por cima do mundo enquanto a pagina Camera esta aberta. */
	private void viewfinder(GuiGraphics g) {
		int w = this.width, h = this.height, m = 8, l = 16, c = 0xDDFFFFFF, grid = 0x22FFFFFF;
		g.fill(w / 3, m, w / 3 + 1, h - m, grid);
		g.fill(2 * w / 3, m, 2 * w / 3 + 1, h - m, grid);
		g.fill(m, h / 3, w - m, h / 3 + 1, grid);
		g.fill(m, 2 * h / 3, w - m, 2 * h / 3 + 1, grid);
		g.fill(m, m, m + l, m + 1, c);
		g.fill(m, m, m + 1, m + l, c);
		g.fill(w - m - l, m, w - m, m + 1, c);
		g.fill(w - m - 1, m, w - m, m + l, c);
		g.fill(m, h - m - 1, m + l, h - m, c);
		g.fill(m, h - m - l, m + 1, h - m, c);
		g.fill(w - m - l, h - m - 1, w - m, h - m, c);
		g.fill(w - m - 1, h - m - l, w - m, h - m, c);
	}

	// ====================================================================== GALERIA
	private void galleryPage() {
		boolean pick = !sendConv.isEmpty();
		header(pick ? "Enviar foto" : "Galeria", true);
		PhotoStore st = Gallery.store();
		List<PhotoStore.Entry> all = st.list();
		List<PhotoStore.Entry> list = galleryList();
		int fy = py + 40, fw = (cw - 4) / 2;
		button("Todas (" + all.size() + ")", cx0, fy, fw, 14, !favOnly ? t.accent() : t.surface2(), !favOnly ? WHITE : t.text(), () -> {
			favOnly = false;
			listScroll = 0;
			rebuildWidgets();
		});
		button("Favoritas", cx0 + fw + 4, fy, fw, 14, favOnly ? t.accent() : t.surface2(), favOnly ? WHITE : t.text(), () -> {
			favOnly = true;
			listScroll = 0;
			rebuildWidgets();
		});
		int top = py + 58, tw = (cw - 4) / 2, th = 40, rowH = th + 4;
		int rows = (list.size() + 1) / 2;
		int vis = visibleRows(rows, rowH, top, y1 - 12);
		scrollArrows(cx1 - 2);
		for (int r = 0; r < vis; r++) {
			for (int c = 0; c < 2; c++) {
				int idx = (listScroll + r) * 2 + c;
				if (idx >= list.size()) break;
				PhotoStore.Entry en = list.get(idx);
				final String nm = en.name();
				final boolean fav = en.favorite();
				int x = cx0 + c * (tw + 4), y = top + r * rowH;
				op((g, mx, my) -> {
					PhotoTextures.Tex tex = PhotoTextures.get("l:" + nm, () -> readQuiet(st, nm));
					if (tex != null) PhotoTextures.cover(g, tex, x, y, tw, th);
					else Draw.rrect(g, x, y, tw, th, t.surface2());
					String stamp = fmtThumbDate(nm);
					if (!stamp.isEmpty()) {
						g.fill(x, y + th - 10, x + tw, y + th, 0x99000000);
						g.drawString(font, stamp, x + 3, y + th - 9, 0xFFE8EAED, false);
					}
					if (fav) {
						Draw.circle(g, x + tw - 7, y + 7, 5, 0x99000000);
						Draw.icon(g, "star", x + tw - 11, y + 3, 8, false);
					}
					if (over(mx, my, x, y, tw, th)) {
						int a = t.accent();
						g.fill(x, y, x + tw, y + 1, a);
						g.fill(x, y + th - 1, x + tw, y + th, a);
						g.fill(x, y, x + 1, y + th, a);
						g.fill(x + tw - 1, y, x + tw, y + th, a);
					}
				});
				hit(x, y, tw, th, () -> openLocalPhoto(nm));
			}
		}
		if (list.isEmpty()) {
			notes(top + 6, t.sub(), favOnly ? "Nenhuma foto favorita." : "Nenhuma foto ainda.");
			if (!favOnly && !pick) button("Abrir a camera", cx0, top + 24, cw, 18, t.accent(), WHITE, () -> go(Page.CAMERA));
		}
		long total = 0;
		for (PhotoStore.Entry e : all) total += e.size();
		text(all.size() + "/" + PhotoStore.MAX_PHOTOS + " fotos - " + fmtMb(total), cx0, y1 - 8, t.sub());
	}

	// ====================================================================== FOTO (visualizador)
	private void photoPage() {
		boolean remote = !viewRemote.isEmpty();
		int ix = px + 3, iw = PW - 6, iy = py + 16, ih = ph - 16 - 50;
		PhotoStore st = Gallery.store();
		final String name = viewName, rid = viewRemote;
		final String key = remote ? "r:" + rid : "l:" + name;
		if (remote) RemotePhotos.request(rid);
		op((g, mx, my) -> {
			g.fill(ix, iy, ix + iw, iy + ih, 0xFF000000);
			PhotoTextures.Tex tex = (!remote || RemotePhotos.has(rid))
				? PhotoTextures.get(key, () -> remote ? RemotePhotos.get(rid) : readQuiet(st, name)) : null;
			if (tex != null) {
				PhotoTextures.fit(g, tex, ix, iy, iw, ih);
			} else {
				String m = remote ? "Carregando foto..." : "Foto indisponivel";
				if (remote) RemotePhotos.request(rid);
				g.drawString(font, m, ix + (iw - font.width(m)) / 2, iy + ih / 2 - 4, 0xFF9AA5B1, false);
			}
			g.fill(ix, iy, ix + iw, iy + 18, 0xAA000000);
		});
		iconBtn("back", px + 14, iy + 9, 14, 0x33FFFFFF, false, this::goBack);
		text(clip(remote ? "De " + viewFrom : fmtPhotoName(name), iw - 30), px + 26, iy + 5, WHITE);

		int by = py + ph - 34;
		if (remote) {
			boolean mine = viewMine;
			int bw = mine ? (cw - 4) / 2 : cw;
			button("Salvar na galeria", cx0, by - 8, bw, 18, t.accent(), WHITE, () -> saveRemote(rid));
			if (mine) button("Apagar p/ todos", cx0 + bw + 4, by - 8, bw, 18, 0xFF8A2A2A, WHITE, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", rid);
				send("pdel", o);
				RemotePhotos.forget(rid);
				go(Page.CHAT);
			});
			return;
		}
		List<PhotoStore.Entry> list = galleryList();
		int idx = -1;
		for (int i = 0; i < list.size(); i++) if (list.get(i).name().equals(name)) idx = i;
		if (confirmDel) {
			int cx = (cx0 + cx1) / 2;
			textC("Apagar esta foto?", cx, by - 10, WHITE);
			button("Cancelar", cx0, by + 2, (cw - 4) / 2, 18, 0x33FFFFFF, WHITE, () -> {
				confirmDel = false;
				rebuildWidgets();
			});
			button("Apagar", cx0 + (cw - 4) / 2 + 4, by + 2, (cw - 4) / 2, 18, 0xFF8A2A2A, WHITE, () -> deleteLocal(name));
			return;
		}
		final int cur = idx;
		boolean hasPrev = idx > 0, hasNext = idx >= 0 && idx < list.size() - 1;
		button("<", cx0, by, 18, 18, hasPrev ? 0x33FFFFFF : 0x11FFFFFF, hasPrev ? WHITE : 0x66FFFFFF, () -> {
			if (hasPrev) {
				viewName = list.get(cur - 1).name();
				rebuildWidgets();
			}
		});
		button(">", cx1 - 18, by, 18, 18, hasNext ? 0x33FFFFFF : 0x11FFFFFF, hasNext ? WHITE : 0x66FFFFFF, () -> {
			if (hasNext) {
				viewName = list.get(cur + 1).name();
				rebuildWidgets();
			}
		});
		int cx = (cx0 + cx1) / 2;
		if (!sendConv.isEmpty()) {
			final String conv = sendConv, title = sendName;
			button("Enviar para " + clip(title, cw - 100), cx0 + 22, by, cw - 44, 18, GREEN, WHITE, () -> sendPhotoTo(name, conv, title));
			return;
		}
		boolean fav = st.isFavorite(name);
		iconBtn(fav ? "star" : "star_o", cx - 24, by + 9, 20, fav ? 0xFFB8860B : 0x33FFFFFF, false, () -> {
			st.toggleFavorite(name);
			rebuildWidgets();
		});
		if (ServerSupport.status() == ServerSupport.Status.SUPPORTED) {
			iconBtn("share", cx, by + 9, 20, t.accent(), false, () -> {
				sharePhoto = name;
				shareTo = "";
				go(Page.SHARE);
			});
		}
		iconBtn("trash", cx + 24, by + 9, 20, 0xFF8A2A2A, false, () -> {
			confirmDel = true;
			rebuildWidgets();
		});
	}

	private void deleteLocal(String name) {
		List<PhotoStore.Entry> list = galleryList();
		int idx = 0;
		for (int i = 0; i < list.size(); i++) if (list.get(i).name().equals(name)) idx = i;
		Gallery.store().delete(name);
		ScreenSnapshots.invalidatePhotoCount();
		PhotoTextures.drop("l:" + name);
		confirmDel = false;
		List<PhotoStore.Entry> after = galleryList();
		if (after.isEmpty()) {
			go(Page.GALLERY);
		} else {
			viewName = after.get(Math.min(idx, after.size() - 1)).name();
			rebuildWidgets();
		}
	}

	private void saveRemote(String id) {
		byte[] b = RemotePhotos.get(id);
		if (b == null) {
			Toasts.info("A foto ainda esta carregando");
			return;
		}
		try {
			String n = Gallery.store().save(b);
			Toasts.info(n != null ? "Foto salva na galeria" : "Foto invalida");
		} catch (java.io.IOException e) {
			Toasts.info("Nao foi possivel salvar a foto");
		}
	}

	// ====================================================================== PERFIL
	private void profilePage() {
		var pl = Minecraft.getInstance().player;
		final String myName = pl != null ? pl.getName().getString() : "";
		final String myId = pl != null ? pl.getUUID().toString() : "";
		if (bioDraft == null) bioDraft = ClientState.setStr("bio");
		int banner = ClientState.setInt("banner");
		boolean cmp = ph < 240;
		boolean sup = ServerSupport.status() == ServerSupport.Status.SUPPORTED;
		int bTop = py + 16, bH = cmp ? 34 : 42;
		banner(bTop, bH, Theme.banner(banner));
		iconBtn("back", cx0 + 8, py + 27, 16, 0x55000000, false, this::goBack);
		bold("Perfil", cx0 + 22, py + 23, WHITE);
		int ay = bTop + bH;
		op((g, mx, my) -> Draw.avatar(g, font, myId, myName, cx0 + 20, ay, 15, t.bg()));
		frameOverlay(cx0 + 20, ay, 15);
		hit(cx0 + 5, ay - 15, 30, 30, () -> chooseImage(true));
		bold(clip(myName, cw - 44), cx0 + 40, ay + 3, t.text());
		text(ClientState.isLocal() ? "Modo local" : sup ? "Online" : "Conectando...", cx0 + 40, ay + 13, t.sub());

		int tabY = ay + 20, tw = (cw - 4) / 2;
		button("Perfil", cx0, tabY, tw, 14, profileTab == 0 ? t.accent() : t.surface2(), profileTab == 0 ? WHITE : t.text(), () -> {
			profileTab = 0;
			listScroll = 0;
			rebuildWidgets();
		});
		button("Privacidade", cx0 + tw + 4, tabY, tw, 14, profileTab == 1 ? t.accent() : t.surface2(), profileTab == 1 ? WHITE : t.text(), () -> {
			profileTab = 1;
			listScroll = 0;
			rebuildWidgets();
		});
		int y = tabY + 20;
		if (profileTab == 0) profileEdit(y, banner, cmp, sup);
		else profilePrivacy(y, sup);
	}

	private void profileEdit(int y, int banner, boolean cmp, boolean sup) {
		text("Frase (ate 40 letras)", cx0, y, t.sub());
		rrect(cx0, y + 10, cw, 16, t.surface2());
		EditBox bb = new EditBox(font, cx0 + 6, y + 14, cw - 12, 10, Component.empty());
		bb.setBordered(false);
		bb.setMaxLength(40);
		bb.setTextColor(t.text());
		bb.setHint(Component.literal("Escreva algo sobre voce"));
		bb.setValue(bioDraft);
		bb.setResponder(s -> bioDraft = s);
		addRenderableWidget(bb);
		y += 32;
		text("Cor do perfil", cx0, y, t.sub());
		for (int i = 0; i < Theme.BANNERS.length; i++) {
			final int idx = i, sx = cx0 + i * 17, sy = y + 10;
			final boolean sel = i == banner;
			op((g, mx, my) -> {
				if (sel) Draw.rrect(g, sx - 2, sy - 2, 16, 16, t.text());
				Draw.rrect(g, sx, sy, 12, 12, Theme.banner(idx));
			});
			hit(sx - 1, sy - 1, 14, 14, () -> sendProfile(idx));
		}
		y += 30;
		if (!cmp) {
			final boolean hasPfp = CustomImages.hasProfile();
			text("Foto de perfil", cx0, y, t.sub());
			button("Escolher", cx1 - (hasPfp ? 92 : 46), y - 3, 46, 13, t.surface2(), t.text(), () -> chooseImage(true));
			if (hasPfp) button("Remover", cx1 - 44, y - 3, 44, 13, t.surface2(), t.text(), () -> {
				CustomImages.clearProfile();
				rebuildWidgets();
			});
			y += 17;
		}
		if (!cmp) {
			Look wc = Looks.selected(Cat.CASE);
			text("Capa do celular", cx0, y, t.sub());
			text(clip(wc == null ? "Padrao" : wc.name(), cw - 90), cx0 + 78, y, t.text());
			final int cy2 = y;
			button("Trocar", cx1 - 42, cy2 - 3, 42, 13, t.surface2(), t.text(), () -> go(Page.LOOKS));
		}
		int by = y1 - 18;
		int bw = sup ? (cw - 4) / 2 : cw;
		button("Salvar", cx0, by, bw, 16, t.accent(), WHITE, () -> sendProfile(ClientState.setInt("banner")));
		if (sup) button("Compartilhar", cx0 + bw + 4, by, bw, 16, t.surface2(), t.text(), () -> {
			sharePhoto = "";
			shareTo = "";
			go(Page.SHARE);
		});
	}

	/** Abre a janela de arquivos do sistema para escolher a foto de perfil (profile) ou o papel de parede. */
	private void chooseImage(boolean profile) {
		FilePicker.pickImage(profile ? "Escolha a foto de perfil" : "Escolha o papel de parede", path -> {
			if (path == null) Toasts.info("Nenhum arquivo escolhido. Se a janela nao abriu, arraste a imagem para o jogo");
			else importImage(profile, path);
		});
	}

	/** Importa fora da thread principal (ler e reduzir uma imagem grande pode demorar) e avisa o resultado. */
	private void importImage(boolean profile, Path path) {
		Toasts.info("Carregando imagem...");
		Thread th = new Thread(() -> {
			String err = null;
			try {
				if (profile) CustomImages.importProfile(path);
				else CustomImages.importWallpaper(path);
			} catch (ImageFit.ImageException e) {
				err = e.getMessage();
			} catch (Throwable e) {
				CelularCraft.LOGGER.warn("Nao foi possivel importar a imagem {}", path, e);
				err = "Nao foi possivel usar esta imagem";
			}
			final String fe = err;
			Minecraft.getInstance().execute(() -> {
				Toasts.info(fe != null ? fe : profile ? "Foto de perfil atualizada" : "Papel de parede atualizado");
				if (Minecraft.getInstance().screen == this) rebuildWidgets();
			});
		}, "celularcraft-image-import");
		th.setDaemon(true);
		th.start();
	}

	/** Arrastar uma imagem para a janela do jogo: no Perfil vira foto de perfil; no Inicio, em Aparencia ou em Tela 3D vira papel de parede. */
	@Override
	public void onFilesDrop(List<Path> paths) {
		if (paths == null || paths.isEmpty()) return;
		Path first = paths.get(0);
		if (!FileDialogCmd.isImageName(first.getFileName() == null ? "" : first.getFileName().toString())) {
			Toasts.info("Use uma imagem PNG, JPG, GIF ou BMP");
			return;
		}
		if (page == Page.PROFILE) importImage(true, first);
		else if (page == Page.APPEARANCE || page == Page.HOME || page == Page.DISPLAY) importImage(false, first);   // papel de parede
		else Toasts.info("Solte a imagem em Inicio/Aparencia (papel de parede) ou em Perfil (foto)");
	}

	private void profilePrivacy(int y, boolean sup) {
		if (!sup) {
			notes(y, t.sub(), "A privacidade de fotos e os", "bloqueios valem em servidores", "com o CelularCraft.");
			return;
		}
		text("Quem pode me enviar fotos", cx0, y, t.sub());
		String[] opt = {"Todos os jogadores", "Quem ja falou comigo", "Ninguem"};
		int cur = ClientState.setInt("photos");
		for (int i = 0; i < opt.length; i++) {
			final int idx = i, ry = y + 10 + i * 17;
			final boolean sel = i == cur;
			rrect(cx0, ry, cw, 15, sel ? Draw.withAlpha(t.accent(), 0x40) : t.surface());
			circle(cx0 + 8, ry + 7, 4, sel ? t.accent() : t.surface2());
			if (sel) circle(cx0 + 8, ry + 7, 2, WHITE);
			text(opt[i], cx0 + 17, ry + 3, t.text());
			hit(cx0, ry, cw, 15, () -> set("photos", idx));
		}
		int by = y + 66;
		text("Bloqueados", cx0, by, t.sub());
		List<JsonObject> blocked = new ArrayList<>();
		for (var e : arr("contacts")) {
			JsonObject c = e.getAsJsonObject();
			if (c.has("blk") && c.get("blk").getAsBoolean()) blocked.add(c);
		}
		int top = by + 11, rowH = 20;
		int vis = visibleRows(blocked.size(), rowH, top, y1);
		for (int i = 0; i < vis && listScroll + i < blocked.size(); i++) {
			JsonObject c = blocked.get(listScroll + i);
			final String id = str(c, "id");
			int ry = top + i * rowH;
			text(clip(str(c, "name"), cw - 64), cx0, ry + 5, t.text());
			button("Desbloq.", cx1 - 56, ry + 1, 56, 15, t.surface2(), t.text(), () -> blockToggle(id));
		}
		if (blocked.isEmpty()) text("Ninguem bloqueado", cx0, top + 2, t.sub());
		scrollArrowsAt(by + 3);
	}

	/** Setas de rolagem em uma linha qualquer (a pagina Privacidade rola so a lista de bloqueados). */
	private void scrollArrowsAt(int cy) {
		if (maxScroll <= 0) return;
		iconBtn("up", cx1 - 16, cy, 12, t.surface2(), t.light(), () -> {
			listScroll = Math.max(0, listScroll - 1);
			rebuildWidgets();
		});
		iconBtn("down", cx1, cy, 12, t.surface2(), t.light(), () -> {
			listScroll = Math.min(maxScroll, listScroll + 1);
			rebuildWidgets();
		});
	}

	private void blockToggle(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		send("block", o);
	}

	// ====================================================================== PERFIL DE OUTRO JOGADOR
	private void contactPage() {
		JsonObject c = findContact(contactId);
		if (c == null) {
			header("Perfil", true);
			text("Jogador nao encontrado", cx0, y0, t.sub());
			return;
		}
		String name = str(c, "name");
		boolean on = c.has("on") && c.get("on").getAsBoolean();
		boolean busy = c.has("busy") && c.get("busy").getAsBoolean();
		boolean dnd = c.has("dnd") && c.get("dnd").getAsBoolean();
		boolean mod = !c.has("mod") || c.get("mod").getAsBoolean();
		boolean blk = c.has("blk") && c.get("blk").getAsBoolean();
		boolean sup = ServerSupport.status() == ServerSupport.Status.SUPPORTED;
		boolean cmp = ph < 240;
		int bTop = py + 16, bH = cmp ? 34 : 42;
		banner(bTop, bH, Theme.banner(c.has("ban") ? c.get("ban").getAsInt() : 0));
		iconBtn("back", cx0 + 8, py + 27, 16, 0x55000000, false, this::goBack);
		bold("Perfil", cx0 + 22, py + 23, WHITE);
		int ay = bTop + bH;
		final String id = contactId;
		op((g, mx, my) -> Draw.avatar(g, font, id, name, cx0 + 20, ay, 15, t.bg()));
		bold(clip(name, cw - 44), cx0 + 40, ay + 3, t.text());
		String status = !on ? "Offline" : !mod ? "Sem CelularCraft" : busy ? "Em chamada" : dnd ? "Nao perturbe" : "Online";
		text(status, cx0 + 40, ay + 13, !on || !mod ? t.sub() : busy ? 0xFFFF9F0A : dnd ? RED : GREEN);
		int y = ay + 22;
		String bio = str(c, "bio");
		if (!bio.isEmpty()) {
			rrect(cx0, y, cw, 26, t.surface());
			List<FormattedCharSequence> lines = font.split(Component.literal(bio), cw - 10);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				FormattedCharSequence line = lines.get(i);
				final int ly = y + 4 + i * 10;
				op((g, mx, my) -> g.drawString(font, line, cx0 + 5, ly, t.text(), false));
			}
			y += 30;
		} else {
			text("Sem frase de perfil", cx0, y + 2, t.sub());
			y += 14;
		}
		// acoes (ancoradas embaixo)
		boolean canCall = on && mod && !busy && !dnd && (sup || ClientState.isLocal()) && !blk;
		int row2 = y1 - 18, row1 = y1 - 40;
		int bw = (cw - 4) / 2;
		boolean canBlock = sup;
		boolean muted = ClientState.muted(id);
		button(muted ? "Reativar aviso" : "Silenciar", cx0, row2, canBlock ? bw : cw, 16, t.surface2(), t.text(), () -> muteContact(id));
		if (canBlock) button(blk ? "Desbloquear" : "Bloquear", cx0 + bw + 4, row2, bw, 16, blk ? t.surface2() : 0xFF8A2A2A, blk ? t.text() : WHITE, () -> blockToggle(id));
		int msgW = canCall ? cw - 40 : cw;
		button("Mensagem", cx0, row1, msgW, 18, t.accent(), WHITE, () -> openChat(CelularCraft.dmId(ClientState.me(), id), name));
		if (canCall) {
			iconBtn("phone", cx1 - 28, row1 + 9, 18, GREEN, false, () -> startCall(id, false));
			iconBtn("video", cx1 - 8, row1 + 9, 18, t.accent(), false, () -> startCall(id, true));
		}
	}

	// ====================================================================== COMPARTILHAR
	private void sharePage() {
		header("Compartilhar", true);
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED) {
			notes(y0 + 4, t.sub(), "Compartilhar precisa do", "CelularCraft no servidor.", "Neste servidor so ha /msg.");
			return;
		}
		if (shareTo.isEmpty()) {
			text(sharePhoto.isEmpty() ? "Escolha o contato" : "Enviar foto para:", cx0, py + 42, t.sub());
			searchBox(py + 52);
			List<JsonObject> rows = new ArrayList<>();
			for (var e : arr("contacts")) {
				JsonObject c = e.getAsJsonObject();
				if (str(c, "id").equals(ClientState.me())) continue;
				if (search.isEmpty() || str(c, "name").toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) rows.add(c);
			}
			rows.sort((a, b) -> str(a, "name").compareToIgnoreCase(str(b, "name")));
			int top = py + 74, rowH = 22;
			int vis = visibleRows(rows.size(), rowH, top, y1);
			scrollArrows(cx1 - 2);
			for (int i = 0; i < vis && listScroll + i < rows.size(); i++) {
				JsonObject c = rows.get(listScroll + i);
				final String id = str(c, "id"), name = str(c, "name");
				int ry = top + i * rowH;
				op((g, mx, my) -> {
					if (over(mx, my, cx0, ry, cw, rowH - 2)) Draw.rrect(g, cx0, ry, cw, rowH - 2, t.surface());
				});
				avatar(id, name, cx0 + 10, ry + 9, 8);
				text(clip(name, cw - 30), cx0 + 24, ry + 5, t.text());
				hit(cx0, ry, cw, rowH - 2, () -> {
					shareTo = id;
					shareToName = name;
					search = "";
					if (!sharePhoto.isEmpty()) sendPhotoTo(sharePhoto, CelularCraft.dmId(ClientState.me(), id), name);
					else rebuildWidgets();
				});
			}
			if (rows.isEmpty()) text("Nenhum contato", cx0, top + 6, t.sub());
			return;
		}
		final String id = shareTo, name = shareToName;
		final String conv = CelularCraft.dmId(ClientState.me(), id);
		rrect(cx0, py + 40, cw, 26, t.surface());
		avatar(id, name, cx0 + 14, py + 53, 9);
		text(clip(name, cw - 90), cx0 + 29, py + 49, t.text());
		button("Trocar", cx1 - 40, py + 46, 36, 14, t.surface2(), t.text(), () -> {
			shareTo = "";
			rebuildWidgets();
		});
		String[][] opts = {
			{"image", "Foto da galeria", "Escolha uma foto para enviar"},
			{"pin", "Minha localizacao", "Suas coordenadas de agora"},
			{"idcard", "Meu perfil", "Seu nome e sua frase"}
		};
		int[] cols = {0xFFFF5C8A, 0xFF34C759, 0xFF5E5CE6};
		for (int i = 0; i < opts.length; i++) {
			final int k = i;
			int ry = py + 74 + i * 34;
			op((g, mx, my) -> {
				boolean hov = over(mx, my, cx0, ry, cw, 30);
				Draw.rrect(g, cx0, ry, cw, 30, hov ? t.surface2() : t.surface());
				Draw.rrect(g, cx0 + 4, ry + 4, 22, 22, cols[k]);
				Draw.icon(g, opts[k][0], cx0 + 8, ry + 8, 14, false);
				g.drawString(font, opts[k][1], cx0 + 31, ry + 6, t.text(), false);
				g.drawString(font, clip(opts[k][2], cw - 36), cx0 + 31, ry + 17, t.sub(), false);
			});
			hit(cx0, ry, cw, 30, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("c", conv);
				if (k == 0) {
					sendConv = conv;
					sendName = name;
					pickFrom = Page.SHARE;
					go(Page.GALLERY);
				} else {
					send(k == 1 ? "loc" : "card", o);
					shareTo = "";
					openChat(conv, name);
				}
			});
		}
		if (py + 74 + 3 * 34 + 24 < y1) notes(py + 74 + 3 * 34 + 4, t.sub(), "Fotos so em conversas privadas;", "quem recebe escolhe quem pode enviar.");
	}

	// ====================================================================== desenho
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// sem blur do jogo: o escurecimento e desenhado em render()
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		if (page == Page.CAMERA && !PhoneCamera.busy()) viewfinder(g);
		int n = Math.min(chromeCount, ops.size());
		for (int i = 0; i < n; i++) ops.get(i).draw(g, mouseX, mouseY);
		// transicao entre telas: o conteudo desliza ~14 px (da direita ao avancar, da esquerda ao voltar), dentro da moldura
		long dt = System.currentTimeMillis() - pageAt;
		float k = Math.max(0f, Math.min(1f, dt / 200f));
		int dx = Math.round((1f - (1f - (1f - k) * (1f - k))) * 14 * slideDir);
		if (dx != 0) {
			g.enableScissor(px + 1, py + 1, px + PW - 1, py + ph - 1);
			g.pose().pushMatrix();
			g.pose().translate(dx, 0f);
		}
		for (int i = n; i < ops.size(); i++) ops.get(i).draw(g, mouseX, mouseY);
		super.render(g, mouseX, mouseY, delta);
		if (dx != 0) {
			g.pose().popMatrix();
			g.disableScissor();
		}
		// transicao suave entre telas (fade-in)
		if (dt < 180) {
			int a = (int) (255 * (1f - dt / 180f));
			int base = isDark(page) ? 0x101820 : (t.bg() & 0xFFFFFF);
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
