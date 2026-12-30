package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Primitivas de desenho usadas pela interface do celular. */
public final class Draw {
	private Draw() {}

	private static final Map<String, Identifier> ICONS = new HashMap<>();
	private static final int[] AVATAR_COLORS = {0xFF3B82F6, 0xFF34C759, 0xFFFF9F0A, 0xFFAF52DE, 0xFFFF2D55, 0xFF14B8A6};

	/** Retangulo com cantos arredondados (raio 2). */
	public static void rrect(GuiGraphics g, int x, int y, int w, int h, int c) {
		if (w <= 4 || h <= 4) {
			g.fill(x, y, x + w, y + h, c);
			return;
		}
		g.fill(x + 2, y, x + w - 2, y + h, c);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c);
		g.fill(x, y + 2, x + w, y + h - 2, c);
	}

	public static void circle(GuiGraphics g, int cx, int cy, int r, int c) {
		for (int dy = -r; dy <= r; dy++) {
			int dx = (int) Math.round(Math.sqrt((r + 0.5) * (r + 0.5) - dy * dy));
			g.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, c);
		}
	}

	/** Icone 32x32 (texture branca ou escura) desenhado em size x size. */
	public static void icon(GuiGraphics g, String name, int x, int y, int size, boolean dark) {
		Identifier id = ICONS.computeIfAbsent(dark ? name + "_d" : name,
			n -> CelularCraft.id("textures/gui/icon/" + n + ".png"));
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, size, size, 32, 32, 32, 32);
	}

	/** Fundo do icone de aplicativo conforme o look de icones: round (padrao), circle, diamond ou glass. */
	public static void iconShape(GuiGraphics g, String shape, int x, int y, int s, int color) {
		switch (shape == null ? "round" : shape) {
			case "circle" -> circle(g, x + s / 2, y + s / 2, s / 2, color);
			case "diamond" -> {
				rrect(g, x + s / 6, y + s / 6, s * 2 / 3 + 1, s * 2 / 3 + 1, color);
				int h = s / 2;
				for (int i = 0; i <= h; i++) {
					int half = h - i;
					g.fill(x + s / 2 - half, y + i, x + s / 2 + half + 1, y + i + 1, color);
					g.fill(x + s / 2 - half, y + s - 1 - i, x + s / 2 + half + 1, y + s - i, color);
				}
			}
			case "glass" -> {
				rrect(g, x, y, s, s, withAlpha(color, Math.min(0xC8, color >>> 24)));
				g.fill(x + 3, y + 1, x + s - 3, y + 2, 0x66FFFFFF);
			}
			default -> rrect(g, x, y, s, s, color);
		}
	}

	public static int lighten(int c) {
		int a = c >>> 24;
		int r = Math.min(255, ((c >> 16) & 255) + 24);
		int g = Math.min(255, ((c >> 8) & 255) + 24);
		int b = Math.min(255, (c & 255) + 24);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	public static int withAlpha(int c, int a) {
		return (a << 24) | (c & 0xFFFFFF);
	}

	/** Desenha a skin do jogador (rosto); retorna false se ele nao esta no mesmo mundo/servidor visivel. */
	public static boolean face(GuiGraphics g, String uuid, int x, int y, int size) {
		try {
			var conn = Minecraft.getInstance().getConnection();
			if (conn == null) return false;
			PlayerInfo info;
			try {
				info = conn.getPlayerInfo(UUID.fromString(uuid));
			} catch (IllegalArgumentException e) {
				info = conn.getPlayerInfo(uuid); // modo local: o id e o nome
			}
			if (info == null) return false;
			PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	private static boolean isMe(String uuid) {
		var pl = Minecraft.getInstance().player;
		return pl != null && (uuid.equals(pl.getUUID().toString()) || uuid.equals(pl.getName().getString()));
	}

	/** Avatar redondo: rosto da skin quando disponivel, senao inicial colorida. */
	public static void avatar(GuiGraphics g, net.minecraft.client.gui.Font font, String uuid, String name, int cx, int cy, int r, int ring) {
		circle(g, cx, cy, r, ring);
		if (r >= 6 && uuid != null && !uuid.isEmpty() && CustomImages.hasProfile() && isMe(uuid)) {
			int d = 2 * r - 2;
			final int ver = CustomImages.profileVersion();
			// textura na resolucao REAL da tela (d x escala da interface): cada pixel da tela recebe um pixel da foto, sem ampliar
			// uma miniatura minuscula (o que deixava a foto borrada/serrilhada)
			var win = Minecraft.getInstance().getWindow();
			final int dd = Math.min(512, d * ImageFit.deviceScale(win.getWidth(), win.getGuiScaledWidth()));
			PixTextures.Tex tex = PixTextures.get("cpfp:" + ver, dd, dd, p -> {
				Pix c = CustomImages.profileCircle(dd);
				if (c != null) System.arraycopy(c.px, 0, p.px, 0, dd * dd);
			});
			if (tex != null) {
				PixTextures.draw(g, tex, cx - d / 2, cy - d / 2, d, d);
				return;
			}
		}
		int size = (int) (r * 1.38);
		if (uuid != null && !uuid.isEmpty() && face(g, uuid, cx - size / 2, cy - size / 2, size)) return;
		int col = AVATAR_COLORS[Math.abs(name.hashCode()) % AVATAR_COLORS.length];
		circle(g, cx, cy, r - 1, col);
		String ini = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
		g.drawString(font, ini, cx - font.width(ini) / 2, cy - 4, 0xFFFFFFFF, false);
	}
}
