package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Texturas pequenas geradas em CPU (miniaturas de looks, adesivos): cache LRU com limite; texturas descartadas sao liberadas. */
public final class PixTextures {
	private PixTextures() {}

	public record Tex(Identifier id, int w, int h) {}

	private static final int MAX = 96;
	private static final LinkedHashMap<String, Tex> CACHE = new LinkedHashMap<>(128, 0.75f, true);
	private static int counter = 0;

	/** Textura w x h pintada por `painter` (so na primeira vez). Chamar na thread principal. */
	public static Tex get(String key, int w, int h, Consumer<Pix> painter) {
		Tex t = CACHE.get(key + "@" + w + "x" + h);
		if (t != null) return t;
		try {
			Pix p = new Pix(w, h);
			painter.accept(p);
			NativeImage img = new NativeImage(w, h, false);
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, p.px[y * w + x]);
			Identifier id = CelularCraft.id("pix/" + (counter++));
			DynamicTexture tex = new DynamicTexture(() -> "celularcraft_pix", img);
			tex.upload();
			Minecraft.getInstance().getTextureManager().register(id, tex);
			t = new Tex(id, w, h);
			CACHE.put(key + "@" + w + "x" + h, t);
			evict();
			return t;
		} catch (Exception e) {
			CelularCraft.LOGGER.warn("Nao foi possivel criar a textura {}", key, e);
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

	public static void clear() {
		for (Tex t : CACHE.values()) release(t);
		CACHE.clear();
	}

	public static void draw(GuiGraphics g, Tex t, int x, int y, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0f, 0f, w, h, t.w(), t.h(), t.w(), t.h());
	}
}
