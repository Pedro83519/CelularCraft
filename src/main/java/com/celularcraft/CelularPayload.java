package com.celularcraft;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Unico payload do mod: os bytes do protocolo CelularCraft (ver {@link Protocol}) no canal celularcraft:main.
 * O codec NAO usa prefixo de tamanho: o payload e "todos os bytes restantes", exatamente o que um plugin Paper
 * recebe em onPluginMessageReceived. Assim os dois lados falam o mesmo formato no fio.
 */
public record CelularPayload(byte[] data) implements CustomPacketPayload {
	public static final Type<CelularPayload> TYPE = new Type<>(CelularCraft.id(Protocol.PATH));

	/** Mesmo padrao do proprio Fabric API (RegistrationPayload): escrita como metodo do payload, leitura estatica. */
	public static final StreamCodec<FriendlyByteBuf, CelularPayload> CODEC = CustomPacketPayload.codec(CelularPayload::write, CelularPayload::read);

	private void write(FriendlyByteBuf buf) {
		buf.writeBytes(data);
	}

	private static CelularPayload read(FriendlyByteBuf buf) {
		int n = buf.readableBytes();
		if (n > Protocol.MAX_WIRE) {
			buf.skipBytes(n);
			return new CelularPayload(new byte[0]);   // grande demais: quadros vazios sao descartados por quem recebe
		}
		byte[] b = new byte[n];
		buf.readBytes(b);
		return new CelularPayload(b);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
