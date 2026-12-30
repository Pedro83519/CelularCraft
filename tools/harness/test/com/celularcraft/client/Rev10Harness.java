package com.celularcraft.client;

import java.util.List;

import static com.celularcraft.client.Harness.*;

/** 3.3.0 rev10: celular na off hand (regras), qualidade da foto de perfil/papel de parede e janela de arquivos do sistema. */
public class Rev10Harness {
	static void run() throws Exception {
		System.out.println("== rev10: celular no lugar da off hand (OffhandRule) ==");
		check("1a pessoa: off hand vazia -> braco do celular", OffhandRule.firstPersonArm(true, false, false) && OffhandRule.firstPersonArm(true, true, false));
		check("1a pessoa: off hand com item e gancho ativo -> braco (item escondido)", OffhandRule.firstPersonArm(false, true, false));
		check("1a pessoa: off hand com item e SEM gancho -> celular ao lado, nao se sobrepoe ao item", !OffhandRule.firstPersonArm(false, false, false));
		check("1a pessoa: comendo/bloqueando com a off hand -> item visivel, celular ao lado", !OffhandRule.firstPersonArm(false, true, true) && OffhandRule.firstPersonArm(true, true, true));
		check("esconde o item so com 3D ligado, celular a mostra e sem uso da off hand",
			OffhandRule.hideFirstPerson(true, 0.5f, false) && !OffhandRule.hideFirstPerson(false, 0.5f, false)
				&& !OffhandRule.hideFirstPerson(true, 0f, false) && !OffhandRule.hideFirstPerson(true, 0.005f, false) && !OffhandRule.hideFirstPerson(true, 1f, true));
		check("celular guardado: o item volta (progresso 0)", !OffhandRule.hideFirstPerson(true, 0f, false));
		check("3a pessoa: com item na off hand so vale com o gancho ativo", OffhandRule.thirdPersonItemOk(true, false) && OffhandRule.thirdPersonItemOk(false, true) && !OffhandRule.thirdPersonItemOk(false, false));
		check("3a pessoa: esconde so a mao esquerda e so com o celular", OffhandRule.hideThirdPerson(true, 0.4f, false) && !OffhandRule.hideThirdPerson(false, 1f, false)
			&& !OffhandRule.hideThirdPerson(true, 0f, false) && OffhandRule.hideThirdPerson(true, 0f, true) && !OffhandRule.hideThirdPerson(false, 0f, true));

		System.out.println("== rev10: qualidade da foto de perfil ==");
		check("lado da foto guardada: o menor lado do original, entre 64 e 512 (nunca amplia)", CustomImages.profileSide(300, 200) == 200 && CustomImages.profileSide(4000, 3000) == 512
			&& CustomImages.profileSide(30, 30) == 64 && CustomImages.profileSide(512, 2000) == 512 && CustomImages.PROFILE_SIZE == 512);
		check("papel de parede guardado ate 720x1280", CustomImages.WALL_MAX_W == 720 && CustomImages.WALL_MAX_H == 1280);
		check("escala da tela: janela 1920 com interface 640 -> 3; igual -> 1; invalidos -> 1; limite 4", ImageFit.deviceScale(1920, 640) == 3 && ImageFit.deviceScale(800, 800) == 1
			&& ImageFit.deviceScale(0, 640) == 1 && ImageFit.deviceScale(640, 0) == 1 && ImageFit.deviceScale(8000, 640) == 4 && ImageFit.deviceScale(1280, 640) == 2);
		// reducao com pesos fracionarios: [0, 255, 0] -> 2 pixels = (0*1 + 255*0.5)/1.5 = 85 cada
		ImageFit.Img row = new ImageFit.Img(3, 1, new int[]{0xFF000000, 0xFFFFFFFF, 0xFF000000});
		ImageFit.Img two = ImageFit.resample(row, 0, 0, 3, 1, 2, 1);
		int g0 = two.argb()[0] & 255, g1 = two.argb()[1] & 255;
		check("reducao 3->2 pixels usa pesos fracionarios (85 e 85, nao 'tudo ou nada')", g0 == 85 && g1 == 85);
		// uma imagem lisa continua lisa (sem franjas) em qualquer reducao
		int[] flat = new int[97 * 61];
		java.util.Arrays.fill(flat, 0xFF336699);
		ImageFit.Img fl = ImageFit.cover(new ImageFit.Img(97, 61, flat), 31, 31);
		boolean same = true;
		for (int c : fl.argb()) if (c != 0xFF336699) same = false;
		check("imagem de cor unica continua exatamente igual depois de reduzida", same);
		// energia total preservada (media de area): brilho medio igual antes e depois
		int[] grad = new int[200 * 200];
		for (int y = 0; y < 200; y++) for (int x = 0; x < 200; x++) { int v = (x * 255) / 199; grad[y * 200 + x] = 0xFF000000 | v << 16 | v << 8 | v; }
		ImageFit.Img small = ImageFit.cover(new ImageFit.Img(200, 200, grad), 37, 37);
		double m0 = 0, m1 = 0;
		for (int c : grad) m0 += c & 255;
		for (int c : small.argb()) m1 += c & 255;
		check("brilho medio preservado na reducao (erro < 1%)", Math.abs(m0 / grad.length - m1 / small.argb().length) < 2.55);

		System.out.println("== rev10: janela de arquivos do sistema (FileDialogCmd) ==");
		List<List<String>> win = FileDialogCmd.candidates("Windows 11", "Escolha o papel de parede", "C:\\Users\\x");
		check("Windows: PowerShell com OpenFileDialog e filtro de imagens", win.size() == 1 && win.get(0).get(0).equals("powershell.exe") && win.get(0).contains("-STA")
			&& win.get(0).get(win.get(0).size() - 1).contains("OpenFileDialog") && win.get(0).get(win.get(0).size() - 1).contains("*.jpg"));
		List<List<String>> lin = FileDialogCmd.candidates("Linux", "Foto", "/home/x");
		check("Linux: zenity, kdialog e yad nessa ordem", lin.size() == 3 && lin.get(0).get(0).equals("zenity") && lin.get(1).get(0).equals("kdialog") && lin.get(2).get(0).equals("yad"));
		List<List<String>> mac = FileDialogCmd.candidates("Mac OS X", "Foto", "/Users/x");
		check("macOS: osascript com 'choose file'", mac.size() == 1 && mac.get(0).get(0).equals("osascript") && mac.get(0).get(2).contains("choose file"));
		List<List<String>> evil = FileDialogCmd.candidates("Windows 10", "x'; Remove-Item C:\\ -Recurse #\"`$(calc)", "");
		String script = evil.get(0).get(evil.get(0).size() - 1);
		check("titulo malicioso nao injeta comando (so letras, digitos, espaco e pontuacao simples)", !script.contains("Remove-Item C:\\") && !script.contains("`") && !script.contains("$(calc)") && !script.contains("x';"));
		check("titulo vazio ganha um padrao", FileDialogCmd.safe("") .equals("Escolha uma imagem") && FileDialogCmd.safe(null).equals("Escolha uma imagem"));
		check("saida: primeira linha util, BOM e espacos removidos", "C:\\Users\\x\\foto.png".equals(FileDialogCmd.parse("\uFEFF C:\\Users\\x\\foto.png \r\n")) && "/home/x/a b.jpg".equals(FileDialogCmd.parse("\n/home/x/a b.jpg\n")));
		check("saida vazia/cancelada -> null; varios arquivos do tinyfd (|) -> o primeiro", FileDialogCmd.parse("") == null && FileDialogCmd.parse("  \r\n ") == null && FileDialogCmd.parse(null) == null
			&& "/a/1.png".equals(FileDialogCmd.parse("/a/1.png|/a/2.png")));
		check("extensoes aceitas ao arrastar", FileDialogCmd.isImageName("a.PNG") && FileDialogCmd.isImageName("x.jpeg") && FileDialogCmd.isImageName("y.bmp") && FileDialogCmd.isImageName("z.gif")
			&& !FileDialogCmd.isImageName("virus.exe") && !FileDialogCmd.isImageName("foto.png.exe") && !FileDialogCmd.isImageName(null));
	}
}
