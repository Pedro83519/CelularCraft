package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Janela "Abrir arquivo" do sistema (LWJGL tinyfd, que acompanha o Minecraft). Roda em outra thread para nao travar o
 * jogo; o resultado volta na thread principal. Em Linux o tinyfd precisa de zenity/kdialog/yad: sem eles (ou se o
 * jogador cancelar) o retorno e vazio e quem chamou avisa para ARRASTAR a imagem para a janela do jogo.
 * O tinyfd e chamado por reflexao: se esta versao do Minecraft nao trouxer o modulo, o build nao quebra e o botao so
 * avisa para arrastar o arquivo.
 */
public final class FilePicker {
	private FilePicker() {}

	private static final AtomicBoolean OPEN = new AtomicBoolean(false);

	/**
	 * Abre a janela de arquivo. `onResult` recebe o caminho escolhido, ou null (cancelou / sem suporte). Uma janela por vez.
	 * Primeiro tenta o tinyfd do LWJGL; se ele nao existe/falha (ou fecha na hora, sem o jogador ter visto nada), tenta o
	 * comando do sistema ({@link FileDialogCmd}): PowerShell no Windows, osascript no macOS, zenity/kdialog no Linux.
	 */
	public static void pickImage(String title, Consumer<Path> onResult) {
		if (!OPEN.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			Path chosen = null;
			try {
				long t0 = System.nanoTime();
				boolean threw = false;
				try {
					chosen = viaTinyfd(title);
				} catch (Throwable e) {
					threw = true;
					CelularCraft.LOGGER.warn("tinyfd indisponivel; tentando o comando do sistema", e);
				}
				boolean instant = (System.nanoTime() - t0) < 400_000_000L;   // uma janela que o jogador viu leva mais que isso
				if (chosen == null && (threw || instant)) chosen = viaSystemCommand(title);
			} catch (Throwable e) {
				CelularCraft.LOGGER.warn("Janela de arquivo indisponivel", e);
			} finally {
				OPEN.set(false);
			}
			final Path fc = chosen;
			Minecraft.getInstance().execute(() -> onResult.accept(fc));
		}, "celularcraft-file-dialog");
		t.setDaemon(true);
		t.start();
	}

	private static Path viaTinyfd(String title) throws Throwable {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer filters = stack.mallocPointer(5);
			filters.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).put(stack.UTF8("*.gif")).put(stack.UTF8("*.bmp"));
			filters.flip();
			String home = System.getProperty("user.home", "");
			var m = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs").getMethod("tinyfd_openFileDialog",
				CharSequence.class, CharSequence.class, PointerBuffer.class, CharSequence.class, boolean.class);
			String r = (String) m.invoke(null, title, home.isEmpty() ? null : home + java.io.File.separator, filters, "Imagens (png, jpg, gif, bmp)", false);
			String p = FileDialogCmd.parse(r);
			return p == null ? null : Path.of(p);
		} catch (java.lang.reflect.InvocationTargetException e) {
			throw e.getCause() != null ? e.getCause() : e;
		}
	}

	private static Path viaSystemCommand(String title) {
		String home = System.getProperty("user.home", "");
		for (List<String> cmd : FileDialogCmd.candidates(System.getProperty("os.name", ""), title, home)) {
			try {
				Process pr = new ProcessBuilder(cmd).redirectErrorStream(false).redirectError(ProcessBuilder.Redirect.DISCARD).start();
				pr.getOutputStream().close();
				String out = new String(pr.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
				if (!pr.waitFor(10, TimeUnit.MINUTES)) {
					pr.destroyForcibly();
					return null;
				}
				String p = FileDialogCmd.parse(out);
				if (p != null) return Path.of(p);
				return null;   // a janela abriu e o jogador cancelou: nao tenta outro programa
			} catch (java.io.IOException e) {
				// programa nao instalado: tenta o proximo candidato
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return null;
			}
		}
		return null;
	}
}
