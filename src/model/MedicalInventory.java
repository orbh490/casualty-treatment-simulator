package model;

import java.util.HashMap;
import java.util.Map;

/**
 * מחלקה המנהלת את מלאי הציוד הרפואי המעודכן בתיק של החובש.
 */
public class MedicalInventory {

	private Map<String, Integer> inventory;

	public MedicalInventory() {
		inventory = new HashMap<>();

		// --- 1. תחבושות וציוד חבישה ---
		inventory.put("תחבושת_אישית", 4);
		inventory.put("תחבושת_בינונית", 3);
		inventory.put("חוסם_עורקים", 3); // כולל CAT / גומי
		inventory.put("גזה_אלסטית", 4);
		inventory.put("פד_גזה", 10);
		inventory.put("ליקופלאסט", 2);
		inventory.put("משולשי_בד_וסיכות", 5);
		inventory.put("תחבושת_המוסטטית_פאקיניג", 3);

		// --- 2. חיטוי וכוויות ---
		inventory.put("פד_כוויות", 3);
		inventory.put("חומר_חיטוי", 2);

		// --- 3. טראומה והחייאה ---
		inventory.put("מסכת_הנשמה_אמבו", 1);
		inventory.put("מנתב_אוויר", 3);
		inventory.put("סד_קיבוע_שברים", 2);
		inventory.put("צווארון_רחם", 1);
		inventory.put("מד_לחץ_דם_וסטטוסקופ", 1);

		// --- 4. ציוד עזר ומיגון ---
		inventory.put("כפפות", 10); // זוגות
		inventory.put("מספרי_מלעכ", 1);
		inventory.put("פנס", 1);
		inventory.put("שמיכה_היפוטרמית", 2);

		// --- 5. ציוד פתיחת ורידים ---
		inventory.put("ונפלון", 3);
		inventory.put("חוסם_ורידים", 1);
		inventory.put("סליין_אשרמן", 3);

		// --- 6. שיכוח כאבים ---
		inventory.put("אקטיק", 2);
		inventory.put("אקמול", 30); // טבליות
	}

	/** מפתחות הציוד (יציבים: ה-AI מחזיר אותם בשדה item וה-UI מתרגם אותם), ממוינים. */
	public static java.util.List<String> itemKeys() {
		return new java.util.ArrayList<>(new java.util.TreeSet<>(new MedicalInventory().inventory.keySet()));
	}

	/** הכמות ההתחלתית של כל פריט בתיק (לתצוגת "נשאר X מתוך Y"), לקריאה בלבד. */
	public static java.util.Map<String, Integer> initialCounts() {
		return java.util.Collections.unmodifiableMap(new MedicalInventory().inventory);
	}

	public boolean hasItem(String itemKey) {
		return inventory.getOrDefault(itemKey, 0) > 0;
	}

	public boolean useItem(String itemKey) {
		int currentCount = inventory.getOrDefault(itemKey, 0);
		if (currentCount > 0) {
			inventory.put(itemKey, currentCount - 1);
			return true;
		}
		return false;
	}

	public Map<String, Integer> getAllItems() {
		return inventory;
	}

	public String getInventoryStatus() {
		return String.format("מלאי בתיק -> ח.ע: %d | פאקיניג: %d | וונפלון: %d | אקטיק: %d",
				inventory.getOrDefault("חוסם_עורקים", 0), inventory.getOrDefault("תחבושת_המוסטטית_פאקיניג", 0),
				inventory.getOrDefault("ונפלון", 0), inventory.getOrDefault("אקטיק", 0));
	}
}