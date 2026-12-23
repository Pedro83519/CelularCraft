package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.Protocol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;

/**
 * Camera do celular: tira uma foto do mundo exatamente como o jogador o ve, sem a interface e sem o celular.
 * Fluxo: (temporizador) -> fecha a tela do celular, esconde a interface e aguarda 2 quadros do mundo ->
 * FrameGrab (captura valida para qualquer tamanho de janela, ~400 px de largura, mais estreita se o PNG passar do limite) ->
 * salva na galeria do servidor atual. Interrompe (e restaura a interface) se outra tela abrir ou se o jogador sair.
 */
public final class PhoneCamera {
	private PhoneCamera() {}

	/** true enquanto a interface esta escondida para a foto (o celular 3D tambem some). */
	public static volatile boolean capturing = false;

	private enum Stage { IDLE, COUNTDOWN, HIDE, SHOOT, WAIT }

	/** Larguras tentadas, da maior para a menor, ate o PNG caber em {@link Protocol#MAX_PHOTO_BYTES}. */
	private static final int[] WIDTHS = {400, 320, 256, 192};
	private static Stage stage = Stage.IDLE;
	private static int countdown, waitTicks, frames;
	private static boolean reopen, prevHide, hidden;
	private static long flashAt;

	public static boolean busy() {
		return stage != Stage.IDLE;
	}

	/** Inicia uma foto. reopenPhone: volta a abrir o celular depois (usado quando a foto foi pedida pela tela). */
	public static void request(Minecraft mc, boolean reopenPhone, int timerSeconds) {
		if (stage != Stage.IDLE || mc.player == null || mc.level == null) return;
		CelularCraft.LOGGER.info("Foto: pedido (temporizador {} s, reabrir celular: {})", timerSeconds, reopenPhone);
		reopen = reopenPhone;
		if (mc.screen != null) mc.setScreen(null);
		if (timerSeconds > 0) {
			stage = Stage.COUNTDOWN;
			countdown = timerSeconds * 20;
		} else {
			beginHide(mc);
		}
	}

	private static void beginHide(Minecraft mc) {
		CelularCraft.LOGGER.info("Foto: escondendo a interface e aguardando quadros do mundo");
		prevHide = mc.options.hideGui;
		mc.options.hideGui = true;
		hidden = true;
		capturing = true;
		frames = 0;
		waitTicks = 0;
		stage = Stage.HIDE;
	}

	/** Contado a cada quadro de mundo desenhado (veja HeldPhoneRenderer). */
	public static void onWorldFrame() {
		if (stage == Stage.HIDE || stage == Stage.SHOOT) frames++;
	}

	public static void tick(Minecraft mc) {
		switch (stage) {
			case COUNTDOWN -> {
				if (mc.player == null || mc.level == null) {
					cancel(mc, null);
					return;
				}
				if (countdown % 20 == 0 && countdown > 0) {
					mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 1.2f));
				}
				if (--countdown <= 0) beginHide(mc);
			}
			case HIDE -> {
				if (mc.player == null || mc.screen != null) {
					cancel(mc, "Foto cancelada");
					return;
				}
				if (++waitTicks > 100) {
					cancel(mc, "Nao foi possivel capturar a imagem");
					return;
				}
				// 2 quadros de mundo sem interface; se o contador de quadros nao andar (evento de renderizacao indisponivel), basta esperar ~5 ticks
				if (frames >= 2 || waitTicks >= 5) shoot(mc);
			}
			case WAIT -> {
				if (++waitTicks > 400) cancel(mc, "A foto demorou demais e foi cancelada");
			}
			default -> { }
		}
	}

	private static void shoot(Minecraft mc) {
		stage = Stage.WAIT;
		waitTicks = 0;
		CelularCraft.LOGGER.info("Foto: capturando {}x{} (quadros {})", mc.getWindow().getWidth(), mc.getWindow().getHeight(), frames);
		FrameGrab.grab(mc, WIDTHS, Protocol.MAX_PHOTO_SIDE, Protocol.MAX_PHOTO_BYTES, (png, err) -> {
			if (err != null) {
				CelularCraft.LOGGER.error("Captura de foto falhou", err);
				if (stage == Stage.WAIT) cancel(mc, "Captura falhou: " + err.getClass().getSimpleName() + " (veja o log)");
				return;
			}
			onEncoded(mc, png);
		});
	}

	private static void onEncoded(Minecraft mc, byte[] data) {
		if (stage != Stage.WAIT) return;   // cancelada enquanto codificava
		CelularCraft.LOGGER.info("Foto: imagem codificada ({} bytes)", data == null ? -1 : data.length);
		if (data == null) {
			cancel(mc, "Nao foi possivel gerar a foto");
			return;
		}
		if (data.length > Protocol.MAX_PHOTO_BYTES) {
			cancel(mc, "A foto ficou grande demais para a galeria");
			return;
		}
		if (!Protocol.validPhoto(data)) {
			cancel(mc, "A imagem gerada e invalida");
			return;
		}
		String name;
		try {
			name = Gallery.store().save(data);
		} catch (IOException e) {
			CelularCraft.LOGGER.error("Erro ao salvar a foto", e);
			cancel(mc, "Nao foi possivel salvar a foto no disco");
			return;
		}
		if (name == null) {
			cancel(mc, "A imagem gerada e invalida");
			return;
		}
		CelularCraft.LOGGER.info("Foto: salva como {}", name);
		restore(mc);
		ScreenSnapshots.invalidatePhotoCount();
		Looks.record(LookState.Stat.PHOTOS);
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 2.0f));
		flashAt = System.currentTimeMillis();
		Toasts.push("Foto salva", "Veja na Galeria");
		boolean again = reopen;
		stage = Stage.IDLE;
		if (again && mc.screen == null) PhoneScreen.open(mc);
	}

	private static void restore(Minecraft mc) {
		if (hidden) mc.options.hideGui = prevHide;
		hidden = false;
		capturing = false;
	}

	public static void cancel(Minecraft mc, String why) {
		boolean was = stage != Stage.IDLE;
		restore(mc);
		stage = Stage.IDLE;
		if (was && why != null) Toasts.push("Camera", why);
	}

	public static void reset(Minecraft mc) {
		restore(mc);
		stage = Stage.IDLE;
	}

	/** Contagem regressiva e clarao do obturador (desenhados pelo HUD). */
	public static void drawOverlay(GuiGraphics g, Font font, int w, int h) {
		if (stage == Stage.COUNTDOWN) {
			String s = String.valueOf((countdown + 19) / 20);
			g.pose().pushMatrix();
			g.pose().translate(w / 2f, h / 2f - 20);
			g.pose().scale(4f, 4f);
			g.drawString(font, s, -font.width(s) / 2, -4, 0xFFFFFFFF, true);
			g.pose().popMatrix();
		}
		long age = System.currentTimeMillis() - flashAt;
		if (flashAt != 0 && age < 280) {
			int a = (int) (170 * (1f - age / 280f));
			g.fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
		}
	}
}
