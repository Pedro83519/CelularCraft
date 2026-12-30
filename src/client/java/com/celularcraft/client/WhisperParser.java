package com.celularcraft.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconhece, no texto puro de uma linha do chat, as mensagens privadas dos formatos mais comuns (vanilla em ingles, Essentials
 * "[Fulano -> eu] texto", "De/Para", "From/To"). Serve para o modo sem plugin: essas linhas vao para o celular em vez do chat.
 * Codigo puro (sem Minecraft), testado no harness.
 */
public final class WhisperParser {
	private WhisperParser() {}

	public record Parsed(boolean incoming, String other, String body) {}

	private static final String NAME = "([A-Za-z0-9_.]{1,17})";
	private static final Pattern ARROW = Pattern.compile("^\\[" + NAME + " ?(?:->|\u2192|\u279c|\u27a1|\u00bb|>>) ?([^\\]]{1,17})\\] ?(.+)$");
	private static final Pattern WHISPERS = Pattern.compile("^" + NAME + " whispers to you: (.+)$");
	private static final Pattern YOU_WHISPER = Pattern.compile("^You whisper to " + NAME + ": (.+)$");
	private static final Pattern FROM = Pattern.compile("^(?:From|De) " + NAME + ": (.+)$");
	private static final Pattern TO = Pattern.compile("^(?:To|Para) " + NAME + ": (.+)$");

	/** Tira os codigos de cor (secao + caractere). */
	public static String strip(String s) {
		if (s == null) return "";
		StringBuilder sb = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '\u00a7' && i + 1 < s.length()) {
				i++;
				continue;
			}
			sb.append(c);
		}
		return sb.toString().trim();
	}

	private static boolean isMe(String who, String me) {
		String w = who.trim().toLowerCase(java.util.Locale.ROOT);
		return w.equals(me.toLowerCase(java.util.Locale.ROOT)) || w.equals("me") || w.equals("you") || w.equals("eu") || w.equals("voce")
			|| w.equals("voc\u00ea") || w.equals("vc");
	}

	/** null se a linha nao e uma mensagem privada reconhecida. `me` e o nome do jogador local. */
	public static Parsed parse(String raw, String me) {
		String s = strip(raw);
		if (s.isEmpty() || s.length() > 400) return null;
		Matcher m = ARROW.matcher(s);
		if (m.matches()) {
			String a = m.group(1), b = m.group(2).trim();
			if (isMe(b, me) && !isMe(a, me)) return new Parsed(true, a, m.group(3));
			if (isMe(a, me) && !isMe(b, me) && b.matches("[A-Za-z0-9_.]{1,17}")) return new Parsed(false, b, m.group(3));
			return null;
		}
		if ((m = WHISPERS.matcher(s)).matches()) return new Parsed(true, m.group(1), m.group(2));
		if ((m = YOU_WHISPER.matcher(s)).matches()) return new Parsed(false, m.group(1), m.group(2));
		if ((m = FROM.matcher(s)).matches()) return new Parsed(true, m.group(1), m.group(2));
		if ((m = TO.matcher(s)).matches()) return new Parsed(false, m.group(1), m.group(2));
		return null;
	}
}
