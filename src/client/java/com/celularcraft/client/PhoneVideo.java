package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.Protocol;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Video "camera do jogo" (modo Mundo): captura a imagem do mundo na SUA visao (sem HUD e sem o celular, sem trocar a camera),
 * reduz, envia como PNG pequeno e mostra os quadros do outro jogador. No modo padrao (avatar) nada e capturado. So funciona em servidores com o CelularCraft e enquanto a camera estiver ligada.
 */
public final class PhoneVideo {
	private PhoneVideo() {}

	private static final Identifier REMOTE = CelularCraft.id("remote_camera");
	private static final long CAPTURE_INTERVAL_MS = 250;   // ~4 quadros por segundo
	private static final int TARGET_WIDTH = 96;

	private static boolean hasTexture;
	private static int rw, rh;
	private static long lastFrameMs, lastCapture;
	private static volatile boolean pending;
	private static boolean failed;       // desistiu (varias falhas seguidas)
	private static String lastError;
	private static int failCount;
	private static long nextTryAt;
	private static final int[] WIDTHS = {128, 112, 96, 80, 64};

	/**
	 * NativeImage -> bytes PNG. O 1.21.11 nao tem mais NativeImage.asByteArray(); a API publica que sobrou para PNG e
	 * writeToFile(Path), entao o quadro (96 px, poucos KB) passa por um arquivo temporario que e apagado em seguida.
	 */
	static byte[] encodePng(NativeImage image) throws IOException {
		Path tmp = Files.createTempFile("celularcraft_frame", ".png");
		try {
			image.writeToFile(tmp);
			return Files.readAllBytes(tmp);
		} finally {
			try {
				Files.deleteIfExists(tmp);
			} catch (IOException ignored) {
			}
		}
	}

	/** A captura esta falhando agora? (a tela da chamada mostra {@link #error()}) */
	public static boolean failed() {
		return lastError != null;
	}

	/** Texto curto do ultimo erro de captura (nome da excecao), ou null. */
	public static String error() {
		return lastError;
	}

	public static int myView() {
		return CallView.effective(ClientConfig.callView, ServerSupport.status() == ServerSupport.Status.SUPPORTED && ServerSupport.hasFeature(Protocol.F_VIDEO));
	}

	public static int theirView(JsonObject c) {
		return CallView.theirs(c);
	}

	public static int nextView(int cur, boolean serverFrames) {
		return CallView.next(cur, serverFrames);
	}

	/**
	 * Estou ENVIANDO quadros do mundo? So quando o outro lado escolheu a 1a pessoa para me ver: nas vistas 2 e 3 nenhuma imagem
	 * e enviada (ele desenha o meu personagem) e eu continuo vendo o jogo normalmente. A minha camera do jogo nunca e trocada.
	 */
	public static boolean streaming() {
		JsonObject c = ClientState.call();
		return c != null && c.get("video").getAsBoolean() && "active".equals(c.get("s").getAsString())
			&& c.get("cam").getAsBoolean() && theirView(c) == 1 && !failed && ServerSupport.status() == ServerSupport.Status.SUPPORTED
			&& ServerSupport.hasFeature(Protocol.F_VIDEO);
	}

	private static long lastViewSent;

	/** Mantem o servidor sabendo qual vista eu escolhi (envia de novo se divergir; no maximo 1 vez por segundo). */
	private static void syncView(JsonObject c) {
		if (ServerSupport.status() != ServerSupport.Status.SUPPORTED) return;
		int want = myView();
		int has = c.has("pview") && c.get("pview").isJsonPrimitive() ? c.get("pview").getAsInt() : 3;
		long now = System.currentTimeMillis();
		if (want == has || now - lastViewSent < 1000) return;
		lastViewSent = now;
		PhoneScreen.send("pview", viewJson(want));
	}

	static JsonObject viewJson(int v) {
		JsonObject o = new JsonObject();
		o.addProperty("v", v);
		return o;
	}

