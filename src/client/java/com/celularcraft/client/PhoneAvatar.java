package com.celularcraft.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "Camera frontal" da videochamada: desenha o PERSONAGEM do outro jogador de frente (como o boneco do inventario), com o braco
 * esquerdo levantado segurando um celular. Quem esta com a camera ligada continua em primeira pessoa: este desenho e feito no
 * cliente de QUEM ASSISTE, a partir do proprio jogador (se ele esta no mundo carregado) ou de um boneco com a skin dele
 * (lida da lista de jogadores do servidor). Nenhuma imagem do mundo e enviada.
 *
 * Limites: sem armadura/itens quando o boneco e criado localmente; o celular e uma ilustracao 2D posicionada por constantes
 * ({@link #HAND_DX}, {@link #HAND_DY}) calculadas, nao calibradas no jogo.
 */
public final class PhoneAvatar {
	private PhoneAvatar() {}

	/** Posicao da mao/celular em relacao ao centro do boneco, em "blocos" (multiplicados pela escala): + = para a direita de quem ve. */
	static final float HAND_DX = 0.21f, HAND_DY = -0.30f, PHONE_W = 0.15f, PHONE_H = 0.27f;

	private static final Map<UUID, RemotePlayer> FAKES = new HashMap<>();
	private static ClientLevel fakesLevel;

	/**
	 * Boneco para desenhar: o jogador real se ele esta carregado no mundo, senao um boneco local com a skin da lista de jogadores.
	 * `key` e o UUID (servidor com o mod) ou o NOME do jogador (modo sem plugin, onde so se conhece o nome).
	 */
	static LivingEntity entityFor(Minecraft mc, String key, String name) {
		if (mc.level == null || key == null) return null;
		UUID id;
		GameProfile profile = null;
		try {
			id = UUID.fromString(key);
		} catch (IllegalArgumentException e) {
			if (!key.matches("[A-Za-z0-9_.]{1,17}")) return null;
			if (mc.player != null && mc.player.getName().getString().equals(key)) return mc.player;
			for (Player p : mc.level.players()) if (!p.isRemoved() && p.getName().getString().equals(key)) return p;
			var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(key);
			if (info == null) return null;
			profile = info.getProfile();
			id = UUID.nameUUIDFromBytes(("n:" + key).getBytes(java.nio.charset.StandardCharsets.UTF_8));
		}
		if (mc.player != null && id.equals(mc.player.getUUID())) return mc.player;
		Player real = mc.level.getPlayerByUUID(id);
		if (real != null && !real.isRemoved()) return real;
		if (fakesLevel != mc.level) {
			FAKES.clear();
			fakesLevel = mc.level;
		}
		RemotePlayer fake = FAKES.get(id);
		if (fake == null) {
			if (FAKES.size() >= 4) FAKES.clear();
			if (profile == null) profile = new GameProfile(id, name == null || name.isEmpty() ? "?" : name);
			fake = new RemotePlayer(mc.level, profile);
			FAKES.put(id, fake);
		}
		return fake;
	}

	/**
	 * Desenha o boneco dentro do retangulo (x0,y0)-(x1,y1).
	 * @param phone desenha tambem o celular na mao.
	 * @return false se nao foi possivel (sem mundo / uuid invalido / erro): quem chama mostra o avatar plano.
	 */
	public static boolean draw(GuiGraphics g, String uuid, String name, int x0, int y0, int x1, int y1, boolean phone, int mouseX, int mouseY) {
		return draw(g, uuid, name, x0, y0, x1, y1, phone, mouseX, mouseY, false);
	}

	/**
	 * @param back true = 2a pessoa: o personagem visto de COSTAS (sem o celular 2D; o braco levantado aparece de lado). Quem assiste
	 *             escolhe; a camera de quem esta sendo mostrado nao muda.
	 */
	public static boolean draw(GuiGraphics g, String uuid, String name, int x0, int y0, int x1, int y1, boolean phone, int mouseX, int mouseY, boolean back) {
		try {
			Minecraft mc = Minecraft.getInstance();
			LivingEntity e = entityFor(mc, uuid, name);
			if (e == null) return false;
			int w = x1 - x0, h = y1 - y0;
			int scale = Math.max(8, Math.min(Math.round(h * 0.80f / 1.8f), Math.round(w * 0.80f / 0.9f)));
			ArmPoseHook.force(e.getId(), back);
			// de costas a cabeca olharia para o lado oposto ao mouse: espelha o mouse para ela seguir o cursor
			int mx = back ? x0 + x1 - mouseX : mouseX;
			InventoryScreen.renderEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, scale, 0.0625f, mx, mouseY, e);
			if (phone && !back) drawPhone(g, (x0 + x1) / 2f + HAND_DX * scale, (y0 + y1) / 2f + HAND_DY * scale, scale);
			return true;
		} catch (Throwable t) {
			if (!warned) {
				warned = true;
				com.celularcraft.CelularCraft.LOGGER.warn("Avatar da videochamada indisponivel (aviso unico)", t);
			}
			return false;
		}
	}

	private static boolean warned;

	/** Celular 2D (corpo escuro, tela, camera) na mao do boneco. */
	private static void drawPhone(GuiGraphics g, float cx, float cy, int scale) {
		int w = Math.max(5, Math.round(PHONE_W * scale)), h = Math.max(8, Math.round(PHONE_H * scale));
		int x = Math.round(cx - w / 2f), y = Math.round(cy - h / 2f);
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF0B0C10);           // corpo
		g.fill(x, y, x + w, y + h, 0xFF1A2233);                            // tela
		g.fill(x + 1, y + 1, x + w - 1, y + 1 + Math.max(1, h / 5), 0xFF3B82F6);   // faixa do app
		g.fill(x + w / 2 - 1, y + 1 + h / 2, x + w / 2 + 1, y + 3 + h / 2, 0xFFFFFFFF);
	}

	public static void reset() {
		FAKES.clear();
		fakesLevel = null;
	}
}
