package com.celularcraft.cosmetics;

import com.celularcraft.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Catalogo de cosmeticos. Tudo e gratuito e liberado desde o inicio: nao existe moeda, compra nem bloqueio.
 * Fontes: o catalogo embutido (data/celularcraft/cosmetics/catalog.json) e pacotes opcionais em
 * config/celularcraft/packs/&lt;pacote&gt;/pack.json (mesmo formato). Servidor e cliente leem as mesmas fontes;
 * um pacote precisa estar instalado nos dois lados para aparecer na interface.
 *
 * Selo "Oficial": so existe para pacotes com assinatura Ed25519 valida (arquivo pack.sig) de um criador que esteja na
 * lista de confianca LOCAL (config/celularcraft/trusted-creators.json). Qualquer outro pacote e "Personalizado".
 * Texto escrito dentro do pacote (autorizacao, "oficial", nome de criador) nunca concede o selo.
 */
public final class Catalog {
	/** Rotulo obrigatorio das colecoes inspiradas em criadores sem autorizacao/assinatura. */
	public static final String FAN_LABEL = "Fan-made / N\u00e3o oficial";

	public static final String BUILTIN = "/data/celularcraft/cosmetics/catalog.json";

	/** Particulas aceitas (o servidor mapeia cada nome para a particula real em Fx). */
	public static final Set<String> PARTICLES = Set.of("dust", "heart", "note", "flame", "soul_fire_flame", "end_rod", "enchant",
		"happy_villager", "snowflake", "electric_spark", "glow", "witch", "crit", "soul", "cherry_leaves", "firework");

	public static final class Collection {
		public String id, name, description = "", inspired = "";
		/** Criador de conteudo que inspirou a colecao (texto livre). Colecao com criador e sem assinatura verificada e SEMPRE "Fan-made / Nao oficial". */
		public String creator = "";
		/** O pacote se declara fan-made (so acrescenta o rotulo; nunca concede nada). */
		public boolean fan;
		public int color = 0xFF8888AA;
		public boolean builtin;
		/** Nome do criador SOMENTE se a assinatura do pacote foi verificada contra a lista de confianca; senao null. */
		public String verifiedSigner;

		/** Selo "Oficial": apenas pacotes com assinatura verificada. Nada escrito no JSON concede isso. */
		public boolean official() {
			return !builtin && verifiedSigner != null;
		}

		/** Colecao de fa: inspirada em um criador (ou declarada fan-made) e sem selo Oficial verificado. */
		public boolean fanMade() {
			return !official() && (fan || (creator != null && !creator.isBlank()));
		}

		/** Texto de origem exibido na interface. */
		public String origin() {
			if (fanMade()) return FAN_LABEL + (creator.isBlank() ? "" : " - inspirada em " + creator + ", sem vinculo com o criador");
			if (builtin) return inspired != null && !inspired.isBlank() ? "Original, inspirada em " + inspired : "Original";
			if (official()) return "Oficial - verificado: " + verifiedSigner;
			return "Personalizado (nao verificado)";
		}

		/** Rotulo para a lista do celular. */
		public String tag() {
			return official() ? "Oficial" : fanMade() ? FAN_LABEL : builtin ? "" : "Personalizado";
		}

		/** Rotulo curto (linhas estreitas). */
		public String tagShort() {
			return fanMade() ? "Fan-made" : tag();
		}
	}

	public static final class Item {
		public String id, name, collection, particle;
		/** Desenho geometrico (ver Shapes.shapes(slot)). */
		public String shape = Shapes.DEFAULT;
		/** Segunda particula opcional, alternada com a primeira (efeito de duas cores/texturas). */
		public String particle2 = "";
		public int color2 = 0xFFFFFFFF;
		public Slot slot;
		public int color = 0xFFFFFFFF;
		/** Tamanho da particula "dust" (0.5 a 2). */
		public float size = 1f;
		public boolean builtin;
	}

