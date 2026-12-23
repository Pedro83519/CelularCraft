package com.celularcraft.client;

import java.util.List;

/** 3.3.0 rev8: o celular da mao e o unico celular - chamadas e mensagens aparecem na tela 3D dele. Codigo puro. */
public class HandPhoneHarness {
	static void check(String n, boolean ok) {
		Harness.check(n, ok);
	}

	static Pix draw(ScreenFace.Model m) {
		Pix p = new Pix(ScreenFace.W, ScreenFace.H);
		ScreenFace.render(p, m, 0);
		return p;
	}

	static ScreenFace.Model call(String... lines) {
		ScreenFace.Model m = new ScreenFace.Model();
		m.kind = "CALL";
		m.accent = 0xFF3B82F6;
		m.clock = "12:00";
		m.lines.addAll(List.of(lines));
		return m;
	}

	public static void run() {
		System.out.println("== 3.3.0 rev8: chamadas e mensagens na tela do celular da mao ==");
		long t0 = 1_000_000L;

		// ---- aviso de mensagem (HandNotice)
		HandNotice.clear();
		check("sem aviso no inicio", !HandNotice.active(t0) && HandNotice.title(t0).isEmpty());
		int s0 = HandNotice.stamp(t0);
		HandNotice.set("Steve", "oi, tudo bem?", t0);
		check("aviso ativo com remetente e previa", HandNotice.active(t0 + 10) && HandNotice.title(t0 + 10).equals("Steve") && HandNotice.body(t0 + 10).equals("oi, tudo bem?"));
		int s1 = HandNotice.stamp(t0 + 10);
		check("o carimbo muda quando chega aviso (tela 3D redesenha)", s1 != s0);
		check("aviso ainda ativo perto do fim", HandNotice.active(t0 + HandNotice.LIFE_MS - 1));
		check("aviso expira depois de 5 s e o carimbo muda (tela 3D redesenha)", !HandNotice.active(t0 + HandNotice.LIFE_MS) && HandNotice.stamp(t0 + HandNotice.LIFE_MS) != s1 && HandNotice.title(t0 + HandNotice.LIFE_MS).isEmpty());
		HandNotice.set(null, null, t0);
		check("aviso nulo nao quebra e fica inativo", !HandNotice.active(t0));
		HandNotice.set("A", "b", t0);
		HandNotice.clear();
		check("clear apaga o aviso", !HandNotice.active(t0));

		// ---- tela de chamada
		Pix in = draw(call("Alex", "Chamada recebida", "", "", "[Y] Atender", "[U] Recusar"));
		int py = ScreenFace.H - 20 - 32;
		check("chamada recebida: botao verde (atender) e vermelho (recusar) desenhados", in.px[(py + 6) * ScreenFace.W + 10] == 0xFF34C759 && in.px[(py + 16 + 6) * ScreenFace.W + 10] == 0xFFFF453A);
		Pix act = draw(call("Alex", "Em chamada", "01:23", "Microfone mudo", "", "[U] Desligar"));
		int py2 = ScreenFace.H - 20 - 16;
		check("em chamada: so o botao vermelho (desligar), sem o verde", act.px[(py2 + 6) * ScreenFace.W + 10] == 0xFFFF453A && act.px[(py2 - 10 + 6) * ScreenFace.W + 10] != 0xFF34C759);
		Pix noTimer = draw(call("Alex", "Em chamada", "", "", "", "[U] Desligar"));
		check("o cronometro e o aviso 'Microfone mudo' aparecem na tela", !java.util.Arrays.equals(act.px, noTimer.px));
		Pix t1 = draw(call("Alex", "Em chamada", "01:23", "", "", "[U] Desligar")), t2 = draw(call("Alex", "Em chamada", "01:24", "", "", "[U] Desligar"));
		check("o cronometro muda a cada segundo (imagem diferente)", !java.util.Arrays.equals(t1.px, t2.px));
		boolean ok = true;
		try {
			draw(call());
			draw(call("Um nome gigantesco que nao cabe na tela do celular 3D de jeito nenhum", "Estado muito comprido tambem nao cabe", "99:99:99", "aviso enorme enorme enorme enorme", "[Left Shift] Atender chamada", "[Right Control] Desligar chamada"));
			draw(call(""));
		} catch (Exception e) {
			ok = false;
		}
		check("tela de chamada com linhas vazias/longas/ausentes nao lanca excecao", ok);

		// ---- faixa de mensagem nova
		ScreenFace.Model l = new ScreenFace.Model();
		l.kind = "LIST";
		l.title = "Conversas";
		l.accent = 0xFF3B82F6;
		l.clock = "12:00";
		l.empty = "Nenhuma conversa ainda";
		Pix semAviso = draw(l);
		l.noticeTitle = "Steve";
		l.noticeBody = "vamos minerar?";
		Pix comAviso = draw(l);
		check("faixa de mensagem nova aparece no topo da tela", !java.util.Arrays.equals(semAviso.px, comAviso.px));
		int stripe = comAviso.px[(12 + 12) * ScreenFace.W + 3];
		check("faixa tem a barra azul de destaque", (stripe & 255) > 200 && ((stripe >> 16) & 255) < 60);
		ScreenFace.Model h = new ScreenFace.Model();
		h.kind = "HOME";
		h.clock = "12:00";
		h.noticeTitle = "Alex";
		h.noticeBody = "ligue pra mim";
		ScreenFace.Model h2 = new ScreenFace.Model();
		h2.kind = "HOME";
		h2.clock = "12:00";
		check("faixa tambem aparece na tela inicial e em chamada", !java.util.Arrays.equals(draw(h).px, draw(h2).px));
		ScreenFace.Model cn = call("Alex", "Em chamada", "00:05", "", "", "[U] Desligar");
		Pix cA = draw(cn);
		cn.noticeTitle = "Steve";
		cn.noticeBody = "oi";
		check("mensagem durante uma chamada aparece sem esconder os botoes", !java.util.Arrays.equals(cA.px, draw(cn).px) && draw(cn).px[(py2 + 6) * ScreenFace.W + 10] == 0xFFFF453A);
	}
}
