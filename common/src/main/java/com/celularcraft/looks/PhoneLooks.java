package com.celularcraft.looks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Catalogo de "looks" do celular: capas (com modelo 3D), papeis de parede, icones, molduras de perfil, adesivos, temas e
 * efeitos de tela. Dados em data/celularcraft/looks/looks.json (gerado por tools/gen_assets.py). Codigo puro: cliente e
 * servidor leem o mesmo catalogo; o servidor so usa {@link #validCase} para validar a capa que um jogador anuncia.
 *
 * Tudo e gratuito. "Desbloquear" significa cumprir um marco local simples (tirar fotos, enviar mensagens, fazer chamadas,
 * usar o celular em dias diferentes); os marcos ficam no computador do jogador e servem so para dar progressao a itens
 * esteticos - nao e protecao anti-trapaca e nao ha compra nem moeda.
 */
public final class PhoneLooks {
	private PhoneLooks() {}

	public static final String RESOURCE = "/data/celularcraft/looks/looks.json";
	/** Mesmo rotulo das colecoes de criadores do catalogo de cosmeticos. */
	public static final String FAN_LABEL = "Fan-made / N\u00e3o oficial";
	public static final String DEFAULT_CASE = "classico_preto";
	private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,40}");

	public enum Cat {
		CASE("Capa"), WALLPAPER("Papel de parede"), ICONS("Icones"), FRAME("Moldura"), STICKER("Adesivo"), THEME("Tema"), EFFECT("Efeito");

		public final String label;

		Cat(String label) {
			this.label = label;
		}

		public String key() {
			return name().toLowerCase(Locale.ROOT);
		}

		public static Cat of(String k) {
			if (k == null) return null;
			for (Cat c : values()) if (c.key().equals(k)) return c;
			return null;
		}
	}

	/** Formato do corpo do celular 3D (so as capas definem o modelo). */
	public enum Model { STANDARD, SLIM, RUGGED, BLADE, MINI, MAXI, RETRO, PRO;

		public static Model of(String k) {
			if (k != null) for (Model m : values()) if (m.name().equalsIgnoreCase(k)) return m;
			return STANDARD;
		}
	}

	public enum Rule {
		FREE, PHOTOS, MESSAGES, CALLS, DAYS
	}

	public record Unlock(Rule rule, int n) {
		public static final Unlock FREE = new Unlock(Rule.FREE, 0);

		/** "free" ou "photos:10". Texto invalido vira FREE (nunca bloqueia por erro de dados). */
		public static Unlock parse(String s) {
			if (s == null || s.isBlank() || s.equalsIgnoreCase("free")) return FREE;
			int i = s.indexOf(':');
			if (i < 0) return FREE;
			try {
				Rule r = Rule.valueOf(s.substring(0, i).trim().toUpperCase(Locale.ROOT));
				int n = Math.max(0, Math.min(100000, Integer.parseInt(s.substring(i + 1).trim())));
				return r == Rule.FREE ? FREE : new Unlock(r, n);
			} catch (RuntimeException e) {
				return FREE;
			}
		}

		/** Texto para o jogador. */
		public String text() {
			return switch (rule) {
				case FREE -> "Gratis";
				case PHOTOS -> "Tire " + n + (n == 1 ? " foto" : " fotos");
				case MESSAGES -> "Envie " + n + (n == 1 ? " mensagem" : " mensagens");
				case CALLS -> "Faca " + n + (n == 1 ? " chamada" : " chamadas");
				case DAYS -> "Use o celular em " + n + (n == 1 ? " dia" : " dias");
			};
		}
	}

	public record Collection(String id, String name, String creator, boolean fan, int color) {
		public boolean fanMade() {
			return fan || (creator != null && !creator.isBlank());
		}

		/** Texto de origem para a interface; colecoes de criadores nunca se dizem oficiais. */
		public String origin() {
			return fanMade() ? FAN_LABEL + (creator.isBlank() ? "" : " - inspirada em " + creator + ", sem vinculo com o criador") : "Original";
		}
	}

	public record Look(String id, Cat cat, String collection, String name, int c1, int c2, int c3, String motif, Model model, Unlock unlock) {
		public String texturePath() {
			return "textures/entity/phone/" + id + ".png";
		}
	}

	private static final Map<String, Collection> COLLECTIONS = new LinkedHashMap<>();
	private static final Map<String, Look> LOOKS = new LinkedHashMap<>();
	private static boolean loaded = false;

	private static synchronized void ensure() {
		if (loaded) return;
		loaded = true;
		try (InputStream in = PhoneLooks.class.getResourceAsStream(RESOURCE)) {
			if (in == null) return;
			parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			// catalogo ausente/corrompido: fica vazio (tudo usa o padrao); nunca derruba o jogo
		}
	}

	/** Carrega de um JSON (usado pelo carregador e pelos testes). Ignora entradas invalidas. */
	public static synchronized void parse(JsonObject root) {
		COLLECTIONS.clear();
		LOOKS.clear();
		loaded = true;
		if (root.has("collections")) {
			for (JsonElement e : root.getAsJsonArray("collections")) {
				try {
					JsonObject o = e.getAsJsonObject();
					String id = str(o, "id");
					if (!ID.matcher(id).matches()) continue;
					COLLECTIONS.put(id, new Collection(id, clipText(str(o, "name"), 40), clipText(str(o, "creator"), 40),
						o.has("fan") && o.get("fan").getAsBoolean(), 0xFF000000 | color(str(o, "color"))));
				} catch (RuntimeException ignored) {
				}
			}
		}
		if (root.has("looks")) {
			for (JsonElement e : root.getAsJsonArray("looks")) {
				try {
					JsonObject o = e.getAsJsonObject();
					String id = str(o, "id");
					Cat cat = Cat.of(str(o, "cat"));
					String coll = str(o, "coll");
					if (!ID.matcher(id).matches() || cat == null || !COLLECTIONS.containsKey(coll) || LOOKS.containsKey(id)) continue;
					JsonArray cols = o.has("colors") ? o.getAsJsonArray("colors") : new JsonArray();
					int[] c = {0x808080, 0x606060, 0xFFFFFF};
					for (int i = 0; i < 3 && i < cols.size(); i++) c[i] = color(cols.get(i).getAsString());
					LOOKS.put(id, new Look(id, cat, coll, clipText(str(o, "name"), 40), 0xFF000000 | c[0], 0xFF000000 | c[1], 0xFF000000 | c[2],
						clipText(str(o, "motif"), 20), Model.of(str(o, "model")), Unlock.parse(str(o, "unlock"))));
				} catch (RuntimeException ignored) {
				}
			}
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static String clipText(String s, int max) {
		return s.length() > max ? s.substring(0, max) : s;
	}

	private static int color(String s) {
		try {
			return Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16) & 0xFFFFFF;
		} catch (RuntimeException e) {
			return 0x808080;
		}
	}

	// ------------------------------------------------------------------ consulta
	public static List<Collection> collections() {
		ensure();
		return Collections.unmodifiableList(new ArrayList<>(COLLECTIONS.values()));
	}

	public static Collection collection(String id) {
		ensure();
		return id == null ? null : COLLECTIONS.get(id);
	}

	public static List<Look> all() {
		ensure();
		return Collections.unmodifiableList(new ArrayList<>(LOOKS.values()));
	}

	public static Look get(String id) {
		ensure();
		return id == null ? null : LOOKS.get(id);
	}

	public static List<Look> list(Cat cat) {
		ensure();
		List<Look> out = new ArrayList<>();
		for (Look l : LOOKS.values()) if (l.cat() == cat) out.add(l);
		return out;
	}

	public static List<Look> list(Cat cat, String collection) {
		List<Look> out = new ArrayList<>();
		for (Look l : list(cat)) if (l.collection().equals(collection)) out.add(l);
		return out;
	}

	/** O id e uma capa do catalogo? E a unica coisa que o servidor valida (para repassar aos outros jogadores). */
	public static boolean validCase(String id) {
		Look l = get(id);
		return l != null && l.cat() == Cat.CASE;
	}

	/** Capa do catalogo ou a capa padrao (nunca null se o catalogo estiver carregado; null so com catalogo vazio). */
	public static Look caseOrDefault(String id) {
		Look l = get(id);
		if (l != null && l.cat() == Cat.CASE) return l;
		return get(DEFAULT_CASE);
	}

	/** Adesivo enviado em mensagem: [[st:ID]] (texto simples, passa pelo servidor como qualquer mensagem). */
	public static String stickerToken(String id) {
		return "[[st:" + id + "]]";
	}

	/** Se o texto for exatamente um token de adesivo valido, devolve o look; senao null. */
	public static Look stickerOf(String text) {
		if (text == null || text.length() < 8 || !text.startsWith("[[st:") || !text.endsWith("]]")) return null;
		Look l = get(text.substring(5, text.length() - 2));
		return l != null && l.cat() == Cat.STICKER ? l : null;
	}
}
