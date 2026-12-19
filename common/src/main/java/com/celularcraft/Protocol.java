package com.celularcraft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Protocolo CelularCraft (versao {@link #VERSION}) sobre UM canal de plugin do Minecraft: {@value #CHANNEL}.
 * E o mesmo canal e o mesmo formato em servidor Fabric (mod) e em Paper/Purpur (plugin): os bytes do payload sao
 * independentes de plataforma. Documentacao completa em PROTOCOLO.md.
 *
 * Quadro = u8 tipo + corpo. Tudo big-endian. Nenhum quadro passa de {@link #MAX_WIRE} bytes (o limite do Bukkit para
 * mensagens de plugin e 32766; o do cliente vanilla para C2S e 32767). Mensagens maiores (estado, fotos) sao
 * fragmentadas em quadros FRAG, no sentido servidor -> cliente.
 */
public final class Protocol {
	private Protocol() {}

	public static final String CHANNEL = "celularcraft:main";
	public static final String NAMESPACE = "celularcraft";
	public static final String PATH = "main";

	/** Versao mais nova que este codigo fala, e a mais antiga que ainda aceita. */
	public static final int VERSION = 1;
	public static final int MIN_VERSION = 1;

	// ---- tipos de quadro
	public static final int HELLO = 0x01;          // C2S: u16 versao, u16 versaoMinima, u32 recursos, UTF versaoDoMod
	public static final int WELCOME = 0x02;        // S2C: u16 versaoNegociada, u16 versaoMaxServidor, u32 recursosNegociados, UTF implementacao, UTF versaoServidor
	public static final int INCOMPAT = 0x03;       // S2C: u16 maxServidor, u16 minServidor, UTF motivo
	public static final int JSON_C2S = 0x10;       // corpo = JSON UTF-8 (comando do celular)
	public static final int JSON_S2C = 0x11;       // corpo = JSON UTF-8 (estado)
	public static final int SFX = 0x12;            // S2C: u8 tipo, u8 variante
	public static final int FRAME_C2S = 0x13;      // corpo = PNG pequeno (videochamada)
	public static final int FRAME_S2C = 0x14;
	public static final int PHOTO_CHUNK_C2S = 0x15; // u16 indice + bytes
	public static final int PHOTO_S2C = 0x16;      // UTF id + PNG
	public static final int HELD_S2C = 0x17;       // UTF id + u8 (1 = sacou, 0 = guardou) [+ UTF capa, 3.3.0]
	public static final int FRAG = 0x1F;           // u16 idMsg, u16 indice, u16 total + bytes (S2C)

	// ---- recursos (bits de HELLO/WELCOME)
	public static final int F_MESSAGES = 1;
	public static final int F_PHOTOS = 1 << 1;
	public static final int F_VIDEO = 1 << 2;
	public static final int F_COSMETICS = 1 << 3;
	public static final int F_HELD = 1 << 4;
	/** So no WELCOME: o servidor tem o Simple Voice Chat (chamadas de voz possiveis). */
	public static final int F_VOICE = 1 << 5;
	public static final int CLIENT_FEATURES = F_MESSAGES | F_PHOTOS | F_VIDEO | F_COSMETICS | F_HELD;
	public static final int KNOWN_FEATURES = CLIENT_FEATURES | F_VOICE;

	// ---- limites
	/** Maximo de bytes de um quadro no fio (abaixo de 32766, o limite de mensagem de plugin do Bukkit). */
	public static final int MAX_WIRE = 32000;
	/** Corpo maximo de um fragmento. */
	public static final int FRAG_BODY = 30000;
	/** Maximo de uma mensagem logica remontada (estado JSON ou foto). */
	public static final int MAX_LOGICAL = 600_000;
	public static final int MAX_JSON_C2S = 2000;
	public static final int MAX_PHOTO_BYTES = 200_000;
	public static final int PHOTO_CHUNK = 30000;
	public static final int MAX_PHOTO_SIDE = 640;
	public static final int MIN_PHOTO_SIDE = 16;
	public static final int MAX_FRAME_BYTES = 30000;
	public static final int MAX_FRAME_SIDE = 256;

	/** Id de conversa privada: igual no cliente e no servidor. */
	public static String dmId(String a, String b) {
		return a.compareTo(b) < 0 ? "dm:" + a + ":" + b : "dm:" + b + ":" + a;
	}

	// ------------------------------------------------------------------ codificacao
	public static byte[] frame(int type, byte[] body) {
		byte[] out = new byte[body.length + 1];
		out[0] = (byte) type;
		System.arraycopy(body, 0, out, 1, body.length);
		return out;
	}

	public static byte[] hello(int version, int minVersion, int features, String modVersion) {
		return build(type(HELLO), o -> {
			o.writeShort(version);
			o.writeShort(minVersion);
			o.writeInt(features);
			o.writeUTF(clip(modVersion, 32));
		});
	}

	public static byte[] welcome(int negotiated, int features, String impl, String implVersion) {
		return build(type(WELCOME), o -> {
			o.writeShort(negotiated);
			o.writeShort(VERSION);
			o.writeInt(features);
			o.writeUTF(clip(impl, 32));
			o.writeUTF(clip(implVersion, 32));
		});
	}

	public static byte[] incompat(String reason) {
		return build(type(INCOMPAT), o -> {
			o.writeShort(VERSION);
			o.writeShort(MIN_VERSION);
			o.writeUTF(clip(reason, 120));
		});
	}

	public static byte[] json(int type, String json) {
		return frame(type, json.getBytes(StandardCharsets.UTF_8));
	}

	public static byte[] sfx(int kind, int variant) {
		return new byte[] {(byte) SFX, (byte) kind, (byte) variant};
	}

	public static byte[] photoChunk(int idx, byte[] data) {
		byte[] out = new byte[3 + data.length];
		out[0] = (byte) PHOTO_CHUNK_C2S;
		out[1] = (byte) (idx >> 8);
		out[2] = (byte) idx;
		System.arraycopy(data, 0, out, 3, data.length);
		return out;
	}

	public static byte[] photoS2C(String id, byte[] png) {
		return build(type(PHOTO_S2C), o -> {
			o.writeUTF(id);
			o.write(png);
		});
	}

	public static byte[] held(String id, boolean on) {
		return held(id, on, "");
	}

	/** 3.3.0: `look` (id da capa) vai no FIM do corpo; clientes/servidores 3.2 ignoram os bytes a mais. */
	public static byte[] held(String id, boolean on, String look) {
		return build(type(HELD_S2C), o -> {
			o.writeUTF(id);
			o.writeBoolean(on);
			o.writeUTF(look == null ? "" : look);
		});
	}

	/** Divide um quadro maior que MAX_WIRE em quadros FRAG (ou devolve o proprio quadro, se couber). */
	public static List<byte[]> fragment(byte[] frame, int msgId) {
		List<byte[]> out = new ArrayList<>();
		if (frame.length <= MAX_WIRE) {
			out.add(frame);
			return out;
		}
		if (frame.length > MAX_LOGICAL) throw new IllegalArgumentException("mensagem grande demais: " + frame.length);
		int total = (frame.length + FRAG_BODY - 1) / FRAG_BODY;
		for (int i = 0; i < total; i++) {
			int from = i * FRAG_BODY, to = Math.min(frame.length, from + FRAG_BODY);
			byte[] f = new byte[7 + (to - from)];
			f[0] = (byte) FRAG;
			f[1] = (byte) (msgId >> 8);
			f[2] = (byte) msgId;
			f[3] = (byte) (i >> 8);
			f[4] = (byte) i;
			f[5] = (byte) (total >> 8);
			f[6] = (byte) total;
			System.arraycopy(frame, from, f, 7, to - from);
			out.add(f);
		}
		return out;
	}

	/** Remonta fragmentos de UMA mensagem por vez; qualquer incoerencia descarta a mensagem em andamento. */
	public static final class Reassembler {
		private int msgId = -1, total, next;
		private ByteArrayOutputStream buf;

		/** Devolve o quadro completo quando o ultimo fragmento chegar; null enquanto incompleto ou se invalido. */
		public byte[] accept(byte[] frag) {
			if (frag == null || frag.length < 8 || (frag[0] & 255) != FRAG) return null;
			int id = ((frag[1] & 255) << 8) | (frag[2] & 255);
			int idx = ((frag[3] & 255) << 8) | (frag[4] & 255);
			int tot = ((frag[5] & 255) << 8) | (frag[6] & 255);
			int len = frag.length - 7;
			if (tot < 2 || tot > (MAX_LOGICAL + FRAG_BODY - 1) / FRAG_BODY || len > FRAG_BODY || idx >= tot) {
				reset();
				return null;
			}
			if (idx == 0) {
				reset();
				msgId = id;
				total = tot;
				buf = new ByteArrayOutputStream();
			} else if (buf == null || id != msgId || tot != total || idx != next) {
				reset();
				return null;
			}
			if (buf.size() + len > MAX_LOGICAL) {
				reset();
				return null;
			}
			buf.write(frag, 7, len);
			next = idx + 1;
			if (next < total) return null;
			byte[] all = buf.toByteArray();
			reset();
			return all;
		}

		public void reset() {
			msgId = -1;
			total = 0;
			next = 0;
			buf = null;
		}
	}

	// ------------------------------------------------------------------ decodificacao
	public record Hello(int version, int minVersion, int features, String modVersion) {}

	public record Welcome(int version, int serverMax, int features, String impl, String implVersion) {}

	public record Incompat(int serverMax, int serverMin, String reason) {}

	public static Hello parseHello(byte[] f) throws IOException {
		DataInputStream in = body(f, HELLO);
		return new Hello(in.readUnsignedShort(), in.readUnsignedShort(), in.readInt(), readUtf(in, 64));
	}

	public static Welcome parseWelcome(byte[] f) throws IOException {
		DataInputStream in = body(f, WELCOME);
		return new Welcome(in.readUnsignedShort(), in.readUnsignedShort(), in.readInt(), readUtf(in, 64), readUtf(in, 64));
	}

	public static Incompat parseIncompat(byte[] f) throws IOException {
		DataInputStream in = body(f, INCOMPAT);
		return new Incompat(in.readUnsignedShort(), in.readUnsignedShort(), readUtf(in, 240));
	}

	public static String jsonBody(byte[] f) {
		return new String(f, 1, f.length - 1, StandardCharsets.UTF_8);
	}

	public static byte[] bodyBytes(byte[] f) {
		return Arrays.copyOfRange(f, 1, f.length);
	}

	/** Foto S2C: devolve {id, png} ou lanca IOException. */
	public static Object[] parsePhoto(byte[] f) throws IOException {
		DataInputStream in = body(f, PHOTO_S2C);
		String id = readUtf(in, 80);
		byte[] png = in.readAllBytes();
		return new Object[] {id, png};
	}

	public static Object[] parseHeld(byte[] f) throws IOException {
		DataInputStream in = body(f, HELD_S2C);
		String id = readUtf(in, 80);
		boolean on = in.readBoolean();
		String look = "";
		if (in.available() > 0) {
			try {
				look = readUtf(in, 40);
			} catch (IOException e) {
				look = "";   // campo opcional (3.3.0) malformado: ignora so a capa
			}
		}
		return new Object[] {id, on, look};
	}

	public static int type(byte[] f) {
		return f == null || f.length == 0 ? -1 : f[0] & 255;
	}

	/** Escolhe a versao comum, ou -1 se nao houver. */
	public static int negotiate(int clientMax, int clientMin) {
		int v = Math.min(clientMax, VERSION);
		return v >= Math.max(clientMin, MIN_VERSION) ? v : -1;
	}

	// ------------------------------------------------------------------ validacao de imagens
	/** Foto valida: PNG com cabecalho coerente, tamanho em bytes e lados dentro dos limites, terminando em IEND. */
	public static boolean validPhoto(byte[] d) {
		if (d == null || d.length < 40 || d.length > MAX_PHOTO_BYTES) return false;
		int[] s = pngSize(d);
		if (s == null || s[0] < MIN_PHOTO_SIDE || s[1] < MIN_PHOTO_SIDE || s[0] > MAX_PHOTO_SIDE || s[1] > MAX_PHOTO_SIDE) return false;
		byte[] iend = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
		for (int i = 0; i < iend.length; i++) if (d[d.length - iend.length + i] != iend[i]) return false;
		return true;
	}

	/** Le largura e altura do cabecalho PNG sem decodificar a imagem; null se nao for PNG. */
	public static int[] pngSize(byte[] d) {
		if (d == null || d.length < 24) return null;
		byte[] magic = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
		for (int i = 0; i < 8; i++) if (d[i] != magic[i]) return null;
		int w = ((d[16] & 255) << 24) | ((d[17] & 255) << 16) | ((d[18] & 255) << 8) | (d[19] & 255);
		int h = ((d[20] & 255) << 24) | ((d[21] & 255) << 16) | ((d[22] & 255) << 8) | (d[23] & 255);
		return new int[] {w, h};
	}

	public static boolean validFrame(byte[] d) {
		if (d == null || d.length > MAX_FRAME_BYTES) return false;
		int[] s = pngSize(d);
		return s != null && s[0] > 0 && s[1] > 0 && s[0] <= MAX_FRAME_SIDE && s[1] <= MAX_FRAME_SIDE;
	}

	// ------------------------------------------------------------------ utilitarios
	private interface Body {
		void write(DataOutputStream o) throws IOException;
	}

	private static byte[] type(int t) {
		return new byte[] {(byte) t};
	}

	private static byte[] build(byte[] head, Body b) {
		try {
			ByteArrayOutputStream bo = new ByteArrayOutputStream();
			bo.write(head);
			b.write(new DataOutputStream(bo));
			return bo.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static DataInputStream body(byte[] f, int expected) throws IOException {
		if (f == null || f.length < 1 || (f[0] & 255) != expected) throw new IOException("tipo inesperado");
		return new DataInputStream(new ByteArrayInputStream(f, 1, f.length - 1));
	}

	/** readUTF com teto de tamanho (o tamanho declarado no fio e sempre checado antes de alocar). */
	private static String readUtf(DataInputStream in, int max) throws IOException {
		in.mark(2);
		int len = in.readUnsignedShort();
		if (len > max) throw new IOException("texto grande demais");
		in.reset();
		return in.readUTF();
	}

	private static String clip(String s, int n) {
		if (s == null) return "";
		return s.length() <= n ? s : s.substring(0, n);
	}
}
