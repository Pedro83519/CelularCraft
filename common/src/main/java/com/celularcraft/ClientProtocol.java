package com.celularcraft;

import java.io.IOException;

/**
 * Lado cliente do protocolo (sem classes do Minecraft): remonta fragmentos, valida e despacha cada quadro do servidor
 * para um {@link Listener}. Usado pelo mod Fabric e pelos testes (que ligam cliente e servidor em memoria).
 */
public final class ClientProtocol {
	public interface Listener {
		void welcome(Protocol.Welcome w);

		void incompat(Protocol.Incompat i);

		void json(String json);

		void sfx(int kind, int variant);

		void frame(byte[] png);

		void photo(String id, byte[] png);

		void held(String id, boolean on);

		/** 3.3.0: com a capa do celular (vazia = padrao). Por padrao delega ao metodo antigo. */
		default void held(String id, boolean on, String look) {
			held(id, on);
		}
	}

	private final Protocol.Reassembler reassembler = new Protocol.Reassembler();
	/** Quadros descartados por serem invalidos (diagnostico/testes). */
	public int dropped;

	public void reset() {
		reassembler.reset();
	}

	public void receive(byte[] f, Listener l) {
		try {
			if (f == null || f.length < 1 || f.length > Protocol.MAX_WIRE) {
				dropped++;
				return;
			}
			if (Protocol.type(f) == Protocol.FRAG) {
				byte[] whole = reassembler.accept(f);
				if (whole == null) return;
				f = whole;
				if (Protocol.type(f) == Protocol.FRAG) {   // fragmento dentro de fragmento nao existe
					dropped++;
					return;
				}
				dispatch(f, l);
				return;
			}
			dispatch(f, l);
		} catch (IOException | RuntimeException e) {
			dropped++;
		}
	}

	private void dispatch(byte[] f, Listener l) throws IOException {
		switch (Protocol.type(f)) {
			case Protocol.WELCOME -> l.welcome(Protocol.parseWelcome(f));
			case Protocol.INCOMPAT -> l.incompat(Protocol.parseIncompat(f));
			case Protocol.JSON_S2C -> l.json(Protocol.jsonBody(f));
			case Protocol.SFX -> {
				if (f.length < 3) throw new IOException("sfx curto");
				l.sfx(f[1] & 255, f[2] & 255);
			}
			case Protocol.FRAME_S2C -> {
				byte[] png = Protocol.bodyBytes(f);
				if (Protocol.validFrame(png)) l.frame(png);
				else dropped++;
			}
			case Protocol.PHOTO_S2C -> {
				Object[] o = Protocol.parsePhoto(f);
				String id = (String) o[0];
				byte[] png = (byte[]) o[1];
				if (id.length() <= 40 && Protocol.validPhoto(png)) l.photo(id, png);
				else dropped++;
			}
			case Protocol.HELD_S2C -> {
				Object[] o = Protocol.parseHeld(f);
				String id = (String) o[0];
				if (id.length() <= 40) l.held(id, (Boolean) o[1], (String) o[2]);
				else dropped++;
			}
			default -> dropped++;   // tipo desconhecido (protocolo mais novo): ignora, nunca falha
		}
	}
}
