package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.Protocol;
import com.google.gson.JsonObject;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Video "camera do jogo": captura a imagem do mundo (sem HUD e sem o celular), reduz, envia como PNG pequeno e
 * mostra os quadros do outro jogador. So funciona em servidores com o CelularCraft e enquanto a camera estiver ligada.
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
	private static boolean failed;
	/** Camera do jogo antes de eu trocar para a frontal (selfie); null = nao troquei. */
	private static CameraType savedCamera;

	/** Codifica os quadros fora da thread de renderizacao (uma thread so, mantem a ordem). */
	private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "celularcraft-video");
		t.setDaemon(true);
		return t;
	});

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

	public static boolean failed() {
		return failed;
	}

	/** Minha camera esta ligada em uma videochamada ativa (e o servidor aceita quadros)? */
	public static boolean streaming() {
		JsonObject c = ClientState.call();
		return c != null && c.get("video").getAsBoolean() && "active".equals(c.get("s").getAsString())
			&& c.get("cam").getAsBoolean() && !failed && ServerSupport.status() == ServerSupport.Status.SUPPORTED
			&& ServerSupport.hasFeature(Protocol.F_VIDEO);
	}

	/**
	 * "Webcam" dentro do jogo: com a camera ligada e o modo selfie, a visao do jogo vira a camera frontal do Minecraft
	 * (THIRD_PERSON_FRONT), que mostra o seu personagem de frente; e essa imagem que segue para o outro jogador.
	 * Ao desligar a camera, mudar para o modo mundo, encerrar a chamada ou sair do servidor a visao anterior volta.
	 */
	private static void applyCameraMode(Minecraft mc, boolean wantSelfie) {
		try {
			if (wantSelfie && savedCamera == null) {
				savedCamera = mc.options.getCameraType();
				if (savedCamera != CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			} else if (!wantSelfie && savedCamera != null) {
				// so restaura se o jogador nao mudou a visao por conta propria (F5) durante a chamada
				if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(savedCamera);
				savedCamera = null;
			}
		} catch (Throwable t) {
			CelularCraft.LOGGER.warn("Nao foi possivel trocar a camera do jogo para o modo selfie", t);
			savedCamera = null;
		}
	}

	/** Chamado todo quadro, no inicio da renderizacao do HUD (o mundo ja esta desenhado, a interface ainda nao). */
	public static void tick(Minecraft mc) {
		JsonObject c = ClientState.call();
		boolean activeVideo = c != null && c.get("video").getAsBoolean() && "active".equals(c.get("s").getAsString());
		applyCameraMode(mc, activeVideo && ClientConfig.selfieCam && streaming());
		if (!activeVideo) {
			clear();
			failed = false;
			return;
		}
		if (!streaming() || pending) return;
		long now = System.currentTimeMillis();
		if (now - lastCapture < CAPTURE_INTERVAL_MS) return;
		lastCapture = now;
		pending = true;
		int factor = Math.max(1, Math.round(mc.getWindow().getWidth() / (float) TARGET_WIDTH));
		try {
			Screenshot.takeScreenshot(mc.getMainRenderTarget(), factor, image -> {
				// o NativeImage e nosso: quem codifica fecha, mesmo se o executor recusar a tarefa
				try {
					ENCODER.execute(() -> {
						byte[] png = null;
						try {
							png = encodePng(image);
						} catch (Throwable e) {
							CelularCraft.LOGGER.warn("Falha ao codificar quadro da camera", e);
						} finally {
							image.close();
						}
						final byte[] data = png;
						mc.execute(() -> {
							pending = false;
							if (data != null && Protocol.validFrame(data) && streaming()) {
								ClientNet.send(Protocol.frame(Protocol.FRAME_C2S, data));
							}
						});
					});
				} catch (RuntimeException e) {
					image.close();
					mc.execute(() -> pending = false);
				}
			});
		} catch (Throwable t) {
			CelularCraft.LOGGER.error("Captura da camera do jogo indisponivel; desativando", t);
			failed = true;
			pending = false;
		}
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
		try {
			applyCameraMode(Minecraft.getInstance(), false);
		} catch (Throwable ignored) {
		}
		clear();
		pending = false;
		failed = false;
	}
}
