package com.celularcraft.client;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/** 3.3.0 rev5: foto de perfil e papel de parede escolhidos pelo jogador (leitura, ajuste, limites, persistencia, tela 3D). Codigo puro. */
public class ImageHarness {
	static void check(String n, boolean ok) {
		Harness.check(n, ok);
	}

	static BufferedImage grad(int w, int h, int type) {
		BufferedImage b = new BufferedImage(w, h, type);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, 0xFF000000 | (x * 255 / Math.max(1, w - 1)) << 16 | (y * 255 / Math.max(1, h - 1)) << 8 | 0x40);
		return b;
	}

	static boolean fails(Path p, String contains) {
		try {
			ImageFit.read(p);
			return false;
		} catch (ImageFit.ImageException e) {
			return contains == null || e.getMessage().contains(contains);
		} catch (Exception e) {
			return false;
		}
	}

	public static void run() throws Exception {
		System.out.println("== 3.3.0 rev5: foto de perfil / papel de parede do arquivo ==");
		Path tmp = Files.createTempDirectory("cc35");
		Path png = tmp.resolve("a.png"), jpg = tmp.resolve("b.jpg"), bmp = tmp.resolve("c.bmp"), gif = tmp.resolve("d.gif");
		ImageIO.write(grad(300, 200, BufferedImage.TYPE_INT_ARGB), "png", png.toFile());
		ImageIO.write(grad(200, 300, BufferedImage.TYPE_INT_RGB), "jpg", jpg.toFile());
		ImageIO.write(grad(64, 64, BufferedImage.TYPE_INT_RGB), "bmp", bmp.toFile());
		ImageIO.write(grad(50, 40, BufferedImage.TYPE_INT_RGB), "gif", gif.toFile());

		// ---- leitura
		ImageFit.Img a = ImageFit.read(png), b = ImageFit.read(jpg), c = ImageFit.read(bmp), d = ImageFit.read(gif);
		check("le PNG, JPG, BMP e GIF com as dimensoes certas", a.w() == 300 && a.h() == 200 && b.w() == 200 && b.h() == 300 && c.w() == 64 && d.w() == 50 && d.h() == 40);
		check("PNG: cores preservadas (canto superior esquerdo ~ 0,0,64)", (a.argb()[0] & 0xFFFFFF) == 0x000040);
		boolean opaque = true;
		for (int v : a.argb()) opaque &= (v >>> 24) == 255;
		check("leitura sempre devolve pixels opacos", opaque);

		// transparencia vira fundo cinza escuro
		BufferedImage tr = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		Path trp = tmp.resolve("t.png");
		ImageIO.write(tr, "png", trp.toFile());
		check("PNG transparente vira cinza escuro opaco", ImageFit.read(trp).argb()[5] == 0xFF202020);

		// ---- erros (mensagens em portugues, sem excecao fora do tipo esperado)
		check("arquivo inexistente -> mensagem", fails(tmp.resolve("nao-existe.png"), "nao encontrado"));
		check("pasta no lugar de arquivo -> mensagem", fails(tmp, "nao encontrado"));
		Path txt = tmp.resolve("x.png");
		Files.writeString(txt, "isto nao e uma imagem");
		check("texto com extensao .png -> formato nao suportado", fails(txt, "Formato"));
		Path empty = tmp.resolve("e.png");
		Files.write(empty, new byte[0]);
		check("arquivo vazio -> mensagem", fails(empty, "vazio"));
		byte[] trunc = Files.readAllBytes(png);
		Path tp = tmp.resolve("trunc.png");
		Files.write(tp, java.util.Arrays.copyOf(trunc, trunc.length / 2));
		check("PNG truncado -> invalido/corrompido (sem travar)", fails(tp, "corrompida"));
		Path big = tmp.resolve("big.bin");
		try (var ch = java.nio.channels.FileChannel.open(big, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)) {
			ch.position(ImageFit.MAX_FILE_BYTES + 1);
			ch.write(java.nio.ByteBuffer.wrap(new byte[]{1}));
		}
		check("arquivo > 16 MB -> recusado antes de ler", fails(big, "16 MB"));
		Path wide = tmp.resolve("wide.png");
		ImageIO.write(new BufferedImage(ImageFit.MAX_DIM + 1, 1, BufferedImage.TYPE_BYTE_GRAY), "png", wide.toFile());
		check("imagem com lado > 8192 px -> recusada antes de decodificar", fails(wide, "grande demais"));

		// ---- ajuste
		ImageFit.Img f = ImageFit.fit(a, 100, 100);
		check("fit reduz mantendo a proporcao (300x200 -> 100x67)", f.w() == 100 && f.h() == 67);
		check("fit nunca amplia", ImageFit.fit(d, 360, 640) == d);
		ImageFit.Img cv = ImageFit.cover(a, 128, 128);
		check("cover preenche exatamente 128x128", cv.w() == 128 && cv.h() == 128 && cv.argb().length == 128 * 128);
		// 300x200 -> cover 128x128 corta so as laterais: o meio-esquerdo do resultado vem de x~50 da origem (~ 50/299 * 255 = 42)
		int mid = (cv.argb()[64 * 128 + 0] >> 16) & 255, midR = (cv.argb()[64 * 128 + 127] >> 16) & 255;
		check("cover corta centralizado (bordas laterais cortadas, centro preservado)", mid > 25 && mid < 60 && midR > 195 && midR < 230);
		ImageFit.Img up = ImageFit.cover(d, 200, 320);
		check("cover amplia imagem pequena sem erro e sem pixels transparentes", up.w() == 200 && up.h() == 320 && (up.argb()[0] >>> 24) == 255 && (up.argb()[200 * 320 - 1] >>> 24) == 255);
		ImageFit.Img flat = new ImageFit.Img(8, 8, new int[64]);
		java.util.Arrays.fill(flat.argb(), 0xFF336699);
		boolean same = true;
		for (int v : ImageFit.cover(flat, 5, 9).argb()) same &= v == 0xFF336699;
		check("cor lisa continua exatamente igual depois de reduzir/ampliar", same);
		ImageFit.Img thin = new ImageFit.Img(1, 1, new int[]{0xFF112233});
		check("imagem 1x1 vira qualquer tamanho", ImageFit.cover(thin, 31, 31).argb()[100] == 0xFF112233);

		// ---- captura do mundo (modo Mundo / foto): reducao sempre valida para o Screenshot do Minecraft
		int[][] sizes = {{1920, 1080}, {1366, 768}, {854, 480}, {1936, 1056}, {2560, 1440}, {1280, 720}, {1600, 900}, {3840, 2160}, {1001, 997}, {1, 1}, {97, 53}, {640, 480}, {1919, 1079}};
		boolean divOk = true, nearOk = true;
		StringBuilder bad = new StringBuilder();
		for (int[] sz : sizes) {
			for (int target : new int[]{128, 400}) {
				int k = ImageFit.captureDivisor(sz[0], sz[1], target);
				if (k < 1 || sz[0] % k != 0 || sz[1] % k != 0) { divOk = false; bad.append(sz[0]).append('x').append(sz[1]).append(' '); }
				if (k > Math.max(1, sz[0] / target)) nearOk = false;
			}
		}
		check("reducao pedida ao Screenshot divide largura E altura em 13 tamanhos de janela " + bad, divOk);
		check("reducao nunca passa de largura/alvo (a imagem nao fica menor que o alvo)", nearOk);
		check("1920x1080 -> 128 px: reducao 15 exata (128x72)", ImageFit.captureDivisor(1920, 1080, 128) == 15);
		check("1366x768 (nao divisivel) -> reducao 2 (683x384), nunca 11", ImageFit.captureDivisor(1366, 768, 128) == 2);
		check("tamanho invalido -> 1", ImageFit.captureDivisor(0, 0, 128) == 1 && ImageFit.captureDivisor(100, 100, 0) == 1);
		int[] rawPx = new int[683 * 384];
		for (int y = 0; y < 384; y++) for (int x = 0; x < 683; x++) rawPx[y * 683 + x] = (x * 255 / 682) << 16 | (y * 255 / 383) << 8;   // alfa 0 de proposito (captura pode vir sem alfa)
		ImageFit.Img frame = ImageFit.shrink(rawPx, 683, 384, 128, 256);
		check("quadro final: 128 px de largura, proporcao mantida, alfa opaco", frame.w() == 128 && frame.h() == 72 && (frame.argb()[0] >>> 24) == 255 && (frame.argb()[frame.argb().length - 1] >>> 24) == 255);
		check("quadro final: gradiente preservado (esquerda escura, direita clara)", ((frame.argb()[36 * 128] >> 16) & 255) < 10 && ((frame.argb()[36 * 128 + 127] >> 16) & 255) > 245);
		ImageFit.Img tall = ImageFit.shrink(new int[200 * 1000], 200, 1000, 400, 640);
		check("foto de janela em pe respeita a altura maxima (640)", tall.h() <= 640 && tall.w() <= 400);
		ImageFit.Img tiny = ImageFit.shrink(new int[40 * 30], 40, 30, 128, 256);
		check("janela menor que o alvo nao e ampliada", tiny.w() == 40 && tiny.h() == 30);
		byte[] pngFrame = ImageFit.toPng(frame);
		check("PNG 128x72 do quadro tem cabecalho valido para o protocolo (validFrame)", com.celularcraft.Protocol.validFrame(pngFrame) || pngFrame.length > com.celularcraft.Protocol.MAX_FRAME_BYTES);

		// ---- circulo
		ImageFit.Img ci = ImageFit.circle(ImageFit.cover(a, 31, 31));
		check("circulo: centro opaco, cantos transparentes", (ci.argb()[15 * 31 + 15] >>> 24) == 255 && (ci.argb()[0] >>> 24) == 0 && (ci.argb()[30 * 31 + 30] >>> 24) == 0);
		int soft = 0;
		for (int v : ci.argb()) { int al = v >>> 24; if (al > 0 && al < 255) soft++; }
		check("circulo: borda suavizada (alfa parcial)", soft > 10);

		// ---- PNG de ida e volta
		ImageFit.Img rt = ImageFit.fromPng(ImageFit.toPng(cv));
		check("PNG de ida e volta identico", java.util.Arrays.equals(rt.argb(), cv.argb()));

		// ---- armazenamento
		Path store = tmp.resolve("custom");
		CustomImages.setDir(store);
		check("sem arquivos: sem foto de perfil e sem papel de parede", !CustomImages.hasProfile() && !CustomImages.hasWallpaper() && CustomImages.wallpaperPix(96, 171) == null && CustomImages.profileCircle(31) == null);
		int v0 = CustomImages.profileVersion(), w0 = CustomImages.wallpaperVersion();
		CustomImages.importProfile(png);
		CustomImages.importWallpaper(jpg);
		check("importar grava profile.png (lado = menor lado do original, sem ampliar) e wallpaper.png (reduzido)", Files.size(store.resolve("profile.png")) > 0 && Files.size(store.resolve("wallpaper.png")) > 0
			&& ImageFit.fromPng(Files.readAllBytes(store.resolve("profile.png"))).w() == CustomImages.profileSide(300, 200));
		check("versoes mudam ao importar (chave de cache das texturas)", CustomImages.profileVersion() != v0 && CustomImages.wallpaperVersion() != w0);
		Pix wp = CustomImages.wallpaperPix(96, 171), wp2 = CustomImages.wallpaperPix(96, 171), wp3 = CustomImages.wallpaperPix(150, 272);
		check("papel de parede: tamanho pedido, cache, outro tamanho gera outro", wp.w == 96 && wp.h == 171 && wp == wp2 && wp3.w == 150 && wp3.h == 272);
		ImageFit.Img raw = ImageFit.cover(ImageFit.fromPng(Files.readAllBytes(store.resolve("wallpaper.png"))), 96, 171);
		long sRaw = 0, sWp = 0;
		for (int i = 0; i < raw.argb().length; i++) { sRaw += (raw.argb()[i] >> 8) & 255; sWp += (wp.px[i] >> 8) & 255; }
		double ratio = (double) sWp / sRaw;
		check("papel de parede escurecido de leve (~88% do brilho original)", ratio > 0.85 && ratio < 0.91);
		Pix pc = CustomImages.profileCircle(31);
		check("foto de perfil circular 31x31", pc.w == 31 && (pc.px[15 * 31 + 15] >>> 24) == 255 && (pc.px[0] >>> 24) == 0);
		// reinicio do jogo: le de novo do disco
		CustomImages.setDir(store);
		check("persiste: depois de reiniciar as duas imagens voltam do disco", CustomImages.hasProfile() && CustomImages.hasWallpaper());
		// arquivo salvo corrompido -> ignorado sem excecao
		Files.writeString(store.resolve("wallpaper.png"), "lixo");
		CustomImages.setDir(store);
		check("arquivo salvo corrompido e ignorado (sem excecao)", !CustomImages.hasWallpaper() && CustomImages.hasProfile());
		// importar invalido nao apaga a imagem atual
		int pv = CustomImages.profileVersion();
		boolean threw = false;
		try { CustomImages.importProfile(txt); } catch (ImageFit.ImageException e) { threw = true; }
		check("importar arquivo invalido falha e mantem a foto atual", threw && CustomImages.hasProfile() && CustomImages.profileVersion() == pv);
		CustomImages.clearProfile();
		check("remover: some da memoria e do disco", !CustomImages.hasProfile() && !Files.exists(store.resolve("profile.png")) && CustomImages.profileCircle(31) == null);
		CustomImages.importWallpaper(png);
		CustomImages.clearWallpaper();
		check("remover papel de parede: some da memoria e do disco", !CustomImages.hasWallpaper() && !Files.exists(store.resolve("wallpaper.png")));

		// ---- tela 3D do celular
		CustomImages.importWallpaper(jpg);
		CustomImages.importProfile(png);
		ScreenFace.Model m = new ScreenFace.Model();
		m.kind = "HOME";
		m.wallpaperPix = CustomImages.wallpaperPix(ScreenFace.W, ScreenFace.H);
		Pix home = new Pix(ScreenFace.W, ScreenFace.H);
		ScreenFace.render(home, m, 0);
		check("tela 3D (inicio) usa o papel de parede do jogador", m.wallpaperPix != null && home.px[ScreenFace.W * 100 + 3] == m.wallpaperPix.px[ScreenFace.W * 100 + 3]);
		ScreenFace.Model m2 = new ScreenFace.Model();
		m2.kind = "PROFILE";
		m2.lines.add("Steve");
		Pix base = new Pix(ScreenFace.W, ScreenFace.H);
		ScreenFace.render(base, m2, 0);
		m2.avatarPix = CustomImages.profileCircle(31);
		Pix with = new Pix(ScreenFace.W, ScreenFace.H);
		ScreenFace.render(with, m2, 0);
		check("tela 3D (perfil) desenha a foto no lugar da inicial", !java.util.Arrays.equals(base.px, with.px));
		m.wallpaperPix = new Pix(10, 10);
		boolean ok = true;
		try { ScreenFace.render(new Pix(ScreenFace.W, ScreenFace.H), m, 0); } catch (Exception e) { ok = false; }
		check("tela 3D ignora papel de parede com tamanho errado (sem excecao)", ok);
	}
}
