package com.celularcraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chamadas em servidores SEM o CelularCraft: a sinalizacao viaja em mensagens privadas (/msg) com um codigo curto
 * ("CC1:R:0"), que o mod de quem recebe reconhece e esconde do chat. NAO ha audio privado (isso exige o servidor: o Simple Voice
 * Chat so cria canais privados pelo lado do servidor) nem quadros do mundo (1a pessoa); a videochamada mostra o personagem
 * (2a/3a pessoa), desenhado no cliente de quem assiste.
 *
 * Codigo puro (sem Minecraft): o que sai para o chat e o que a tela mostra passam por {@link Out} e {@link #toJson}.
 */
public final class LocalCall {
	/** Saidas da maquina de estados. */
	public interface Out {
		/** Envia o codigo como /msg para o jogador. */
		void whisper(String peer, String code);

		/** Avisa o jogador (barra de notificacao do celular). */
		void notice(String text);
	}

	public enum Kind { RING, ACCEPT, END, BUSY, CAM }

	public record Wire(Kind kind, boolean flag) {}

	public record Hist(String peer, String dir, boolean ok, boolean video, int dur, long ts) {}

	public static final long RING_MS = 30_000;
	private static final String PREFIX = "CC1:";

	// ------------------------------------------------------------ fio
	public static String encode(Kind k, boolean flag) {
		return PREFIX + switch (k) {
			case RING -> "R:" + (flag ? 1 : 0);
			case ACCEPT -> "A";
			case END -> "E";
			case BUSY -> "B";
			case CAM -> "C:" + (flag ? 1 : 0);
		};
	}

	/** null se o texto nao e um codigo de chamada. Aceita so o formato exato (um jogador nao forja outra coisa por acidente). */
	public static Wire decode(String body) {
		if (body == null) return null;
		String b = body.trim();
		if (!b.startsWith(PREFIX) || b.length() > 12) return null;
		return switch (b.substring(PREFIX.length()).toUpperCase(Locale.ROOT)) {
			case "R:0" -> new Wire(Kind.RING, false);
			case "R:1" -> new Wire(Kind.RING, true);
			case "A" -> new Wire(Kind.ACCEPT, false);
			case "E" -> new Wire(Kind.END, false);
			case "B" -> new Wire(Kind.BUSY, false);
			case "C:0" -> new Wire(Kind.CAM, false);
			case "C:1" -> new Wire(Kind.CAM, true);
			default -> null;
		};
	}

	// ------------------------------------------------------------ estado
	private final Out out;
	private String peer = "";
	private boolean video, outgoing, active, mute, cam, pcam;
	private long ringAt, activeAt;
	private final List<Hist> hist = new ArrayList<>();
	private int version;

	public LocalCall(Out out) {
		this.out = out;
	}

	public boolean inCall() {
		return !peer.isEmpty();
	}

	public String peer() {
		return peer;
	}

	public boolean active() {
		return active;
	}

	public int version() {
		return version;
	}

	public List<Hist> history() {
		return hist;
	}

	/** Liga para `to`. Falha (com aviso) se ja ha uma chamada. */
	public boolean dial(String to, boolean video, long now) {
		if (to == null || to.isBlank()) return false;
		if (inCall()) {
			out.notice("Voce ja esta em uma chamada");
			return false;
		}
		peer = to;
		this.video = video;
		outgoing = true;
		active = false;
		mute = false;
		cam = false;
		pcam = false;
		ringAt = now;
		out.whisper(to, encode(Kind.RING, video));
		version++;
		return true;
	}

	/** Codigo recebido de `from` (ja confirmado como jogador online pelo chamador). */
	public void onWire(String from, Wire w, long now) {
		switch (w.kind()) {
			case RING -> {
				if (inCall()) {
					if (!from.equals(peer)) out.whisper(from, encode(Kind.BUSY, false));
					return;
				}
				peer = from;
				video = w.flag();
				outgoing = false;
				active = false;
				mute = false;
				cam = false;
				pcam = false;
				ringAt = now;
				version++;
			}
			case ACCEPT -> {
				if (inCall() && outgoing && !active && from.equals(peer)) {
					active = true;
					activeAt = now;
					version++;
				}
			}
			case END -> {
				if (inCall() && from.equals(peer)) finish(now, false);
			}
			case BUSY -> {
				if (inCall() && outgoing && !active && from.equals(peer)) {
					out.notice(from + " esta em outra chamada");
					finish(now, false);
				}
			}
			case CAM -> {
				if (inCall() && active && from.equals(peer)) {
					pcam = w.flag();
					version++;
				}
			}
		}
	}

	public void accept(long now) {
		if (!inCall() || outgoing || active) return;
		active = true;
		activeAt = now;
		out.whisper(peer, encode(Kind.ACCEPT, false));
		version++;
	}

	/** Desliga, recusa ou cancela (o outro lado recebe o aviso). */
	public void end(long now) {
		if (!inCall()) return;
		out.whisper(peer, encode(Kind.END, false));
		finish(now, true);
	}

	public void toggleMute() {
		if (!inCall()) return;
		mute = !mute;
		version++;
	}

	public void toggleCam() {
		if (!inCall() || !active || !video) return;
		cam = !cam;
		out.whisper(peer, encode(Kind.CAM, cam));
		version++;
	}

	/** Chamado a cada tick: a chamada que toca ha mais de 30 s termina sozinha. Devolve true se algo mudou. */
	public boolean tick(long now) {
		if (inCall() && !active && now - ringAt >= RING_MS) {
			if (outgoing) out.whisper(peer, encode(Kind.END, false));
			out.notice(outgoing ? peer + " nao atendeu" : "Chamada perdida de " + peer);
			finish(now, false);
			return true;
		}
		return false;
	}

	/** O outro lado saiu do servidor: encerra a chamada sem mandar nada. */
	public void drop(long now) {
		if (inCall()) finish(now, false);
	}

	private void finish(long now, boolean byMe) {
		int dur = active ? (int) Math.max(0, (now - activeAt) / 1000) : 0;
		hist.add(0, new Hist(peer, outgoing ? "out" : "in", active, video, dur, now));
		while (hist.size() > 50) hist.remove(hist.size() - 1);
		peer = "";
		active = false;
		outgoing = false;
		cam = false;
		pcam = false;
		version++;
	}

	// ------------------------------------------------------------ para a interface (mesmo formato do servidor)
	public JsonObject callJson(long now) {
		if (!inCall()) return null;
		JsonObject j = new JsonObject();
		j.addProperty("with", peer);
		j.addProperty("name", peer);
		j.addProperty("video", video);
		j.addProperty("s", active ? "active" : outgoing ? "out" : "in");
		j.addProperty("dur", active ? (int) Math.max(0, (now - activeAt) / 1000) : 0);
		j.addProperty("mute", mute);
		j.addProperty("cam", cam);
		j.addProperty("pcam", pcam);
		j.addProperty("pv", 3);       // so existem a 2a e a 3a pessoa (sem quadros do mundo)
		j.addProperty("local", true);
		return j;
	}

	public JsonArray histJson() {
		JsonArray a = new JsonArray();
		for (Hist h : hist) {
			JsonObject j = new JsonObject();
			j.addProperty("peer", h.peer());
			j.addProperty("name", h.peer());
			j.addProperty("video", h.video());
			j.addProperty("dir", h.dir());
			j.addProperty("ok", h.ok());
			j.addProperty("dur", h.dur());
			j.addProperty("ts", h.ts());
			a.add(j);
		}
		return a;
	}
}
