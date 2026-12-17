package com.celularcraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Estruturas salvas no mundo (celularcraft/data.json). */
public final class PhoneData {
	private PhoneData() {}

	public static class Msg {
		public String from;    // uuid
		public String text;
		public int frames;     // >0 = mensagem de audio
		public String audio;   // id do arquivo de audio
		public long ts;        // epoch ms
		public String photo;   // id da foto (arquivo photos/<id>.png no mundo), se for mensagem de foto
		public String kind;    // null = texto; "loc" = localizacao; "prof" = cartao de perfil
	}

	public static class Conv {
		public String id;
		public String name;    // so grupos
		public boolean group;
		public List<String> members = new ArrayList<>();
		public List<Msg> msgs = new ArrayList<>();
		public long last;
		public int total;      // total de mensagens ja enviadas (so cresce)
	}

	public static class Settings {
		public int theme = 0;       // 0..3
		public int wallpaper = 0;   // 0..3
		public int tone = 0;        // toque de chamada 0..2
		public int msgSound = 0;    // som de mensagem 0..2
		public boolean notif = true;
		public boolean ring = true;
		public boolean dnd = false;
		public boolean fx = true;   // mostrar os efeitos dos meus cosmeticos para os outros
		/** Quem pode me enviar fotos: 0 = todos, 1 = so quem ja me escreveu (padrao), 2 = ninguem. */
		public int photos = 1;
		public String bio = "";     // frase do perfil (ate 40 caracteres, saneada no servidor)
		public int banner = 0;      // cor do perfil 0..7
		public List<String> blocked = new ArrayList<>();   // quem nao pode me enviar DM, foto nem ligar
		public List<String> muted = new ArrayList<>();   // contatos silenciados (ids)
	}

	public static class CallLog {
		public String peer;
		public boolean video;
		public boolean ok;     // foi atendida
		public String dir;     // "out" ou "in"
		public long ts;
		public int dur;        // segundos
	}

	public static class Data {
		public Map<String, String> names = new LinkedHashMap<>();
		public List<Conv> convs = new ArrayList<>();
		public Map<String, Settings> settings = new HashMap<>();
		public Map<String, List<CallLog>> history = new HashMap<>();
		public List<String> gifted = new ArrayList<>();
		/** Cosmeticos equipados: uuid -> (posicao -> id do item). Pode ser null em mundos antigos. */
		public Map<String, Map<String, String>> equipped = new HashMap<>();
	}
}
