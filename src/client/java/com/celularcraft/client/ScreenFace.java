package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Look;

import java.util.ArrayList;
import java.util.List;

/**
 * Tela do celular 3D desenhada em CPU (96x171 pixels) a partir de dados REAIS do estado do jogador (conversas, contatos,
 * contagem de fotos, ajustes...): mostra o ultimo aplicativo aberto, em modo ativo ou em repouso (mais escura). Codigo
 * puro; {@link ScreenTexture} so envia o resultado a GPU quando algo muda.
 */
public final class ScreenFace {
	private ScreenFace() {}

	public static final int W = 96, H = 171;
	private static final int BAR = 12;

	public record App(String icon, int color, int badge) {}

	/** Linha de lista/conversa. kind: 0 normal, 1 minha mensagem, 2 mensagem recebida, 3 cabecalho. */
	public record Row(String title, String sub, int badge, int color, int kind, String sticker) {
		public static Row of(String title, String sub, int badge, int color) {
			return new Row(title, sub, badge, color, 0, "");
		}
	}

	/** Dados de uma tela. Todos os campos tem padrao seguro. */
	public static final class Model {
		/** HOME, LIST, CHAT, CAMERA, GALLERY, PROFILE, CALL, TOGGLES, TEXT. */
		public String kind = "HOME";
		/** Identifica a pagina (muda => animacao de abertura). */
		public String key = "HOME";
		public String title = "";
		public String clock = "00:00";
		public String dateLine = "";
		public int bg = 0xFF14151A, surface = 0xFF1F2128, surface2 = 0xFF2A2D36, text = 0xFFF2F3F5, sub = 0xFF8E93A0, accent = 0xFF0A84FF;
		public int wall1 = 0xFF2A8A93, wall2 = 0xFF0A1A2F;
		public Look wallpaperLook;
		/** Papel de parede escolhido pelo jogador (W x H, ja cortado); tem prioridade sobre o look e o degrade. */
		public Pix wallpaperPix;
		/** Foto de perfil escolhida pelo jogador, circular (31 x 31), usada na pagina de perfil. */
		public Pix avatarPix;
		/** Aviso de mensagem nova (remetente / previa) no topo da tela; vazio = sem aviso. */
		public String noticeTitle = "", noticeBody = "";
		public Look effectLook;
		public String iconShape = "round";
		public String banner = "";
		public boolean dnd, local;
		public int unread;
		public String icon = "";
		public List<App> apps = new ArrayList<>();
		public List<Row> rows = new ArrayList<>();
		public List<String> lines = new ArrayList<>();
		public String empty = "";
		public int count;
		public int accentTint = 0;
	}

	private static boolean dark(int c) {
		return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10 < 128;
	}

	/** Desenha a tela inteira (modo ativo, sem escurecer; quem chama aplica brilho/animacao). */
	public static void render(Pix p, Model m, long tMs) {
		boolean wall = m.kind.equals("HOME") || m.kind.equals("CALL") || m.kind.equals("CAMERA");
		if (m.kind.equals("HOME")) {
			if (m.wallpaperPix != null && m.wallpaperPix.w == W && m.wallpaperPix.h == H) System.arraycopy(m.wallpaperPix.px, 0, p.px, 0, W * H);
			else if (m.wallpaperLook != null) LookArt.wallpaper(p, m.wallpaperLook, 0, 0, W, H);
			else p.gradient(0, 0, W, H, m.wall1, m.wall2);
		} else if (m.kind.equals("CALL")) p.gradient(0, 0, W, H, 0xFF1F2A33, 0xFF080C10);
		else if (m.kind.equals("CAMERA")) p.gradient(0, 0, W, H, 0xFF161B22, 0xFF06080B);
		else p.clear(m.bg);
		int fg = wall || dark(m.bg) ? 0xFFFFFFFF : m.text;
		switch (m.kind) {
			case "HOME" -> home(p, m);
			case "CHAT" -> chat(p, m);
			case "CAMERA" -> camera(p, m);
			case "GALLERY" -> gallery(p, m);
			case "PROFILE" -> profile(p, m);
			case "CALL" -> call(p, m);
			case "TOGGLES" -> toggles(p, m);
			case "TEXT" -> text(p, m);
			default -> list(p, m);
		}
		if (m.kind.equals("HOME") && m.effectLook != null) LookArt.effect(p, m.effectLook, 0, BAR, W, H - BAR, tMs);
		notice(p, m);
		statusBar(p, m, fg);
		// barra "inicio" embaixo
		p.rrect(W / 2 - 12, H - 5, 24, 2, 1, Pix.withAlpha(fg, 0x99));
	}

