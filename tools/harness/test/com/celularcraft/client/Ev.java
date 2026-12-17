package com.celularcraft.client;

import com.celularcraft.Protocol;

/** Eventos que um cliente com o mod recebeu do servidor (decodificados por ClientProtocol). So para testes. */
public final class Ev {
	private Ev() {}
	public record Welcome(Protocol.Welcome w) {}
	public record Incompat(Protocol.Incompat i) {}
	public record State(String json) {}
	public record Sfx(int kind, int variant) {}
	public record Frame(byte[] data) {}
	public record Photo(String id, byte[] data) {}
	public record Held(String id, boolean on) {}
}