	private final Map<String, Collection> collections = new LinkedHashMap<>();
	private final Map<String, Item> items = new LinkedHashMap<>();

	private static volatile Catalog current = new Catalog();

	public static Catalog get() {
		return current;
	}

	public static void set(Catalog c) {
		current = c;
	}

	/**
	 * Impressao digital do catalogo (ids, posicoes e desenhos). O servidor a envia no estado; se difere da do cliente,
	 * o celular avisa que faltam pacotes de um dos lados (itens ausentes nao aparecem).
	 */
	public String digest() {
		try {
			java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
			List<String> ids = new ArrayList<>(items.keySet());
			Collections.sort(ids);
			for (String id : ids) {
				Item it = items.get(id);
				md.update((id + "|" + it.slot.key() + "|" + it.shape + "\n").getBytes(StandardCharsets.UTF_8));
			}
			StringBuilder sb = new StringBuilder();
			byte[] d = md.digest();
			for (int i = 0; i < 6; i++) sb.append(String.format("%02x", d[i]));
			return sb.toString();
		} catch (java.security.NoSuchAlgorithmException e) {
			return "";
		}
	}

	public Collection collection(String id) {
		return id == null ? null : collections.get(id);
	}

	public Item item(String id) {
		return id == null ? null : items.get(id);
	}

	public List<Collection> collections() {
		return Collections.unmodifiableList(new ArrayList<>(collections.values()));
	}

	public List<Item> items() {
		return Collections.unmodifiableList(new ArrayList<>(items.values()));
	}

	public List<Item> items(Slot slot) {
		List<Item> out = new ArrayList<>();
		for (Item i : items.values()) if (i.slot == slot) out.add(i);
		return out;
	}

	public static final int MAX_PACK_BYTES = 256 * 1024;
	public static final int MAX_ITEMS_PER_PACK = 200;
	public static final int MAX_ITEMS_TOTAL = 600;

	/** Carrega so o catalogo embutido (sem pacotes). */
	public static Catalog load(Path packsDir) {
		return load(packsDir, null);
	}

	/**
	 * Carrega catalogo embutido + pacotes. Nunca lanca: problemas viram avisos no log e o item/colecao e ignorado.
	 * @param trustFile lista de criadores confiaveis (pode ser null: nenhum pacote sera "Oficial")
	 */
	public static Catalog load(Path packsDir, Path trustFile) {
		Catalog c = new Catalog();
		try (InputStream in = Catalog.class.getResourceAsStream(BUILTIN)) {
			if (in == null) {
				Log.error("Catalogo de cosmeticos embutido nao encontrado");
			} else {
				c.read(in.readAllBytes(), true, "embutido", null);
			}
		} catch (Exception e) {
			Log.error("Erro ao ler o catalogo embutido", e);
		}
		Map<String, Trusted> trusted = readTrusted(trustFile);
		if (packsDir != null && Files.isDirectory(packsDir)) {
			try (Stream<Path> dirs = Files.list(packsDir)) {
				List<Path> list = new ArrayList<>(dirs.filter(Files::isDirectory).toList());
				Collections.sort(list);
				for (Path d : list) {
					Path f = d.resolve("pack.json");
					if (!Files.isRegularFile(f)) continue;
					String src = d.getFileName().toString();
					try {
						if (Files.size(f) > MAX_PACK_BYTES) {
							Log.warn("Pacote de cosmeticos '{}' ignorado: pack.json maior que {} bytes", src, MAX_PACK_BYTES);
							continue;
						}
						byte[] bytes = Files.readAllBytes(f);
						Map<String, Collection> savedCols = new LinkedHashMap<>(c.collections);
						Map<String, Item> savedItems = new LinkedHashMap<>(c.items);
						try {
							c.read(bytes, false, src, verify(bytes, d.resolve("pack.sig"), trusted, src));
						} catch (RuntimeException ex) {
							// pacote malformado no meio: nada dele fica no catalogo
							c.collections.clear();
							c.collections.putAll(savedCols);
							c.items.clear();
							c.items.putAll(savedItems);
							throw ex;
						}
					} catch (Exception e) {
						Log.warn("Pacote de cosmeticos '{}' ignorado: {}", d.getFileName(), e.toString());
					}
				}
			} catch (Exception e) {
				Log.warn("Nao foi possivel listar os pacotes de cosmeticos: {}", e.toString());
			}
		}
		Log.info("Cosmeticos: {} colecoes, {} itens", c.collections.size(), c.items.size());
		return c;
	}