	private static void statusBar(Pix p, Model m, int fg) {
		p.text(m.clock, 4, 1, fg);
		if (m.local) p.text("LOCAL", 36, 1, fg);
		int x = W - 6;
		if (m.dnd) {
			p.circle(x - 3, 5, 3, Pix.withAlpha(fg, 0xAA));
			p.rect(x - 5, 5, 5, 1, 0xFF000000);
			x -= 10;
		}
		if (m.unread > 0) {
			p.circle(x - 3, 5, 4, 0xFFFF453A);
			p.textC(m.unread > 9 ? "+" : String.valueOf(m.unread), x - 3, 1, 0xFFFFFFFF);
		}
	}

	private static void header(Pix p, Model m) {
		p.text(Pix.clip(m.title, W - 12), 5, BAR + 3, m.text);
		p.rect(5, BAR + 14, W - 10, 1, Pix.withAlpha(m.sub, 0x55));
	}

	// ------------------------------------------------------------------ inicio
	private static void home(Pix p, Model m) {
		p.rrect(5, BAR + 2, W - 10, 24, 4, 0x66000000);
		p.text(Pix.clip(m.dateLine, W - 20), 10, BAR + 5, 0xFFFFC9C9);
		p.text(Pix.clip(m.banner.isEmpty() ? m.title : m.banner, W - 20), 10, BAR + 14, 0xFFDDDDDD);
		int cols = 3, s = 20, gapX = (W - 10 - cols * s) / (cols - 1), top = BAR + 34;
		int n = m.apps.size();
		for (int i = 0; i < n; i++) {
			App a = m.apps.get(i);
			int x = 5 + (i % cols) * (s + gapX), y = top + (i / cols) * (s + 12);
			if (y + s > H - 34) break;
			LookArt.iconShape(p, m.iconShape, x, y, s, a.color());
			LookArt.glyph(p, a.icon(), x + 3, y + 3, s - 6, 0xFFFFFFFF);
			if (a.badge() > 0) {
				p.circle(x + s - 1, y + 1, 4, 0xFFFF453A);
				p.textC(a.badge() > 9 ? "+" : String.valueOf(a.badge()), x + s - 1, y - 3, 0xFFFFFFFF);
			}
		}
		// dock: os ultimos icones da lista (mensagens, camera, galeria...) ja ficam na grade; aqui so o "pill" do ultimo app
		if (!m.icon.isEmpty()) {
			p.rrect(8, H - 28, W - 16, 17, 5, 0x77000000);
			LookArt.glyph(p, m.icon, 12, H - 26, 13, 0xFFFFFFFF);
			p.text(Pix.clip("Voltar: " + m.title, W - 40), 28, H - 23, 0xFFFFFFFF);
		}
	}

	// ------------------------------------------------------------------ listas
	private static void list(Pix p, Model m) {
		header(p, m);
		int y = BAR + 18;
		if (m.rows.isEmpty()) {
			p.text(Pix.clip(m.empty.isEmpty() ? "Nada por aqui" : m.empty, W - 12), 6, y + 4, m.sub);
			return;
		}
		int rowH = 21;
		for (Row r : m.rows) {
			if (y + rowH > H - 10) break;
			if (r.kind() == 3) {
				p.text(Pix.clip(r.title(), W - 12), 6, y + 3, m.sub);
				y += 12;
				continue;
			}
			p.rrect(4, y, W - 8, rowH - 2, 4, m.surface);
			p.circle(14, y + 9, 7, r.color());
			String ini = r.title().isEmpty() ? "?" : r.title().substring(0, 1).toUpperCase();
			p.textC(ini, 14, y + 5, 0xFFFFFFFF);
			p.text(Pix.clip(r.title(), 56), 25, y + 2, m.text);
			p.text(Pix.clip(r.sub(), 56), 25, y + 11, m.sub);
			if (r.badge() > 0) {
				p.circle(W - 11, y + 9, 5, m.accent);
				p.textC(r.badge() > 9 ? "+" : String.valueOf(r.badge()), W - 11, y + 5, 0xFFFFFFFF);
			}
			y += rowH;
		}
	}

