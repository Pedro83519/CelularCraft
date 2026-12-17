package com.celularcraft.cosmetics;

import java.util.Locale;

/** Posicoes em que um cosmetico pode ser equipado (um por posicao). */
public enum Slot {
	TRAIL("Rastro"),
	AURA("Aura"),
	HALO("Halo"),
	WINGS("Asas"),
	ORBIT("Orbita"),
	SPECIAL("Especial");

	public final String label;

	Slot(String label) {
		this.label = label;
	}

	/** Nome usado nos arquivos JSON e no protocolo ("trail", "aura", ...). */
	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Slot of(String key) {
		if (key == null) return null;
		for (Slot s : values()) if (s.key().equals(key)) return s;
		return null;
	}
}