	/**
	 * Este quadro sera capturado (modo Mundo, intervalo cumprido, sem captura em andamento)? O celular/braco da mao NAO sao
	 * desenhados no mundo nesse quadro, para o outro lado ver o mundo sem o celular na frente (o celular some por 1 quadro a
	 * cada ~250 ms; nos demais quadros aparece normalmente).
	 */
	public static boolean captureDue() {
		if (!streaming() || pending) return false;
		long now = System.currentTimeMillis();
		return now >= nextTryAt && now - lastCapture >= CAPTURE_INTERVAL_MS;
	}

	/** Chamado todo quadro, no inicio da renderizacao do HUD (o mundo ja esta desenhado, a interface ainda nao). */
	public static void tick(Minecraft mc) {
		JsonObject c = ClientState.call();
		boolean activeVideo = c != null && c.get("video").getAsBoolean() && "active".equals(c.get("s").getAsString());
		if (c != null && c.get("video").getAsBoolean()) syncView(c);
		if (!activeVideo) {
			clear();
			failed = false;
			lastError = null;
			failCount = 0;
			nextTryAt = 0;
			return;
		}
		if (!captureDue()) return;
		long now = System.currentTimeMillis();
		lastCapture = now;
		pending = true;
		FrameGrab.grab(mc, WIDTHS, Protocol.MAX_FRAME_SIDE, Protocol.MAX_FRAME_BYTES, (png, err) -> {
			pending = false;
			if (err != null) {
				failCount++;
				lastError = err.getClass().getSimpleName();
				if (failCount == 1 || failCount >= 5) CelularCraft.LOGGER.error("Captura da camera do jogo falhou (tentativa {})", failCount, err);
				nextTryAt = System.currentTimeMillis() + 2000;
				if (failCount >= 5) failed = true;   // desiste ate o fim da chamada
				return;
			}
			if (failCount > 0) CelularCraft.LOGGER.info("Captura da camera do jogo voltou a funcionar");
			failCount = 0;
			lastError = null;
			if (png != null && Protocol.validFrame(png) && streaming()) ClientNet.send(Protocol.frame(Protocol.FRAME_C2S, png));
		});
	}

	/** Quadro recebido do outro jogador. */
	public static void onFrame(byte[] data) {
		if (!Protocol.validFrame(data)) return;
		try {
			NativeImage img = NativeImage.read(new ByteArrayInputStream(data));
			DynamicTexture tex = new DynamicTexture(() -> "celularcraft_remote_camera", img);
			tex.upload();
			Minecraft.getInstance().getTextureManager().register(REMOTE, tex);   // fecha a textura anterior
			rw = img.getWidth();
			rh = img.getHeight();
			hasTexture = true;
			lastFrameMs = System.currentTimeMillis();
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Quadro de video invalido", e);
		}
	}

	/** Desenha o ultimo quadro recebido dentro da area (mantendo a proporcao); false se nao ha imagem recente. */
	public static boolean draw(GuiGraphics g, int x, int y, int w, int h) {
		if (!hasTexture || rw <= 0 || rh <= 0 || System.currentTimeMillis() - lastFrameMs > 3000) return false;
		float ar = rw / (float) rh;
		int dw = w, dh = Math.round(w / ar);
		if (dh > h) {
			dh = h;
			dw = Math.round(h * ar);
		}
		g.blit(RenderPipelines.GUI_TEXTURED, REMOTE, x + (w - dw) / 2, y + (h - dh) / 2, 0, 0, dw, dh, rw, rh, rw, rh);
		return true;
	}

	public static void clear() {
		if (!hasTexture) return;
		hasTexture = false;
		try {
			Minecraft.getInstance().getTextureManager().release(REMOTE);
		} catch (Exception ignored) {
		}
	}

	public static void reset() {
		clear();
		pending = false;
		failed = false;
		lastError = null;
		failCount = 0;
		nextTryAt = 0;
	}
}
