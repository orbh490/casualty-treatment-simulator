package game.casualty;

import java.util.Locale;

/** מה רואים על הגוף, לכל אחד מתיאורי הפציעה של PatientRegistry. */
enum Wound {
	GSW_ABDOMEN, GSW_CHEST, SHRAPNEL_LEG, BURNS, OPEN_FEMUR, HEAD, AMPUTATION, BLUNT_ABDOMEN, STAB_CHEST, BLAST, NONE;

	/** לפי תיאור הפציעה באנגלית (PatientRegistry). */
	static Wound of(String description) {
		String d = description == null ? "" : description.toLowerCase(Locale.ROOT);
		if (d.contains("amputation"))
			return AMPUTATION;
		if (d.contains("burn"))
			return BURNS;
		if (d.contains("blast") || d.contains("explosion"))
			return BLAST;
		if (d.contains("femur") || d.contains("fracture"))
			return OPEN_FEMUR;
		if (d.contains("head"))
			return HEAD;
		if (d.contains("shrapnel"))
			return SHRAPNEL_LEG;
		if (d.contains("stab"))
			return STAB_CHEST;
		if (d.contains("blunt"))
			return BLUNT_ABDOMEN;
		if (d.contains("chest"))
			return GSW_CHEST;
		if (d.contains("abdomen"))
			return GSW_ABDOMEN;
		return NONE;
	}
}
