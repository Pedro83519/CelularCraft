package com.celularcraft.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Onde o celular parou (ultimo aplicativo, pagina, aba, rolagem), por servidor/mundo, em config/celularcraft/session.json.
 * Codigo puro (testado). Quem usa valida o nome da pagina com {@link #valid}; dados invalidos viram a tela inicial.
 */
public final class PhoneSession {
	public static final int MAX_SERVERS = 32;

	/** Estado de uma sessao. Campos de texto sao limitados ao ler/gravar. */
	public static final class Entry {
		public String page = "HOME";
		public String convId = "", convTitle = "", contactId = "";
		public int profileTab = 0, cosSlot = 0, scroll = 0, listScroll = 0;
		/** Aba/categoria do app de aparencia (looks). */
		public int lookTab = 0, lookColl = 0;

		public Entry copy() {
			Entry e = new Entry();
			e.page = page;
			e.convId = convId;
			e.convTitle = convTitle;
			e.contactId = contactId;
			e.profileTab = profileTab;
			e.cosSlot = cosSlot;
			e.scroll = scroll;
			e.listScroll = listScroll;
			e.lookTab = lookTab;
			e.lookColl = lookColl;
			return e;
		}

		public boolean sameAs(Entry o) {
			return o != null && page.equals(o.page) && convId.equals(o.convId) && contactId.equals(o.contactId) && profileTab == o.profileTab
				&& cosSlot == o.cosSlot && scroll == o.scroll && listScroll == o.listScroll && lookTab == o.lookTab && lookColl == o.lookColl;
		}
	}

	private final Path file;
	private final Map<String, Entry> servers = new LinkedHashMap<>();

	public PhoneSession(Path file) {
		this.file = file;
	}

	public static boolean valid(String page, Set<String> allowed) {
		return page != null && allowed.contains(page);
	}

	private static String clip(String s, int n) {
		return s == null ? "" : s.length() > n ? s.substring(0, n) : s;
	}

	private static int clampInt(JsonObject o, String k, int max) {
		try {
			return o.has(k) ? Math.max(0, Math.min(max, o.get(k).getAsInt())) : 0;
		} catch (RuntimeException e) {
			return 0;
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	public Entry get(String serverKey) {
		Entry e = servers.get(serverKey);
		return e == null ? new Entry() : e.copy();
	}

	public void put(String serverKey, Entry e) {
		if (serverKey == null || serverKey.isEmpty()) return;
		Entry c = e.copy();
		c.page = clip(c.page, 20);
		c.convId = clip(c.convId, 80);
		c.convTitle = clip(c.convTitle, 40);
		c.contactId = clip(c.contactId, 80);
		servers.remove(serverKey);          // reinsere no fim = mais recente
		servers.put(serverKey, c);
		while (servers.size() > MAX_SERVERS) servers.remove(servers.keySet().iterator().next());
	}

	public void load() {
		try {
			if (!Files.exists(file)) return;
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			if (!root.has("servers")) return;
			servers.clear();
			JsonObject s = root.getAsJsonObject("servers");
			for (String k : s.keySet()) {
				if (servers.size() >= MAX_SERVERS) break;
				JsonObject o = s.getAsJsonObject(k);
				Entry e = new Entry();
				e.page = clip(str(o, "page").isEmpty() ? "HOME" : str(o, "page"), 20);
				e.convId = clip(str(o, "convId"), 80);
				e.convTitle = clip(str(o, "convTitle"), 40);
				e.contactId = clip(str(o, "contactId"), 80);
				e.profileTab = clampInt(o, "profileTab", 1);
				e.cosSlot = clampInt(o, "cosSlot", 20);
				e.scroll = clampInt(o, "scroll", 100000);
				e.listScroll = clampInt(o, "listScroll", 100000);
				e.lookTab = clampInt(o, "lookTab", 20);
				e.lookColl = clampInt(o, "lookColl", 20);
				servers.put(clip(k, 80), e);
			}
		} catch (Exception e) {
			servers.clear();   // arquivo ilegivel: ignora (o proximo save recria)
		}
	}

	public void save() {
		try {
			JsonObject root = new JsonObject();
			root.addProperty("v", 1);
			JsonObject s = new JsonObject();
			for (Map.Entry<String, Entry> en : servers.entrySet()) {
				Entry e = en.getValue();
				JsonObject o = new JsonObject();
				o.addProperty("page", e.page);
				o.addProperty("convId", e.convId);
				o.addProperty("convTitle", e.convTitle);
				o.addProperty("contactId", e.contactId);
				o.addProperty("profileTab", e.profileTab);
				o.addProperty("cosSlot", e.cosSlot);
				o.addProperty("scroll", e.scroll);
				o.addProperty("listScroll", e.listScroll);
				o.addProperty("lookTab", e.lookTab);
				o.addProperty("lookColl", e.lookColl);
				s.add(en.getKey(), o);
			}
			root.add("servers", s);
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, new Gson().toJson(root), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException ignored) {
			// sem permissao/disco cheio: a sessao continua valendo na memoria
		}
	}
}
