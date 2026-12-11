package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A tela do celular. Tudo e desenhado a partir do ultimo estado enviado pelo servidor. */
public class PhoneScreen extends Screen {
	private enum Page { HOME, CONTACTS, CONVS, GROUP, CHAT, CALL }

	private record Label(FormattedCharSequence text, int x, int y, int color) {}

	private static final int PW = 160;
	private static final int WHITE = 0xFFFFFFFF, GREEN = 0xFF55FF55, GRAY = 0xFFAAAAAA, RED = 0xFFFF5555, MINE = 0xFF8AE88A, DIM = 0xFF7F8FA4;

	private Page page = Page.HOME;
	private String convId = "";
	private String convTitle = "";
	private int scroll = 0, listPage = 0;
	private String draft = "", groupName = "";
	private final Set<String> picked = new HashSet<>();
	private final List<Label> labels = new ArrayList<>();
	private int px, py, ph, x0, x1, y0, y1;
	private String partnerId = "";

	public PhoneScreen() {
		super(Component.literal("Celular"));
	}

	public static void open(Minecraft mc) {
		mc.setScreen(new PhoneScreen());
		send("sync", null);
	}

	private static void send(String action, JsonObject extra) {
		JsonObject o = extra == null ? new JsonObject() : extra;
		o.addProperty("a", action);
		ClientPlayNetworking.send(new PhonePayloads.C2S(o.toString()));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public void onState() {
		JsonObject call = ClientState.call();
		if (call == null && page == Page.CALL) page = Page.HOME;
		if (ClientState.ringingIn()) page = Page.CALL;
		rebuildWidgets();
	}

	// ------------------------------------------------------------------ layout
	@Override
	protected void init() {
		labels.clear();
		ph = Math.min(250, this.height - 8);
		px = (this.width - PW) / 2;
		py = (this.height - ph) / 2;
		x0 = px + 8;
		x1 = px + PW - 8;
		y0 = py + 36;
		y1 = py + ph - 12;

		JsonObject call = ClientState.call();
		if (call == null && page == Page.CALL) page = Page.HOME;

		// cabecalho
		if (page != Page.HOME && page != Page.CALL) {
			addRenderableWidget(Button.builder(Component.literal("<"), b -> goBack())
				.bounds(x0, py + 16, 14, 14).build());
		}
		switch (page) {
			case HOME -> homePage(call);
			case CONTACTS -> contactsPage();
			case CONVS -> convsPage();
			case GROUP -> groupPage();
			case CHAT -> chatPage();
			case CALL -> callPage(call);
		}
	}

	private void goBack() {
		page = (page == Page.CHAT) ? Page.CONVS : Page.HOME;
		listPage = 0;
		rebuildWidgets();
	}

	private void go(Page p) {
		page = p;
		listPage = 0;
		scroll = 0;
		rebuildWidgets();
	}

	private void title(String s) {
		String t = font.plainSubstrByWidth(s, PW - 60);
		label(t, x0 + 20, py + 19, WHITE);
	}

	private void label(String s, int x, int y, int color) {
		labels.add(new Label(Component.literal(s).getVisualOrderText(), x, y, color));
	}

	private void labelCenter(String s, int cx, int y, int color) {
		label(s, cx - font.width(s) / 2, y, color);
	}

	private JsonArray arr(String key) {
		return ClientState.state.has(key) ? ClientState.state.getAsJsonArray(key) : new JsonArray();
	}

	// ------------------------------------------------------------------ HOME
	private void homePage(JsonObject call) {
		int w = x1 - x0;
		int y = y0;
		if (call != null) {
			addRenderableWidget(Button.builder(Component.literal("Em chamada: " + font.plainSubstrByWidth(call.get("name").getAsString(), 60)), b -> go(Page.CALL))
				.bounds(x0, y, w, 20).build());
			y += 26;
		}
		addRenderableWidget(Button.builder(Component.literal("Contatos"), b -> go(Page.CONTACTS)).bounds(x0, y, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal(ClientState.totalUnread() > 0 ? "Conversas (" + ClientState.totalUnread() + ")" : "Conversas"), b -> go(Page.CONVS)).bounds(x0, y + 26, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Novo grupo"), b -> go(Page.GROUP)).bounds(x0, y + 52, w, 20).build());
		label("Aperte ESC para guardar", x0, y1 - 12, DIM);
	}

	// ------------------------------------------------------------------ CONTATOS
	private void contactsPage() {
		title("Contatos");
		JsonArray contacts = arr("contacts");
		int rowH = 22;
		int perPage = Math.max(1, (y1 - y0 - 18) / rowH);
		clampPage(contacts.size(), perPage);
		int w = x1 - x0;
		for (int i = listPage * perPage; i < Math.min(contacts.size(), (listPage + 1) * perPage); i++) {
			JsonObject c = contacts.get(i).getAsJsonObject();
			String id = c.get("id").getAsString();
			String name = c.get("name").getAsString();
			boolean on = c.get("on").getAsBoolean();
			int ry = y0 + (i - listPage * perPage) * rowH;
			label(font.plainSubstrByWidth(name, w - 84), x0, ry + 6, on ? GREEN : GRAY);
			addRenderableWidget(Button.builder(Component.literal("Msg"), b -> openDm(id, name)).bounds(x1 - 80, ry, 26, 18).build());
			Button call = Button.builder(Component.literal("Lig"), b -> startCall(id, false)).bounds(x1 - 53, ry, 26, 18).build();
			Button vid = Button.builder(Component.literal("Vid"), b -> startCall(id, true)).bounds(x1 - 26, ry, 26, 18).build();
			call.active = on;
			vid.active = on;
			addRenderableWidget(call);
			addRenderableWidget(vid);
		}
		if (contacts.size() == 0) label("Ninguem por aqui ainda", x0, y0 + 4, DIM);
		pager(contacts.size(), perPage);
	}

	private void openDm(String other, String name) {
		convId = CelularCraft.dmId(ClientState.me(), other);
		convTitle = name;
		go(Page.CHAT);
	}

	private void startCall(String id, boolean video) {
		JsonObject o = new JsonObject();
		o.addProperty("to", id);
		o.addProperty("v", video);
		send("call", o);
	}

	// ------------------------------------------------------------------ CONVERSAS
	private void convsPage() {
		title("Conversas");
		JsonArray convs = arr("convs");
		int rowH = 24;
		int perPage = Math.max(1, (y1 - y0 - 18) / rowH);
		clampPage(convs.size(), perPage);
		int w = x1 - x0;
		for (int i = listPage * perPage; i < Math.min(convs.size(), (listPage + 1) * perPage); i++) {
			JsonObject c = convs.get(i).getAsJsonObject();
			String id = c.get("id").getAsString();
			String name = c.get("name").getAsString();
			boolean group = c.get("group").getAsBoolean();
			int ry = y0 + (i - listPage * perPage) * rowH;
			int un = ClientState.unread(c);
			String text = (un > 0 ? "(" + un + ") " : "") + (group ? "[G] " : "") + font.plainSubstrByWidth(name, w - 40);
			addRenderableWidget(Button.builder(Component.literal(text), b -> {
				convId = id;
				convTitle = name;
				go(Page.CHAT);
			}).bounds(x0, ry, w, 20).build());
		}
		if (convs.size() == 0) label("Nenhuma conversa", x0, y0 + 4, DIM);
		pager(convs.size(), perPage);
	}

	// ------------------------------------------------------------------ GRUPO
	private void groupPage() {
		title("Novo grupo");
		int w = x1 - x0;
		EditBox nameBox = new EditBox(font, x0, y0, w, 14, Component.literal("Nome"));
		nameBox.setMaxLength(24);
		nameBox.setHint(Component.literal("Nome do grupo"));
		nameBox.setValue(groupName);
		nameBox.setResponder(s -> groupName = s);
		addRenderableWidget(nameBox);

		JsonArray contacts = arr("contacts");
		int top = y0 + 20;
		int rowH = 18;
		int perPage = Math.max(1, (y1 - top - 18 - 22) / rowH);
		clampPage(contacts.size(), perPage);
		for (int i = listPage * perPage; i < Math.min(contacts.size(), (listPage + 1) * perPage); i++) {
			JsonObject c = contacts.get(i).getAsJsonObject();
			String id = c.get("id").getAsString();
			String name = c.get("name").getAsString();
			int ry = top + (i - listPage * perPage) * rowH;
			String text = (picked.contains(id) ? "[x] " : "[ ] ") + font.plainSubstrByWidth(name, w - 30);
			addRenderableWidget(Button.builder(Component.literal(text), b -> {
				if (!picked.remove(id)) picked.add(id);
				rebuildWidgets();
			}).bounds(x0, ry, w, 16).build());
		}
		pager(contacts.size(), perPage);
		Button create = Button.builder(Component.literal("Criar grupo"), b -> {
			JsonObject o = new JsonObject();
			o.addProperty("n", groupName);
			JsonArray m = new JsonArray();
			for (String s : picked) m.add(s);
			o.add("m", m);
			send("grp", o);
			picked.clear();
			groupName = "";
			go(Page.CONVS);
		}).bounds(x0, y1 - 20, w, 18).build();
		create.active = !picked.isEmpty();
		addRenderableWidget(create);
	}

	// ------------------------------------------------------------------ CHAT
	private JsonObject findConv() {
		for (var e : arr("convs")) {
			JsonObject c = e.getAsJsonObject();
			if (c.get("id").getAsString().equals(convId)) return c;
		}
		return null;
	}

	private void chatPage() {
		int w = x1 - x0;
		String titleText = font.plainSubstrByWidth(convTitle, PW - 20 - 16 - 54);
		label(titleText, x0 + 18, py + 19, WHITE);
		boolean dm = convId.startsWith("dm:");
		if (dm) {
			String[] p = convId.split(":");
			String other = p[1].equals(ClientState.me()) ? p[2] : p[1];
			addRenderableWidget(Button.builder(Component.literal("Lig"), b -> startCall(other, false)).bounds(x1 - 50, py + 16, 24, 14).build());
			addRenderableWidget(Button.builder(Component.literal("Vid"), b -> startCall(other, true)).bounds(x1 - 25, py + 16, 24, 14).build());
		}

		JsonObject conv = findConv();
		JsonArray msgs = conv != null ? conv.getAsJsonArray("msgs") : new JsonArray();
		if (conv != null) ClientState.seen.put(convId, conv.get("n").getAsInt());
		boolean recording = convId.equals(str(ClientState.state, "recConv"));
		int bottom = y1 - 28;
		int top = y0 - 2;
		int maxW = w - 14;

		// rolagem
		scroll = Math.max(0, Math.min(scroll, Math.max(0, msgs.size() - 1)));
		addRenderableWidget(Button.builder(Component.literal("^"), b -> { scroll++; rebuildWidgets(); }).bounds(x1 - 12, top, 12, 12).build());
		addRenderableWidget(Button.builder(Component.literal("v"), b -> { scroll = Math.max(0, scroll - 1); rebuildWidgets(); }).bounds(x1 - 12, bottom - 12, 12, 12).build());

		int cy = bottom;
		for (int idx = msgs.size() - 1 - scroll; idx >= 0; idx--) {
			JsonObject m = msgs.get(idx).getAsJsonObject();
			boolean mine = m.get("fid").getAsString().equals(ClientState.me());
			String who = mine ? "Voce" : m.get("f").getAsString();
			int color = mine ? MINE : WHITE;
			int frames = m.get("a").getAsInt();
			if (frames > 0) {
				int h = 17;
				if (cy - h < top) break;
				cy -= h;
				String audioId = m.get("id").getAsString();
				String txt = font.plainSubstrByWidth(who, 40) + ": > audio " + fmtSec(frames / 50);
				addRenderableWidget(Button.builder(Component.literal(txt), b -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", audioId);
					send("play", o);
				}).bounds(x0, cy, maxW, 14).build());
			} else {
				List<FormattedCharSequence> lines = font.split(Component.literal(who + ": " + m.get("t").getAsString()), maxW);
				int h = lines.size() * 10 + 3;
				if (cy - h < top) break;
				cy -= h;
				for (int i = 0; i < lines.size(); i++) labels.add(new Label(lines.get(i), x0, cy + i * 10, color));
			}
		}
		if (msgs.size() == 0) label("Sem mensagens ainda", x0, top + 4, DIM);

		if (recording) label("Gravando... toque em Parar", x0, y1 - 25, RED);

		EditBox box = new EditBox(font, x0, y1 - 14, w - 46, 14, Component.literal("Mensagem"));
		box.setMaxLength(120);
		box.setHint(Component.literal("Mensagem"));
		box.setValue(draft);
		box.setResponder(s -> draft = s);
		addRenderableWidget(box);
		setInitialFocus(box);
		addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			String t = draft.trim();
			if (t.isEmpty()) return;
			JsonObject o = new JsonObject();
			o.addProperty("c", convId);
			o.addProperty("t", t);
			send("msg", o);
			draft = "";
			box.setValue("");
			scroll = 0;
		}).bounds(x0 + w - 44, y1 - 14, 16, 14).build());
		addRenderableWidget(Button.builder(Component.literal(recording ? "Parar" : "Mic"), b -> {
			if (recording) {
				send("recstop", null);
			} else {
				JsonObject o = new JsonObject();
				o.addProperty("c", convId);
				send("rec", o);
			}
		}).bounds(x0 + w - 27, y1 - 14, 27, 14).build());
	}

	// ------------------------------------------------------------------ CHAMADA
	private void callPage(JsonObject call) {
		if (call == null) return;
		partnerId = call.get("with").getAsString();
		String s = call.get("s").getAsString();
		boolean video = call.get("video").getAsBoolean();
		int w = x1 - x0;
		int by = y1 - 22;
		if (s.equals("in")) {
			addRenderableWidget(Button.builder(Component.literal("Atender"), b -> send("accept", null)).bounds(x0, by, w / 2 - 2, 20).build());
			addRenderableWidget(Button.builder(Component.literal("Recusar"), b -> send("end", null)).bounds(x0 + w / 2 + 2, by, w / 2 - 2, 20).build());
		} else if (s.equals("out")) {
			addRenderableWidget(Button.builder(Component.literal("Cancelar"), b -> send("end", null)).bounds(x0, by, w, 20).build());
		} else {
			boolean muted = call.get("mute").getAsBoolean();
			boolean cam = call.get("cam").getAsBoolean();
			int row2 = by - 22;
			if (video) {
				addRenderableWidget(Button.builder(Component.literal(muted ? "Mic: off" : "Mic: on"), b -> send("mute", null)).bounds(x0, row2, w / 2 - 2, 18).build());
				addRenderableWidget(Button.builder(Component.literal(cam ? "Cam: on" : "Cam: off"), b -> send("cam", null)).bounds(x0 + w / 2 + 2, row2, w / 2 - 2, 18).build());
			} else {
				addRenderableWidget(Button.builder(Component.literal(muted ? "Ativar microfone" : "Silenciar"), b -> send("mute", null)).bounds(x0, row2, w, 18).build());
			}
			addRenderableWidget(Button.builder(Component.literal("Desligar"), b -> send("end", null)).bounds(x0, by, w, 20).build());
		}
	}

	// ------------------------------------------------------------------ utilitarios de lista
	private void clampPage(int total, int perPage) {
		int pages = Math.max(1, (total + perPage - 1) / perPage);
		listPage = Math.max(0, Math.min(listPage, pages - 1));
	}

	private void pager(int total, int perPage) {
		int pages = Math.max(1, (total + perPage - 1) / perPage);
		if (pages <= 1) return;
		int y = page == Page.GROUP ? y1 - 40 : y1 - 16;
		int cx = (x0 + x1) / 2;
		addRenderableWidget(Button.builder(Component.literal("<"), b -> { listPage--; rebuildWidgets(); }).bounds(cx - 36, y, 16, 14).build());
		addRenderableWidget(Button.builder(Component.literal(">"), b -> { listPage++; rebuildWidgets(); }).bounds(cx + 20, y, 16, 14).build());
		labelCenter((listPage + 1) + "/" + pages, cx, y + 3, GRAY);
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsString() : "";
	}

	private static String fmtSec(int s) {
		return String.format("%d:%02d", s / 60, s % 60);
	}

	// ------------------------------------------------------------------ desenho
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// sem blur: o fundo escurecido e desenhado em render()
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, this.width, this.height, 0x78000000);
		g.fill(px - 4, py - 4, px + PW + 4, py + ph + 4, 0xFF1B1B1F);   // moldura
		g.fill(px, py, px + PW, py + ph, 0xFF0E1621);                   // tela
		g.fill(px, py, px + PW, py + 12, 0xFF16212E);                   // barra de status
		g.drawString(font, "CelularCraft", px + 5, py + 2, DIM);
		String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
		g.drawString(font, time, px + PW - 5 - font.width(time), py + 2, WHITE);
		g.fill(px + PW / 2 - 18, py + ph - 6, px + PW / 2 + 18, py + ph - 4, 0xFF5A6575); // barra inferior

		if (page == Page.CALL) drawCall(g);
		for (Label l : labels) g.drawString(font, l.text(), l.x(), l.y(), l.color());
		super.render(g, mouseX, mouseY, delta);
	}

	private void drawCall(GuiGraphics g) {
		JsonObject call = ClientState.call();
		if (call == null) return;
		String s = call.get("s").getAsString();
		boolean video = call.get("video").getAsBoolean();
		String name = call.get("name").getAsString();
		int cx = (x0 + x1) / 2;
		int w = x1 - x0;

		int dur = call.get("dur").getAsInt() + (int) ((System.currentTimeMillis() - ClientState.receivedAt) / 1000);
		String status = switch (s) {
			case "in" -> video ? "Videochamada recebida" : "Chamada recebida";
			case "out" -> "Chamando...";
			default -> fmtSec(dur);
		};
		g.drawString(font, name, cx - font.width(name) / 2, y0 - 12, WHITE);
		g.drawString(font, status, cx - font.width(status) / 2, y0, s.equals("active") ? GREEN : GRAY);

		boolean activeVideo = video && s.equals("active");
		if (activeVideo) {
			int fy = y0 + 14;
			int fh = Math.min(110, y1 - 22 - 22 - 4 - fy);
			g.fill(x0, fy, x1, fy + fh, 0xFF05080C);
			if (call.get("pcam").getAsBoolean()) {
				int size = Math.min(w - 8, fh - 8);
				drawFace(g, partnerId, cx - size / 2, fy + (fh - size) / 2, size);
			} else {
				String t = "Camera desligada";
				g.drawString(font, t, cx - font.width(t) / 2, fy + fh / 2 - 4, GRAY);
			}
			// sua camera (miniatura)
			int sw = 34;
			int sx = x1 - sw - 3, sy = fy + fh - sw - 3;
			g.fill(sx - 1, sy - 1, sx + sw + 1, sy + sw + 1, 0xFF3A4656);
			g.fill(sx, sy, sx + sw, sy + sw, 0xFF101820);
			if (call.get("cam").getAsBoolean()) drawFace(g, ClientState.me(), sx, sy, sw);
		} else {
			int size = 56;
			g.fill(cx - size / 2 - 2, y0 + 18, cx + size / 2 + 2, y0 + 18 + size + 4, 0xFF3A4656);
			drawFace(g, partnerId, cx - size / 2, y0 + 20, size);
		}
	}

	private void drawFace(GuiGraphics g, String uuid, int x, int y, int size) {
		try {
			var conn = Minecraft.getInstance().getConnection();
			if (conn == null) return;
			PlayerInfo info = conn.getPlayerInfo(UUID.fromString(uuid));
			if (info != null) PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
		} catch (Exception ignored) {
		}
	}
}
