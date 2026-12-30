package com.celularcraft.client;

import com.google.gson.JsonObject;

import java.util.*;

import net.minecraft.network.chat.Component;
import com.celularcraft.CelularCraft;

import static com.celularcraft.client.Harness.*;

/** 3.3.0 rev9: mensagens no celular (WhisperParser), chamadas sem plugin (LocalCall + LocalPhone) e vistas 1a/2a/3a (CallView). */
public class Rev9Harness {
	static Component inc(String from, String body) {
		return Component.translatable("commands.message.display.incoming", Component.literal(from), Component.literal(body));
	}

	static List<String> cmds() { return mc().conn.commands; }
	static boolean sentCmd(String c) { return cmds().contains(c); }
	static JsonObject call() { return ClientState.state.has("call") ? ClientState.state.getAsJsonObject("call") : null; }

	static void run() throws Exception {
		System.out.println("== rev9: WhisperParser ==");
		WhisperParser.Parsed p = WhisperParser.parse("[Bob -> me] oi tudo bem?", "Alice");
		check("Essentials: [Bob -> me] texto", p != null && p.incoming() && p.other().equals("Bob") && p.body().equals("oi tudo bem?"));
		p = WhisperParser.parse("[me -> Bob] oi", "Alice");
		check("Essentials: [me -> Bob] e envio", p != null && !p.incoming() && p.other().equals("Bob"));
		p = WhisperParser.parse("\u00a7e[\u00a7aBob\u00a7e -> \u00a7aeu\u00a7e] \u00a7fola", "Alice");
		check("codigos de cor sao ignorados; 'eu' conta como voce", p != null && p.incoming() && p.other().equals("Bob") && p.body().equals("ola"));
		p = WhisperParser.parse("[Alice \u2192 Bob] x", "Alice");
		check("seta unicode; meu nome a esquerda = envio", p != null && !p.incoming() && p.other().equals("Bob"));
		p = WhisperParser.parse("Bob whispers to you: psiu", "Alice");
		check("'X whispers to you:'", p != null && p.incoming() && p.body().equals("psiu"));
		p = WhisperParser.parse("You whisper to Bob: psiu", "Alice");
		check("'You whisper to X:'", p != null && !p.incoming());
		p = WhisperParser.parse("From Bob: oi", "Alice");
		check("'From X:'", p != null && p.incoming());
		p = WhisperParser.parse("De Bob: oi", "Alice");
		check("'De X:' (pt)", p != null && p.incoming());
		p = WhisperParser.parse("Para Bob: oi", "Alice");
		check("'Para X:' e envio", p != null && !p.incoming());
		check("[Bob -> Carol] (entre outros) nao e meu", WhisperParser.parse("[Bob -> Carol] oi", "Alice") == null);
		check("chat comum nao e mensagem privada", WhisperParser.parse("<Bob> oi", "Alice") == null && WhisperParser.parse("Bob: oi", "Alice") == null
			&& WhisperParser.parse("", "Alice") == null && WhisperParser.parse(null, "Alice") == null);
		check("nome invalido (espacos/simbolos) e rejeitado", WhisperParser.parse("From Bob the Great: oi", "Alice") == null
			&& WhisperParser.parse("[Bob! -> me] oi", "Alice") == null);
		check("texto enorme e ignorado", WhisperParser.parse("[Bob -> me] " + "x".repeat(500), "Alice") == null);

		System.out.println("== rev9: LocalCall (maquina de estados e codigo no fio) ==");
		check("codec: ida e volta de todos os codigos", LocalCall.decode(LocalCall.encode(LocalCall.Kind.RING, true)).equals(new LocalCall.Wire(LocalCall.Kind.RING, true))
			&& LocalCall.decode(LocalCall.encode(LocalCall.Kind.RING, false)).flag() == false
			&& LocalCall.decode(LocalCall.encode(LocalCall.Kind.CAM, true)).kind() == LocalCall.Kind.CAM
			&& LocalCall.decode("CC1:A").kind() == LocalCall.Kind.ACCEPT && LocalCall.decode("CC1:E").kind() == LocalCall.Kind.END && LocalCall.decode("CC1:B").kind() == LocalCall.Kind.BUSY);
		check("codec: texto comum, codigo desconhecido ou com sobra nao e chamada", LocalCall.decode("oi") == null && LocalCall.decode("CC1:X") == null
			&& LocalCall.decode("CC1:R:2") == null && LocalCall.decode("CC1:A e mais texto") == null && LocalCall.decode(null) == null && LocalCall.decode("CC2:A") == null);
		List<String> sent = new ArrayList<>(), notes = new ArrayList<>();
		LocalCall.Out out = new LocalCall.Out() {
			public void whisper(String peer, String code) { sent.add(peer + ">" + code); }
			public void notice(String text) { notes.add(text); }
		};
		LocalCall a = new LocalCall(out), b = new LocalCall(out);
		long t = 1_000_000;
		check("discar manda CC1:R", a.dial("Bob", true, t) && sent.contains("Bob>CC1:R:1") && a.inCall() && !a.active());
		JsonObject j = a.callJson(t);
		check("JSON de quem liga: s=out, video, with=nome, pv=3 (sem quadros do mundo)", j.get("s").getAsString().equals("out") && j.get("video").getAsBoolean()
			&& j.get("with").getAsString().equals("Bob") && j.get("pv").getAsInt() == 3 && !j.get("cam").getAsBoolean());
		check("nao liga duas vezes", !a.dial("Carol", false, t) && !notes.isEmpty());
		b.onWire("Alice", LocalCall.decode("CC1:R:1"), t);
		check("quem recebe: s=in", b.callJson(t).get("s").getAsString().equals("in") && b.callJson(t).get("video").getAsBoolean());
		b.accept(t + 1000);
		check("atender manda CC1:A e fica ativo", sent.contains("Alice>CC1:A") && b.active());
		a.onWire("Bob", LocalCall.decode("CC1:A"), t + 1000);
		check("quem ligou ve ativo", a.active() && a.callJson(t + 6000).get("dur").getAsInt() == 5);
		a.toggleCam();
		check("camera: manda CC1:C:1 e o outro ve pcam", sent.contains("Bob>CC1:C:1") && a.callJson(t + 2000).get("cam").getAsBoolean());
		b.onWire("Alice", LocalCall.decode("CC1:C:1"), t + 2000);
		check("pcam no outro lado", b.callJson(t + 2000).get("pcam").getAsBoolean());
		a.toggleMute();
		check("mute local", a.callJson(t + 2000).get("mute").getAsBoolean());
		b.onWire("Mallory", LocalCall.decode("CC1:E"), t + 3000);
		check("fim vindo de outra pessoa nao derruba a chamada", b.inCall());
		b.onWire("Mallory", LocalCall.decode("CC1:R:0"), t + 3000);
		check("segunda chamada durante outra: responde ocupado", sent.contains("Mallory>CC1:B") && b.peer().equals("Alice"));
		a.end(t + 9000);
		check("desligar manda CC1:E e grava historico (ok, 8 s)", sent.contains("Bob>CC1:E") && !a.inCall() && a.history().size() == 1 && a.history().get(0).ok() && a.history().get(0).dur() == 8);
		b.onWire("Alice", LocalCall.decode("CC1:E"), t + 9000);
		check("o outro lado encerra e registra", !b.inCall() && b.history().get(0).dir().equals("in") && b.history().get(0).ok());
		check("hist em JSON no formato do servidor", a.histJson().get(0).getAsJsonObject().has("peer") && a.histJson().get(0).getAsJsonObject().get("dir").getAsString().equals("out"));
		// sem resposta
		sent.clear(); notes.clear();
		LocalCall c = new LocalCall(out);
		c.dial("Bob", false, t);
		check("nao toca para sempre: antes de 30 s continua", !c.tick(t + 29_000) && c.inCall());
		check("apos 30 s sem resposta: cancela, avisa o outro e registra 'sem resposta'", c.tick(t + 30_000) && !c.inCall() && sent.contains("Bob>CC1:E")
			&& !c.history().get(0).ok() && notes.stream().anyMatch(s -> s.contains("nao atendeu")));
		LocalCall d = new LocalCall(out);
		d.onWire("Bob", LocalCall.decode("CC1:R:0"), t);
		sent.clear();
		check("chamada recebida e perdida apos 30 s (sem mandar nada)", d.tick(t + 30_000) && !d.inCall() && sent.isEmpty() && d.history().get(0).dir().equals("in") && !d.history().get(0).ok());
		LocalCall e = new LocalCall(out);
		e.dial("Bob", false, t);
		e.onWire("Bob", LocalCall.decode("CC1:B"), t + 500);
		check("ocupado encerra a ligacao", !e.inCall() && notes.stream().anyMatch(s -> s.contains("outra chamada")));
		LocalCall f = new LocalCall(out);
		f.dial("Bob", false, t);
		f.onWire("Zed", LocalCall.decode("CC1:A"), t);
		check("aceite de quem nao foi chamado e ignorado", !f.active());
		f.drop(t + 10);
		check("drop (outro saiu do servidor) encerra", !f.inCall());
		LocalCall g = new LocalCall(out);
		g.dial("Bob", false, t);
		g.toggleCam();
		check("voz: camera nao liga", !g.callJson(t).get("cam").getAsBoolean());

		System.out.println("== rev9: CallView (vista escolhida por quem assiste) ==");
		check("com plugin: 1, 2 e 3 valem", CallView.effective(1, true) == 1 && CallView.effective(2, true) == 2 && CallView.effective(3, true) == 3);
		check("sem plugin: 1a pessoa cai na 3a", CallView.effective(1, false) == 3 && CallView.effective(2, false) == 2);
		check("valores fora da faixa sao limitados", CallView.effective(0, true) == 1 && CallView.effective(9, true) == 3);
		check("botao cicla 1->2->3->1 com plugin", CallView.next(1, true) == 2 && CallView.next(2, true) == 3 && CallView.next(3, true) == 1);
		check("botao sem plugin pula a 1a pessoa (2<->3)", CallView.next(3, false) == 2 && CallView.next(2, false) == 3 && CallView.next(1, false) == 2);
		check("pv ausente = 3 (ninguem envia quadros)", CallView.theirs(J("{}")) == 3 && CallView.theirs(null) == 3 && CallView.theirs(J("{\"pv\":1}")) == 1 && CallView.theirs(J("{\"pv\":7}")) == 3);
		check("nomes das vistas", CallView.name(1).startsWith("1a") && CallView.name(2).contains("costas") && CallView.name(3).contains("frente"));

		System.out.println("== rev9: LocalPhone (mensagens no celular + chamadas sem plugin) ==");
		newConnection("sem.plugin.net", "Alice");
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob", "Carol"));
		ServerSupport.onJoin();
		ticks(110);
		check("modo local ativo", LocalPhone.active());
		Toasts.LOG.clear();
		mc().player.notices.clear();
		check("whisper [Bob -> me] de plugin vai para o celular e some do chat", LocalPhone.onGameMessage(Component.literal("[Bob -> me] oi pelo essentials"))
			&& Toasts.LOG.contains("Bob|oi pelo essentials") && mc().player.notices.isEmpty()
			&& ClientState.state.getAsJsonArray("convs").toString().contains("oi pelo essentials"));
		check("o mesmo formato de alguem que NAO esta no servidor fica no chat (nao e engolido)", !LocalPhone.onGameMessage(Component.literal("[Mallory -> me] spam")));
		check("anuncio comum com 'De X:' de quem nao e jogador nao e consumido", !LocalPhone.onGameMessage(Component.literal("De Servidor: reinicia em 5 min")));
		check("chat de jogador continua no chat", !LocalPhone.onGameMessage(Component.literal("<Bob> oi")));
		LocalPhone.handle(J("{\"a\":\"msg\",\"c\":\"" + CelularCraft.dmId("Alice", "Bob") + "\",\"t\":\"resposta\"}"));
		check("eco do envio em formato de plugin ('[me -> Bob]') tambem some", LocalPhone.onGameMessage(Component.literal("[me -> Bob] resposta")));
		Thread.sleep(5100);
		check("eco sem envio recente nao e engolido", !LocalPhone.onGameMessage(Component.literal("[me -> Bob] fantasma")));
		// dnd/mute: sem aviso, mas guarda
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":true}"));
		Toasts.LOG.clear();
		check("nao perturbe: consome e guarda sem aviso", LocalPhone.onGameMessage(inc("Bob", "quieto")) && Toasts.LOG.isEmpty());
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":false}"));

		cmds().clear();
		LocalPhone.handle(J("{\"a\":\"call\",\"to\":\"Bob\",\"v\":true}"));
		check("ligar manda '/msg Bob CC1:R:1' e a tela mostra chamando", sentCmd("msg Bob CC1:R:1") && call() != null && call().get("s").getAsString().equals("out")
			&& call().get("name").getAsString().equals("Bob") && call().get("video").getAsBoolean());
		check("aviso unico sobre quem nao tem o mod", Toasts.LOG.stream().anyMatch(s -> s.startsWith("Sem plugin")));
		check("eco do codigo enviado some do chat", LocalPhone.onGameMessage(Component.translatable("commands.message.display.outgoing", Component.literal("Bob"), Component.literal("CC1:R:1"))));
		check("Bob atende: chamada ativa (e o codigo nao aparece no chat)", LocalPhone.onGameMessage(inc("Bob", "CC1:A")) && call().get("s").getAsString().equals("active"));
		LocalPhone.handle(J("{\"a\":\"cam\"}"));
		check("camera manda CC1:C:1", sentCmd("msg Bob CC1:C:1") && call().get("cam").getAsBoolean());
		check("Bob liga a camera: pcam", LocalPhone.onGameMessage(inc("Bob", "CC1:C:1")) && call().get("pcam").getAsBoolean());
		LocalPhone.handle(J("{\"a\":\"pview\",\"v\":1}"));
		check("pview no modo local e ignorado sem erro (sem quadros)", call() != null && call().get("pv").getAsInt() == 3);
		check("outra pessoa ligando durante a chamada recebe ocupado", LocalPhone.onGameMessage(inc("Carol", "CC1:R:0")) && sentCmd("msg Carol CC1:B") && call().get("name").getAsString().equals("Bob"));
		LocalPhone.handle(J("{\"a\":\"end\"}"));
		check("desligar manda CC1:E e entra no historico", sentCmd("msg Bob CC1:E") && call() == null && ClientState.state.getAsJsonArray("hist").size() == 1
			&& ClientState.state.getAsJsonArray("hist").get(0).getAsJsonObject().get("ok").getAsBoolean());
		check("codigo de chamada de quem NAO esta online nao e engolido", !LocalPhone.onGameMessage(Component.literal("[Mallory -> me] CC1:R:0")));
		// recebida
		PhoneHud.out = false;
		cmds().clear();
		check("Carol liga: consumido, chamada 'in' e celular da mao sobe", LocalPhone.onGameMessage(inc("Carol", "CC1:R:0")) && call() != null
			&& call().get("s").getAsString().equals("in") && ClientState.ringingIn() && PhoneHud.out);
		LocalPhone.handle(J("{\"a\":\"accept\"}"));
		check("atender manda CC1:A", sentCmd("msg Carol CC1:A") && call().get("s").getAsString().equals("active"));
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob"));
		LocalPhone.tick(mc());
		check("outro lado saiu do servidor: chamada encerrada", call() == null);
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob", "Carol"));
		// DND recusa
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":true}"));
		cmds().clear();
		check("nao perturbe: ligacao recebida responde ocupado e nao toca", LocalPhone.onGameMessage(inc("Bob", "CC1:R:0")) && sentCmd("msg Bob CC1:B") && call() == null);
		LocalPhone.handle(J("{\"a\":\"set\",\"k\":\"dnd\",\"v\":false}"));
		// ligar para quem nao esta online
		cmds().clear();
		LocalPhone.handle(J("{\"a\":\"call\",\"to\":\"Fantasma\",\"v\":false}"));
		check("ligar para quem nao esta online: nada e enviado", cmds().isEmpty() && call() == null);
		// limite de frequencia
		newConnection("flood.net", "Alice");
		mc().conn.online = new ArrayList<>(List.of("Alice", "Bob", "Carol"));
		ServerSupport.onJoin();
		ticks(110);
		LocalPhone.handle(J("{\"a\":\"call\",\"to\":\"Bob\",\"v\":false}"));
		cmds().clear();
		for (int i = 0; i < 30; i++) LocalPhone.onGameMessage(inc("Carol", "CC1:R:0"));
		long wire = cmds().stream().filter(s -> s.contains(" CC1:")).count();
		check("inundacao de ligacoes nao inunda o chat do servidor (<= 6 codigos / 10 s)", wire <= 5 && wire >= 1);
		// o app de chamadas e o botao aparecem no modo local
		System.out.println("   (rev9) pronto");
	}
}
