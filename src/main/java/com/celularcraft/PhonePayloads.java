package com.celularcraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Dois pacotes simples (cliente->servidor e servidor->cliente) que carregam JSON. */
public final class PhonePayloads {
	private PhonePayloads() {}

	public record C2S(String json) implements CustomPacketPayload {
		public static final Type<C2S> TYPE = new Type<>(CelularCraft.id("c2s"));
		public static final StreamCodec<RegistryFriendlyByteBuf, C2S> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(30000), C2S::json, C2S::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record S2C(String json) implements CustomPacketPayload {
		public static final Type<S2C> TYPE = new Type<>(CelularCraft.id("s2c"));
		public static final StreamCodec<RegistryFriendlyByteBuf, S2C> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(500000), S2C::json, S2C::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Efeito sonoro privado (toque / notificacao). kind: 0 = chamada, 1 = mensagem. */
	public record Sfx(int kind, int variant) implements CustomPacketPayload {
		public static final Type<Sfx> TYPE = new Type<>(CelularCraft.id("sfx"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Sfx> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, Sfx::kind, ByteBufCodecs.VAR_INT, Sfx::variant, Sfx::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Quadro de video (PNG pequeno) do cliente para o servidor. */
	public record FrameC2S(byte[] data) implements CustomPacketPayload {
		public static final Type<FrameC2S> TYPE = new Type<>(CelularCraft.id("frame_c2s"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FrameC2S> CODEC =
			StreamCodec.composite(ByteBufCodecs.byteArray(MAX_FRAME_BYTES), FrameC2S::data, FrameC2S::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Quadro de video repassado pelo servidor ao outro jogador da chamada. */
	public record FrameS2C(byte[] data) implements CustomPacketPayload {
		public static final Type<FrameS2C> TYPE = new Type<>(CelularCraft.id("frame_s2c"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FrameS2C> CODEC =
			StreamCodec.composite(ByteBufCodecs.byteArray(MAX_FRAME_BYTES), FrameS2C::data, FrameS2C::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Parte de uma foto (cliente -> servidor). Fotos maiores que um pacote sobem em varias partes, na ordem. */
	public record PhotoC2S(int idx, byte[] data) implements CustomPacketPayload {
		public static final Type<PhotoC2S> TYPE = new Type<>(CelularCraft.id("photo_c2s"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PhotoC2S> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, PhotoC2S::idx, ByteBufCodecs.byteArray(PHOTO_CHUNK), PhotoC2S::data, PhotoC2S::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Foto completa pedida pelo cliente (servidor -> cliente). */
	public record PhotoS2C(String id, byte[] data) implements CustomPacketPayload {
		public static final Type<PhotoS2C> TYPE = new Type<>(CelularCraft.id("photo_s2c"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PhotoS2C> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(40), PhotoS2C::id, ByteBufCodecs.byteArray(MAX_PHOTO_BYTES), PhotoS2C::data, PhotoS2C::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Um jogador sacou (on) ou guardou o celular; so vai para quem tem o mod. */
	public record Held(String id, boolean on) implements CustomPacketPayload {
		public static final Type<Held> TYPE = new Type<>(CelularCraft.id("held"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC =
			StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Held::id, ByteBufCodecs.BOOL, Held::on, Held::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static final int MAX_PHOTO_BYTES = 200_000;
	public static final int PHOTO_CHUNK = 30000;
	public static final int MAX_PHOTO_SIDE = 640;
	public static final int MIN_PHOTO_SIDE = 16;

	/** Foto valida: PNG com cabecalho coerente, tamanho em bytes e lados dentro dos limites, terminando em IEND. */
	public static boolean validPhoto(byte[] d) {
		if (d == null || d.length < 40 || d.length > MAX_PHOTO_BYTES) return false;
		int[] s = pngSize(d);
		if (s == null || s[0] < MIN_PHOTO_SIDE || s[1] < MIN_PHOTO_SIDE || s[0] > MAX_PHOTO_SIDE || s[1] > MAX_PHOTO_SIDE) return false;
		byte[] iend = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
		for (int i = 0; i < iend.length; i++) if (d[d.length - iend.length + i] != iend[i]) return false;
		return true;
	}

	public static final int MAX_FRAME_BYTES = 30000;
	public static final int MAX_FRAME_SIDE = 256;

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
}
