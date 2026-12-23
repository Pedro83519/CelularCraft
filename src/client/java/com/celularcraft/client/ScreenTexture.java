package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Textura dinamica da tela do celular 3D. O conteudo vem de {@link ScreenFace} (CPU); a imagem so e enviada a GPU quando
 * {@link ScreenAnim} diz que algo mudou (conteudo, pagina, brilho, efeito). A textura e criada sob demanda e liberada em
 * {@link #release()} (sair do mundo), sem vazamento.
 */
public final class ScreenTexture {
	private final String name;
	private final boolean standby;
	private final Pix pix = new Pix(ScreenFace.W, ScreenFace.H);
	private final ScreenAnim anim = new ScreenAnim();
	private NativeImage image;
	private DynamicTexture texture;
	private Identifier id;
	private int seenState = Integer.MIN_VALUE, seenLooks = -1, seenSession = -1, seenMinute = -1, seenCustom = -1, seenNotice = -1;
	private long seenSecond = -1;
	private long seenReceived = -1;
	private boolean failed = false;

	public ScreenTexture(String name, boolean standby) {
		this.name = name;
		this.standby = standby;
	}

	public boolean failed() {
		return failed;
	}

	/** Brilho alvo: ScreenAnim.ACTIVE (interface aberta), REST (guardado na mao) ou 0. */
	public void setTarget(float t) {
		anim.setTarget(t);
	}

	/** Redesenha se preciso e devolve o Identifier da textura (null se indisponivel). */
	public Identifier update(float dt) {
		if (failed) return null;
		try {
			long now = System.currentTimeMillis();
			int minute = (int) (now / 60000L);
			if (seenMinute != minute || seenLooks != Looks.version || seenSession != LiveSession.version || seenReceived != ClientState.receivedAt
				|| seenCustom != CustomImages.wallpaperVersion() * 31 + CustomImages.profileVersion()
				|| (!standby && seenNotice != HandNotice.stamp(now))
				|| (!standby && ClientState.call() != null && seenSecond != now / 1000)) {
				seenNotice = HandNotice.stamp(now);
				seenSecond = now / 1000;
				seenMinute = minute;
				seenLooks = Looks.version;
				seenSession = LiveSession.version;
				seenReceived = ClientState.receivedAt;
				seenCustom = CustomImages.wallpaperVersion() * 31 + CustomImages.profileVersion();
				anim.touch();
			}
			boolean fx = !standby && Looks.selected(com.celularcraft.looks.PhoneLooks.Cat.EFFECT) != null && "HOME".equals(LiveSession.current().page);
			String key = standby ? "STANDBY" : ScreenSnapshots.pageKey();
			if (anim.tick(dt, key, fx, now) || id == null) {
				ensure();
				ScreenFace.Model m = ScreenSnapshots.build(standby);
				ScreenFace.render(pix, m, now);
				anim.apply(pix, m.bg);
				pix.gloss(14);   // reflexo discreto do vidro
				for (int y = 0; y < ScreenFace.H; y++) for (int x = 0; x < ScreenFace.W; x++) image.setPixel(x, y, pix.px[y * ScreenFace.W + x]);
				texture.upload();
			}
			return id;
		} catch (Throwable t) {
			failed = true;
			CelularCraft.LOGGER.error("Tela do celular 3D desativada por erro (o modelo continua, com a tela apagada)", t);
			release();
			return null;
		}
	}

	private void ensure() {
		if (texture != null) return;
		image = new NativeImage(ScreenFace.W, ScreenFace.H, false);
		texture = new DynamicTexture(() -> "celularcraft_screen_" + name, image);
		id = CelularCraft.id("screen/" + name);
		Minecraft.getInstance().getTextureManager().register(id, texture);
	}

	public void release() {
		try {
			if (id != null) Minecraft.getInstance().getTextureManager().release(id);
		} catch (Exception ignored) {
		}
		id = null;
		texture = null;
		image = null;
		seenReceived = -1;
		seenSession = -1;
	}

	public void resetFailure() {
		failed = false;
	}
}