	// ------------------------------------------------------------------ conversa
	private static void chat(Pix p, Model m) {
		header(p, m);
		int bottom = H - 22;
		p.rrect(4, H - 20, W - 8, 11, 5, m.surface2);
		p.text(Pix.clip("Mensagem", W - 24), 9, H - 19, m.sub);
		// monta de baixo para cima as ultimas mensagens que cabem
		int y = bottom;
		for (int i = m.rows.size() - 1; i >= 0 && y > BAR + 18; i--) {
			Row r = m.rows.get(i);
			boolean mine = r.kind() == 1;
			if (!r.sticker().isEmpty()) {
				Look st = PhoneLooks.get(r.sticker());
				y -= 24;
				if (st != null) LookArt.sticker(p, st, mine ? W - 18 : 18, y + 11, 10);
				continue;
			}
			List<String> ls = wrap(r.title(), 11, 2);
			int bh = ls.size() * 10 + 4, bw = 0;
			for (String l : ls) bw = Math.max(bw, Pix.textWidth(l));
			bw += 8;
			y -= bh + 3;
			if (y < BAR + 16) break;
			int x = mine ? W - 5 - bw : 5;
			p.rrect(x, y, bw, bh, 4, mine ? m.accent : m.surface2);
			for (int k = 0; k < ls.size(); k++) p.text(ls.get(k), x + 4, y + 3 + k * 10, mine ? 0xFFFFFFFF : m.text);
		}
		if (m.rows.isEmpty()) p.text(Pix.clip(m.empty.isEmpty() ? "Sem mensagens" : m.empty, W - 12), 6, BAR + 24, m.sub);
	}

	static List<String> wrap(String s, int width, int maxLines) {
		List<String> out = new ArrayList<>();
		String[] words = s.split(" ");
		StringBuilder cur = new StringBuilder();
		for (String w : words) {
			while (w.length() > width) {
				if (cur.length() > 0) {
					out.add(cur.toString());
					cur.setLength(0);
					if (out.size() >= maxLines) return finish(out, maxLines);
				}
				out.add(w.substring(0, width));
				w = w.substring(width);
				if (out.size() >= maxLines) return finish(out, maxLines);
			}
			if (cur.length() + w.length() + (cur.length() > 0 ? 1 : 0) > width) {
				out.add(cur.toString());
				cur.setLength(0);
				if (out.size() >= maxLines) return finish(out, maxLines);
			}
			if (cur.length() > 0) cur.append(' ');
			cur.append(w);
		}
		if (cur.length() > 0) out.add(cur.toString());
		return finish(out, maxLines);
	}

	private static List<String> finish(List<String> out, int maxLines) {
		if (out.isEmpty()) out.add("");
		return out.size() > maxLines ? new ArrayList<>(out.subList(0, maxLines)) : out;
	}

	// ------------------------------------------------------------------ camera / galeria
	private static void camera(Pix p, Model m) {
		int x0 = 8, y0 = BAR + 6, x1 = W - 8, y1 = H - 44, c = 0xCCFFFFFF;
		for (int k = 0; k < 8; k++) {   // cantos do visor
			p.rect(x0, y0 + k, 1, 1, c);
			p.rect(x0 + k, y0, 1, 1, c);
			p.rect(x1 - 1, y0 + k, 1, 1, c);
			p.rect(x1 - 1 - k, y0, 1, 1, c);
			p.rect(x0, y1 - 1 - k, 1, 1, c);
			p.rect(x0 + k, y1 - 1, 1, 1, c);
			p.rect(x1 - 1, y1 - 1 - k, 1, 1, c);
			p.rect(x1 - 1 - k, y1 - 1, 1, 1, c);
		}
		p.rect((x0 + x1) / 2, (y0 + y1) / 2 - 3, 1, 7, 0x66FFFFFF);
		p.rect((x0 + x1) / 2 - 3, (y0 + y1) / 2, 7, 1, 0x66FFFFFF);
		p.textC("CAMERA", W / 2, y1 + 4, 0xFFFFFFFF);
		p.circle(W / 2, H - 22, 9, 0xFFFFFFFF);
		p.circle(W / 2, H - 22, 7, 0xFF161B22);
		p.circle(W / 2, H - 22, 6, 0xFFFFFFFF);
		p.textC(m.count + " fotos", W / 2, H - 12, 0xFFB8C0CC);
	}

	private static void gallery(Pix p, Model m) {
		header(p, m);
		int y = BAR + 18;
		if (m.count == 0) {
			p.text(Pix.clip(m.empty.isEmpty() ? "Nenhuma foto ainda" : m.empty, W - 12), 6, y + 4, m.sub);
			return;
		}
		int tile = 27, gap = 3, cols = 3;
		int shown = Math.min(m.count, 12);
		for (int i = 0; i < shown; i++) {
			int x = 5 + (i % cols) * (tile + gap), yy = y + (i / cols) * (tile + gap);
			if (yy + tile > H - 20) break;
			p.rrect(x, yy, tile, tile, 3, m.surface2);
			LookArt.glyph(p, "image", x + 7, yy + 7, 13, m.sub);
		}
		p.text(m.count + (m.count == 1 ? " foto" : " fotos"), 6, H - 17, m.sub);
	}

