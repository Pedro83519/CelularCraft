package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks;
import com.celularcraft.looks.PhoneLooks.Cat;
import com.celularcraft.looks.PhoneLooks.Look;
import com.celularcraft.looks.PhoneLooks.Rule;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Looks escolhidos e progresso de desbloqueio deste jogador (config/celularcraft/looks.json). Codigo puro (testado).
 * Os marcos (fotos, mensagens, chamadas, dias) sao contados aqui, no computador do jogador; servem so como progressao
 * de itens esteticos gratuitos e nao sao verificados pelo servidor.
 */
public final class LookState {
	public enum Stat { PHOTOS, MESSAGES, CALLS }

	private static final int MAX_DAYS = 400;

	private final Path file;
	private final Map<Cat, String> selected = new EnumMap<>(Cat.class);
	private final Set<String> days = new TreeSet<>();
	private int photos, messages, calls;
	private boolean unlockAll = false;
	/** Itens que o jogador ja viu desbloqueados (para avisar uma unica vez). */
	private final Set<String> announced = new HashSet<>();

	public LookState(Path file) {
		this.file = file;
	}

	// ------------------------------------------------------------------ consulta
	public int count(Stat s) {
		return switch (s) {
			case PHOTOS -> photos;
			case MESSAGES -> messages;
			case CALLS -> calls;
		};
	}

	public int days() {
		return days.size();
	}

	public boolean unlockAll() {
		return unlockAll;
	}

	public boolean unlocked(Look l) {
		if (l == null) return false;
		if (unlockAll) return true;
		return switch (l.unlock().rule()) {
			case FREE -> true;
			case PHOTOS -> photos >= l.unlock().n();
			case MESSAGES -> messages >= l.unlock().n();
			case CALLS -> calls >= l.unlock().n();
			case DAYS -> days.size() >= l.unlock().n();
		};
	}

	/** Progresso atual do marco do item, ex.: "3/10". Vazio se for gratis. */
	public String progress(Look l) {
		if (l == null || l.unlock().rule() == Rule.FREE) return "";
		int have = switch (l.unlock().rule()) {
			case PHOTOS -> photos;
			case MESSAGES -> messages;
			case CALLS -> calls;
			case DAYS -> days.size();
			default -> 0;
		};
		return Math.min(have, l.unlock().n()) + "/" + l.unlock().n();
	}

	/** Look equipado nesta categoria (vazio = padrao). Se o item ficou bloqueado/inexistente, volta ao padrao. */
	public String selectedId(Cat c) {
		String id = selected.getOrDefault(c, "");
		Look l = PhoneLooks.get(id);
		return l != null && l.cat() == c && unlocked(l) ? id : "";
	}

	public Look selected(Cat c) {
		return PhoneLooks.get(selectedId(c));
	}

	/** Capa efetiva (a escolhida ou a padrao). */
	public Look effectiveCase() {
		Look l = selected(Cat.CASE);
		return l != null ? l : PhoneLooks.caseOrDefault("");
	}

	// ------------------------------------------------------------------ alteracao
	/** Equipa um item (id vazio = voltar ao padrao). false se nao existe, e de outra categoria ou esta bloqueado. */
	public boolean select(Cat c, String id) {
		if (id == null || id.isEmpty()) {
			selected.remove(c);
			save();
			return true;
		}
		Look l = PhoneLooks.get(id);
		if (l == null || l.cat() != c || !unlocked(l)) return false;
		selected.put(c, id);
		save();
		return true;
	}

	public void setUnlockAll(boolean v) {
		unlockAll = v;
		save();
	}

	/** Registra um marco e devolve os itens que acabaram de ser desbloqueados (para avisar o jogador). */
	public List<Look> record(Stat s) {
		return record(s, LocalDate.now());
	}

	public List<Look> record(Stat s, LocalDate today) {
		Set<String> before = unlockedIds();
		switch (s) {
			case PHOTOS -> photos = Math.min(photos + 1, 1_000_000);
			case MESSAGES -> messages = Math.min(messages + 1, 1_000_000);
			case CALLS -> calls = Math.min(calls + 1, 1_000_000);
		}
		touchDay(today);
		return finishRecord(before);
	}

	/** Conta o dia de hoje como dia de uso (chamado ao abrir o celular). */
	public List<Look> touchDay(LocalDate today) {
		if (days.contains(today.toString()) || days.size() >= MAX_DAYS) return new ArrayList<>();   // nada mudou: nao grava
		Set<String> before = unlockedIds();
		days.add(today.toString());
		return finishRecord(before);
	}

	private List<Look> finishRecord(Set<String> before) {
		List<Look> fresh = new ArrayList<>();
		for (Look l : PhoneLooks.all()) {
			if (unlocked(l) && !before.contains(l.id()) && announced.add(l.id())) fresh.add(l);
		}
		save();
		return fresh;
	}

	private Set<String> unlockedIds() {
		Set<String> s = new HashSet<>();
		for (Look l : PhoneLooks.all()) if (unlocked(l)) s.add(l.id());
		return s;
	}

	// ------------------------------------------------------------------ disco
	public void load() {
		try {
			if (!Files.exists(file)) {
				for (Look l : PhoneLooks.all()) if (unlocked(l)) announced.add(l.id());
				return;
			}
			JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			photos = clamp(o, "photos");
			messages = clamp(o, "messages");
			calls = clamp(o, "calls");
			unlockAll = o.has("unlockAll") && o.get("unlockAll").getAsBoolean();
			days.clear();
			if (o.has("days")) {
				for (JsonElement e : o.getAsJsonArray("days")) {
					try {
						days.add(LocalDate.parse(e.getAsString()).toString());
					} catch (RuntimeException ignored) {
					}
					if (days.size() >= MAX_DAYS) break;
				}
			}
			selected.clear();
			if (o.has("selected")) {
				JsonObject s = o.getAsJsonObject("selected");
				for (Cat c : Cat.values()) if (s.has(c.key()) && s.get(c.key()).isJsonPrimitive()) selected.put(c, s.get(c.key()).getAsString());
			}
			announced.clear();
			for (Look l : PhoneLooks.all()) if (unlocked(l)) announced.add(l.id());   // so avisa o que desbloquear daqui em diante
		} catch (Exception e) {
			// arquivo corrompido: comeca do zero sem apagar o antigo (ele e sobrescrito no proximo save)
		}
	}

	private static int clamp(JsonObject o, String k) {
		try {
			return o.has(k) ? Math.max(0, Math.min(1_000_000, o.get(k).getAsInt())) : 0;
		} catch (RuntimeException e) {
			return 0;
		}
	}

	public void save() {
		try {
			JsonObject o = new JsonObject();
			o.addProperty("v", 1);
			o.addProperty("photos", photos);
			o.addProperty("messages", messages);
			o.addProperty("calls", calls);
			o.addProperty("unlockAll", unlockAll);
			JsonArray d = new JsonArray();
			for (String s : days) d.add(s);
			o.add("days", d);
			JsonObject s = new JsonObject();
			for (Map.Entry<Cat, String> e : selected.entrySet()) s.addProperty(e.getKey().key(), e.getValue());
			o.add("selected", s);
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, new Gson().toJson(o), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException ignored) {
			// disco cheio/sem permissao: o estado continua valendo na memoria
		}
	}
}
