package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Captura o mundo (a imagem do quadro principal, sem interface ainda) e devolve um PNG pequeno. Usado pela foto e pelo
 * modo Mundo da videochamada. Pontos que importam:
 * <ul>
 * <li>O {@code Screenshot.takeScreenshot(alvo, reducao, ...)} do Minecraft RECUSA reducoes que nao dividem o tamanho da
 * janela (a versao anterior calculava uma reducao qualquer e falhava em muitos tamanhos de janela). Aqui a reducao
 * pedida ao Minecraft e sempre um divisor exato ({@link ImageFit#captureDivisor}); se ainda assim ele recusar, tenta de
 * novo sem reducao; o ajuste fino ate a largura final e feito pelo mod (media de area).</li>
 * <li>A conversao e a codificacao PNG rodam fora da thread de renderizacao.</li>
 * <li>Tenta larguras decrescentes ate o PNG caber no limite de bytes.</li>
 * </ul>
 */
public final class FrameGrab {
	private FrameGrab() {}

	/** Chamado na thread principal: `png` ou, se falhou, `error` (com o nome da excecao para aparecer na tela e no log). */
	public interface Result {
		void done(byte[] png, Throwable error);
	}

	private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "celularcraft-capture");
		t.setDaemon(true);
		return t;
	});

	/**
	 * @param widths   larguras finais a tentar, da maior para a menor
	 * @param maxH     altura maxima da imagem final
	 * @param maxBytes tamanho maximo do PNG
	 */
	public static void grab(Minecraft mc, int[] widths, int maxH, int maxBytes, Result cb) {
		int w = Math.max(1, mc.getWindow().getWidth()), h = Math.max(1, mc.getWindow().getHeight());
		int d = ImageFit.captureDivisor(w, h, widths[0]);
		try {
			try {
				Screenshot.takeScreenshot(mc.getMainRenderTarget(), d, image -> process(mc, image, widths, maxH, maxBytes, cb));
			} catch (IllegalArgumentException e) {
				if (d == 1) throw e;
				CelularCraft.LOGGER.warn("Screenshot recusou a reducao {} para {}x{}; tentando sem reducao", d, w, h, e);
				Screenshot.takeScreenshot(mc.getMainRenderTarget(), 1, image -> process(mc, image, widths, maxH, maxBytes, cb));
			}
		} catch (Throwable t) {
			cb.done(null, t);
		}
	}

	private static void process(Minecraft mc, NativeImage image, int[] widths, int maxH, int maxBytes, Result cb) {
		try {
			ENCODER.execute(() -> {
				byte[] png = null;
				Throwable err = null;
				try {
					int w = image.getWidth(), h = image.getHeight();
					int[] px = new int[w * h];
					for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = image.getPixel(x, y);
					byte[] last = null;
					for (int tw : widths) {
						ImageFit.Img s = ImageFit.shrink(px, w, h, tw, maxH);
						NativeImage out = new NativeImage(s.w(), s.h(), false);
						try {
							for (int y = 0; y < s.h(); y++) for (int x = 0; x < s.w(); x++) out.setPixel(x, y, s.argb()[y * s.w() + x]);
							last = PhoneVideo.encodePng(out);
						} finally {
							out.close();
						}
						if (last.length <= maxBytes) break;
					}
					png = last;
					if (png != null && png.length > maxBytes) err = new IllegalStateException("imagem acima do limite de " + maxBytes + " bytes");
				} catch (Throwable e) {
					err = e;
				} finally {
					image.close();
				}
				final byte[] fp = err == null ? png : null;
				final Throwable fe = err;
				mc.execute(() -> cb.done(fp, fe));
			});
		} catch (RuntimeException e) {
			image.close();
			mc.execute(() -> cb.done(null, e));
		}
	}
}
