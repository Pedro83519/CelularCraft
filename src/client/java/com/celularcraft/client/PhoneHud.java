package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Celular "na mao": enquanto estiver sacado, a tela dele e desenhada no canto inferior esquerdo e o jogador
 * continua andando, correndo e olhando ao redor. O mesmo objeto vira a tela interativa quando o jogador a abre.
 */
public final class PhoneHud {
	private PhoneHud() {}

	private static PhoneScreen screen;

	public static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, CelularCraft.id("phone_hud"), PhoneHud::render);
	}

	public static PhoneScreen instance() {
		if (screen == null) screen = new PhoneScreen();
		return screen;
	}

	public static void reset() {
		screen = null;
		out = false;
	}

	/** Reconstroi o HUD quando chega um novo estado. */
	public static void refresh() {
		if (screen != null) screen.onState();
	}

	/** Celular "na mao" (visivel no HUD). Alterna com a tecla de guardar/mostrar. */
	public static boolean out = false;
	private static float progress = 0f;   // 0 = guardado, 1 = na mao
	private static long lastNs = 0;

	/** O celular 3D esta valendo (ligado nas configuracoes e sem erro de renderizacao)? */
	public static boolean hand3dActive() {
		return ClientConfig.hand3d && !HeldPhoneRenderer.failed();
	}

	/** Pula a animacao (usado ao abrir a tela interativa). */
	public static void snap() {
		progress = 1f;
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		PhoneVideo.tick(mc);   // captura da camera: o mundo ja foi desenhado, a interface ainda nao
		long now = System.nanoTime();
		float dt = lastNs == 0 ? 0f : Math.min(0.1f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		float target = out ? 1f : 0f;
		float step = dt * 4f;   // ~0,25 s
		progress = progress < target ? Math.min(target, progress + step) : Math.max(target, progress - step);
		if (mc.player == null) return;
		int w = mc.getWindow().getGuiScaledWidth();
		int h = mc.getWindow().getGuiScaledHeight();
		if (!mc.options.hideGui) {
			PhoneCamera.drawOverlay(g, mc.font, w, h);
			if (mc.screen == null) Toasts.render(g, mc.font, w);
		}
		if (mc.screen != null || mc.options.hideGui || progress <= 0f) return;
		// celular 3D na mao ativo: ele e o unico celular (mensagens e chamadas aparecem na tela dele); o do canto so existe como reserva
		if (hand3dActive()) return;
		PhoneScreen s = instance();
		// 1.21.11: Screen.init(int, int) e final; `minecraft` e `font` ja vem do construtor. Na primeira chamada monta a
		// interface; nas seguintes (janela redimensionada) reposiciona/reconstroi os widgets.
		if (s.width != w || s.height != h) s.init(w, h);
		float inv = 1f - progress;
		s.renderHud(g, 1f - inv * inv * inv);
	}
}