	// ------------------------------------------------------------ assinatura dos pacotes
	private record Trusted(String name, PublicKey key) {}

	private static Map<String, Trusted> readTrusted(Path file) {
		Map<String, Trusted> out = new HashMap<>();
		if (file == null || !Files.isRegularFile(file)) return out;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			KeyFactory kf = KeyFactory.getInstance("Ed25519");
			for (JsonElement e : arr(root, "creators")) {
				JsonObject o = e.getAsJsonObject();
				String id = clean(s(o, "id"));
				String name = cut(s(o, "name"), 40);
				try {
					PublicKey k = kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(s(o, "publicKey"))));
					if (!id.isEmpty() && !name.isEmpty()) out.put(id, new Trusted(name, k));
					else Log.warn("Criador confiavel sem id/nome ignorado");
				} catch (Exception ex) {
					Log.warn("Chave publica invalida para o criador '{}': {}", id, ex.toString());
				}
			}
		} catch (Exception e) {
			Log.warn("Lista de criadores confiaveis ilegivel ({}): nenhum pacote sera Oficial", e.toString());
		}
		return out;
	}

	/**
	 * Confere pack.sig (Ed25519, base64) sobre os BYTES EXATOS de pack.json. O criador vem do campo "signer" do proprio
	 * pack.json (que esta dentro da area assinada) e precisa constar na lista de confianca local.
	 * @return nome do criador verificado, ou null (pacote "Personalizado")
	 */
	private static String verify(byte[] packBytes, Path sigFile, Map<String, Trusted> trusted, String src) {
		if (!Files.isRegularFile(sigFile)) return null;
		try {
			String signer = clean(s(JsonParser.parseString(new String(packBytes, StandardCharsets.UTF_8)).getAsJsonObject(), "signer"));
			Trusted t = trusted.get(signer);
			if (t == null) {
				Log.warn("[{}] assinatura ignorada: criador '{}' nao esta na lista de confianca", src, signer);
				return null;
			}
			byte[] sig = Base64.getMimeDecoder().decode(Files.readString(sigFile, StandardCharsets.UTF_8).trim());
			Signature v = Signature.getInstance("Ed25519");
			v.initVerify(t.key());
			v.update(packBytes);
			if (v.verify(sig)) return t.name();
			Log.warn("[{}] assinatura INVALIDA: o pacote sera tratado como Personalizado", src);
		} catch (Exception e) {
			Log.warn("[{}] nao foi possivel verificar a assinatura ({}): pacote Personalizado", src, e.toString());
		}
		return null;
	}

	private void read(byte[] bytes, boolean builtin, String src, String verifiedSigner) {
		JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
		List<String> mine = new ArrayList<>();
		int packItems = 0;
		for (JsonElement e : arr(root, "collections")) {
			JsonObject o = e.getAsJsonObject();
			String id = clean(s(o, "id"));
			String name = s(o, "name");
			if (id.isEmpty() || name.isEmpty() || collections.containsKey(id)) {
				Log.warn("[{}] colecao invalida ou repetida ignorada: '{}'", src, id);
				continue;
			}
			Collection col = new Collection();
			col.id = id;
			col.name = cut(name, 24);
			col.description = cut(s(o, "description"), 80);
			col.inspired = cut(s(o, "inspired"), 60);
			col.creator = cut(s(o, "creator"), 40);
			col.fan = o.has("fan") && o.get("fan").isJsonPrimitive() && o.get("fan").getAsBoolean();
			if (!builtin && !s(o, "authorization").isEmpty()) {
				Log.warn("[{}] o campo 'authorization' nao concede o selo Oficial (so assinatura verificada)", src);
			}
			col.verifiedSigner = builtin ? null : verifiedSigner;
			if (!builtin && verifiedSigner == null && looksOfficial(name + " " + col.description + " " + col.creator)) {
				Log.warn("[{}] colecao '{}' ignorada: nomes e descricoes nao podem sugerir selo Oficial sem assinatura verificada", src, id);
				collections.remove(id);
				continue;
			}
			col.color = color(s(o, "color"), col.color);
			col.builtin = builtin;
			collections.put(id, col);
			mine.add(id);
		}
		for (JsonElement e : arr(root, "items")) {
			JsonObject o = e.getAsJsonObject();
			if (!builtin && (++packItems > MAX_ITEMS_PER_PACK || items.size() >= MAX_ITEMS_TOTAL)) {
				Log.warn("[{}] limite de itens atingido; o restante foi ignorado", src);
				break;
			}
			String id = clean(s(o, "id"));
			Slot slot = Slot.of(s(o, "slot"));
			String col = clean(s(o, "collection"));
			String particle = s(o, "particle").toLowerCase(Locale.ROOT);
			String name = s(o, "name");
			String shape = s(o, "shape").toLowerCase(Locale.ROOT);
			String particle2 = s(o, "particle2").toLowerCase(Locale.ROOT);
			if (shape.isEmpty() && slot != null) shape = Shapes.defaultShape(slot);
			String why = id.isEmpty() || name.isEmpty() ? "sem id/nome"
				: items.containsKey(id) ? "id repetido"
				: slot == null ? "slot desconhecido"
				: !mine.contains(col) ? "colecao desconhecida"
				: !PARTICLES.contains(particle) ? "particula desconhecida"
				: !Shapes.has(slot, shape) ? "desenho desconhecido para a posicao '" + slot.key() + "'"
				: !particle2.isEmpty() && !PARTICLES.contains(particle2) ? "segunda particula desconhecida" : null;
			if (why != null) {
				Log.warn("[{}] item '{}' ignorado: {}", src, id, why);
				continue;
			}
			Item it = new Item();
			it.id = id;
			it.name = cut(name, 28);
			it.slot = slot;
			it.collection = col;
			it.particle = particle;
			it.color = color(s(o, "color"), collections.get(col).color);
			it.size = size(s(o, "size"));
			it.shape = shape;
			it.particle2 = particle2;
			it.color2 = color(s(o, "color2"), it.color);
			it.builtin = builtin;
			items.put(id, it);
		}
	}

	/** O texto tenta passar por "Oficial"? (a expressao "nao oficial"/"unofficial" e permitida.) */
	static boolean looksOfficial(String text) {
		String t = java.text.Normalizer.normalize(text.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		t = t.replaceAll("(nao|non|un)[ -]?official?", " ").replaceAll("(nao|non|un)[ -]?oficial", " ");
		return t.contains("oficial") || t.contains("official");
	}

	private static JsonArray arr(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : new JsonArray();
	}

	private static String s(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString().trim() : "";
	}

	/** ids so aceitam a-z 0-9 _ (viram nome de arquivo e chave de protocolo). */
	private static String clean(String s) {
		String l = s.toLowerCase(Locale.ROOT);
		return l.matches("[a-z0-9_]{1,40}") ? l : "";
	}

	private static String cut(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max);
	}

	private static float size(String s) {
		try {
			float f = Float.parseFloat(s);
			return Float.isNaN(f) ? 1f : Math.max(0.5f, Math.min(2f, f));
		} catch (NumberFormatException e) {
			return 1f;
		}
	}

	private static int color(String s, int def) {
		try {
			String h = s.startsWith("#") ? s.substring(1) : s;
			if (h.length() != 6) return def;
			return 0xFF000000 | Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return def;
		}
	}
}
