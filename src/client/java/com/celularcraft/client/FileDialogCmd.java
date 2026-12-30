package com.celularcraft.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Comandos do sistema que abrem a janela "Abrir arquivo" (usados quando o tinyfd do LWJGL nao esta disponivel): PowerShell no
 * Windows, osascript no macOS, zenity/kdialog no Linux. Codigo puro (sem Minecraft), testado no harness: so monta os comandos e le a saida.
 */
public final class FileDialogCmd {
	private FileDialogCmd() {}

	public static final String[] EXT = {"png", "jpg", "jpeg", "gif", "bmp"};

	/** Titulo sem aspas/crases/cifrao/barras (so letras, digitos, espaco e pontuacao simples): nunca vira comando. */
	static String safe(String title) {
		StringBuilder sb = new StringBuilder();
		for (char c : (title == null ? "" : title).toCharArray()) {
			if (Character.isLetterOrDigit(c) || c == ' ' || c == '.' || c == ',' || c == '-' || c == ':') sb.append(c);
		}
		String s = sb.toString().trim();
		return s.isEmpty() ? "Escolha uma imagem" : s;
	}

	/** Comandos candidatos para o sistema (`os` = valor de os.name), do preferido ao ultimo recurso. */
	public static List<List<String>> candidates(String os, String title, String home) {
		String t = safe(title);
		String o = os == null ? "" : os.toLowerCase(Locale.ROOT);
		List<List<String>> out = new ArrayList<>();
		if (o.contains("win")) {
			String filter = "Imagens (*.png;*.jpg;*.jpeg;*.gif;*.bmp)|*.png;*.jpg;*.jpeg;*.gif;*.bmp";
			String script = "Add-Type -AssemblyName System.Windows.Forms; $f = New-Object System.Windows.Forms.OpenFileDialog; "
				+ "$f.Title = '" + t + "'; $f.Filter = '" + filter + "'; "
				+ "if ($f.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8; Write-Output $f.FileName }";
			out.add(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", script));
		} else if (o.contains("mac") || o.contains("darwin")) {
			out.add(List.of("osascript", "-e", "POSIX path of (choose file with prompt \"" + t + "\" of type {\"png\",\"jpg\",\"jpeg\",\"gif\",\"bmp\"})"));
		} else {
			out.add(List.of("zenity", "--file-selection", "--title=" + t, "--file-filter=Imagens | *.png *.jpg *.jpeg *.gif *.bmp *.PNG *.JPG *.JPEG"));
			out.add(List.of("kdialog", "--title", t, "--getopenfilename", home == null || home.isEmpty() ? "." : home, "*.png *.jpg *.jpeg *.gif *.bmp|Imagens"));
			out.add(List.of("yad", "--file", "--title=" + t));
		}
		return out;
	}

	/** Primeira linha nao vazia da saida do comando (o caminho escolhido), ou null (cancelou / saida vazia). */
	public static String parse(String stdout) {
		if (stdout == null) return null;
		for (String line : stdout.split("\\R")) {
			String s = line.trim();
			if (s.startsWith("\uFEFF")) s = s.substring(1).trim();
			if (!s.isEmpty()) return s.split("\\|")[0];
		}
		return null;
	}

	/** A extensao e de uma imagem que sabemos ler? */
	public static boolean isImageName(String path) {
		if (path == null) return false;
		String p = path.toLowerCase(Locale.ROOT);
		for (String e : EXT) if (p.endsWith("." + e)) return true;
		return false;
	}
}
