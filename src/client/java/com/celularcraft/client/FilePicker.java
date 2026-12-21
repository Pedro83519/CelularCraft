package com.celularcraft.client;

import com.celularcraft.CelularCraft;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;

import java.nio.file.Path;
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

	/** Abre a janela de arquivo. `onResult` recebe o caminho escolhido, ou null (cancelou / sem suporte). Uma janela por vez. */
	public static void pickImage(String title, Consumer<Path> onResult) {
		if (!OPEN.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			Path chosen = null;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(5);
				filters.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).put(stack.UTF8("*.gif")).put(stack.UTF8("*.bmp"));
				filters.flip();
				String home = System.getProperty("user.home", "");
				var m = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs").getMethod("tinyfd_openFileDialog",
					CharSequence.class, CharSequence.class, PointerBuffer.class, CharSequence.class, boolean.class);
				String r = (String) m.invoke(null, title, home.isEmpty() ? null : home + java.io.File.separator, filters, "Imagens (png, jpg, gif, bmp)", false);
				if (r != null && !r.isBlank()) chosen = Path.of(r.split("\\|")[0]);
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
}
