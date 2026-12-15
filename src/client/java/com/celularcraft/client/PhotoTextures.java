package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.celularcraft.PhonePayloads;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Cache (LRU) de texturas de fotos na GPU: no maximo {@link #MAX} ao mesmo tempo; a mais antiga e liberada ao entrar
 * uma nova. As fotos continuam em disco / no cache de bytes; so a textura e recriada quando precisar.
 */
public final class PhotoTextures {
	private PhotoTextures() {}

	public record Tex(Identifier id, int w, int h) {}

	private static final int MAX = 16;
	private static final LinkedHashMap<String, Tex> CACHE = new LinkedHashMap<>(32, 0.75f, true);
	private static final Map<String, Long> BAD = new HashMap<>();
	private static int counter = 0;

	/** Textura da foto; null se ainda nao ha bytes (src devolveu null) ou se a imagem e invalida. Chamar na thread principal. */
	public static Tex get(String key, Supplier<byte[]> src) {
		Tex t = CACHE.get(key);
		if (t != null) return t;
		Long bad = BAD.get(key);
		if (bad != null && System.currentTimeMillis() - bad < 3000) return null;
		byte[] data;
		try {
			data = src.get();
		} catch (RuntimeException e) {
			BAD.put(key, System.currentTimeMillis());
			return null;
		}
		if (data == null) return null;
		if (!PhonePayloads.validPhoto(data)) {
			BAD.put(key, System.currentTimeMillis());
			return null;
		}
		try {
			NativeImage img = NativeImage.read(new ByteArrayInputStream(data));
			Identifier id = CelularCraft.id("photo/" + (counter++));
			DynamicTexture tex = new DynamicTexture(() -> "celularcraft_photo", img);
			tex.upload();
			Minecraft.getInstance().getTextureManager().register(id, tex);
			t = new Tex(id, img.getWidth(), img.getHeight());
			CACHE.put(key, t);
			evict();
			return t;
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Nao foi possivel carregar a foto {}", key, e);
			BAD.put(key, System.currentTimeMillis());
			return null;
		}
	}

	private static void evict() {
		Iterator<Map.Entry<String, Tex>> it = CACHE.entrySet().iterator();
		while (CACHE.size() > MAX && it.hasNext()) {
			Map.Entry<String, Tex> e = it.next();
			it.remove();
			release(e.getValue());
		}
	}

	private static void release(Tex t) {
		try {
			Minecraft.getInstance().getTextureManager().release(t.id());
		} catch (Exception ignored) {
		}
	}

	public static void drop(String key) {
		Tex t = CACHE.remove(key);
		if (t != null) release(t);
		BAD.remove(key);
	}

	public static void clear() {
		for (Tex t : CACHE.values()) release(t);
		CACHE.clear();
		BAD.clear();
	}

	/** Foto inteira dentro da area, mantendo a proporcao. */
	public static void fit(GuiGraphics g, Tex t, int x, int y, int w, int h) {
		float ar = t.w() / (float) t.h();
		int dw = w, dh = Math.round(w / ar);
		if (dh > h) {
			dh = h;
			dw = Math.round(h * ar);
		}
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, t.w(), t.h(), t.w(), t.h());
	}

	/** Miniatura: preenche a area cortando o excesso (centralizado). */
	public static void cover(GuiGraphics g, Tex t, int x, int y, int w, int h) {
		float ta = w / (float) h, ia = t.w() / (float) t.h();
		int sw = t.w(), sh = t.h();
		if (ia > ta) sw = Math.max(1, Math.round(t.h() * ta));
		else sh = Math.max(1, Math.round(t.w() / ta));
		float u = (t.w() - sw) / 2f, v = (t.h() - sh) / 2f;
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, u, v, w, h, sw, sh, t.w(), t.h());
	}
}