	private static void profile(Pix p, Model m) {
		header(p, m);
		int cy = BAR + 38;
		p.circle(W / 2, cy, 15, m.accent);
		if (m.avatarPix != null) {
			Pix a = m.avatarPix;
			for (int yy = 0; yy < a.h; yy++) for (int xx = 0; xx < a.w; xx++) {
				int tx = W / 2 - a.w / 2 + xx, ty = cy - a.h / 2 + yy;
				if (tx >= 0 && tx < W && ty >= 0 && ty < H) p.px[ty * W + tx] = Pix.over(p.px[ty * W + tx], a.px[yy * a.w + xx]);
			}
		} else p.textC(m.lines.isEmpty() || m.lines.get(0).isEmpty() ? "?" : m.lines.get(0).substring(0, 1).toUpperCase(), W / 2, cy - 4, 0xFFFFFFFF);
		int y = cy + 22;
		for (int i = 0; i < m.lines.size() && y < H - 12; i++) {
			p.textC(Pix.clip(m.lines.get(i), W - 10), W / 2, y, i == 0 ? m.text : m.sub);
			y += 11;
		}
	}

	/**
	 * Tela de chamada. lines: 0 nome, 1 estado ("Chamada recebida", "Chamando...", "Em chamada"), 2 cronometro ("" se nao ha),
	 * 3 aviso extra ("Microfone mudo", "Camera ligada"... ou ""), 4 texto do botao verde ("[Y] Atender" ou "" se nao ha),
	 * 5 texto do botao vermelho ("[U] Desligar", "[U] Recusar"...).
	 */
	private static void call(Pix p, Model m) {
		String name = m.lines.size() > 0 ? m.lines.get(0) : "";
		p.circle(W / 2, 44, 16, m.accent);
		p.textC(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), W / 2, 40, 0xFFFFFFFF);
		p.textC(Pix.clip(name, W - 8), W / 2, 66, 0xFFFFFFFF);
		p.textC(Pix.clip(m.lines.size() > 1 ? m.lines.get(1) : "", W - 8), W / 2, 78, 0xFFB8C0CC);
		String timer = m.lines.size() > 2 ? m.lines.get(2) : "";
		if (!timer.isEmpty()) p.textC(timer, W / 2, 90, 0xFFFFFFFF);
		String extra = m.lines.size() > 3 ? m.lines.get(3) : "";
		if (!extra.isEmpty()) p.textC(Pix.clip(extra, W - 8), W / 2, 102, 0xFFFFB020);
		String yes = m.lines.size() > 4 ? m.lines.get(4) : "", no = m.lines.size() > 5 ? m.lines.get(5) : "";
		int y = H - 20 - (yes.isEmpty() ? 0 : 16) - (no.isEmpty() ? 0 : 16);
		if (!yes.isEmpty()) {
			p.rrect(6, y, W - 12, 13, 6, 0xFF34C759);
			p.textC(Pix.clip(yes, W - 16), W / 2, y + 3, 0xFFFFFFFF);
			y += 16;
		}
		if (!no.isEmpty()) {
			p.rrect(6, y, W - 12, 13, 6, 0xFFFF453A);
			p.textC(Pix.clip(no, W - 16), W / 2, y + 3, 0xFFFFFFFF);
		}
	}

	/** Faixa de mensagem nova no topo da tela (abaixo da barra de estado). */
	private static void notice(Pix p, Model m) {
		if (m.noticeTitle.isEmpty()) return;
		int y = BAR + 2;
		p.rrect(3, y, W - 6, 23, 5, 0xF0202630);
		p.rrect(3, y, 2, 23, 1, 0xFF0A84FF);
		p.text(Pix.clip(m.noticeTitle, W - 16), 8, y + 3, 0xFFFFFFFF);
		p.text(Pix.clip(m.noticeBody, W - 16), 8, y + 13, 0xFFB8C0CC);
	}

	private static void toggles(Pix p, Model m) {
		header(p, m);
		int y = BAR + 19;
		for (Row r : m.rows) {
			if (y + 17 > H - 10) break;
			p.rrect(4, y, W - 8, 15, 4, m.surface);
			p.text(Pix.clip(r.title(), W - 40), 8, y + 3, m.text);
			boolean on = r.badge() != 0;
			p.rrect(W - 26, y + 3, 18, 9, 4, on ? m.accent : m.surface2);
			p.circle(on ? W - 12 : W - 21, y + 7, 3, 0xFFFFFFFF);
			y += 17;
		}
	}

	private static void text(Pix p, Model m) {
		header(p, m);
		int y = BAR + 20;
		for (String l : m.lines) {
			if (y > H - 14) break;
			p.text(Pix.clip(l, W - 10), 5, y, m.text);
			y += 11;
		}
		if (m.lines.isEmpty() && !m.empty.isEmpty()) p.text(Pix.clip(m.empty, W - 10), 5, y, m.sub);
	}
}
