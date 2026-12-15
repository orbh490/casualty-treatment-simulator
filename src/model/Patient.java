package model;

/**
 * מחלקה המייצגת פצוע בזירה, כולל מדדים רפואיים, תקשורת AI, ומנגנון הידרדרות
 * ותמותה.
 */
public class Patient {

	private String name;
	private int heartRate;
	private int systolicBP;
	private int diastolicBP;
	private String consciousness;
	private boolean isBleeding;
	private int triagePriority; // 1 = אדום, 2 = צהוב, 3 = ירוק, 4 = שחור (נפטר)
	private boolean isDead;
	private final String injuryDescription;

	private int secondsAccumulator = 0; // צבר שניות לחישוב ההידרדרות
	private String aiStatusMessage = null; // שמירת התשובה מה-AI
	private boolean stabilized = false; // ה-AI קבע שהמצב התייצב - עוצר הידרדרות
	private boolean triageLocked = false; // החובש בחר סיווג ידנית - המערכת לא דורסת אותו
	private boolean evacuated = false; // הפצוע פונה מהזירה ע"י החובש

	// הבנאי מותאם לקריאה של מנוע התלת-ממד
	public Patient(String name, int heartRate, String bloodPressure, boolean isBleeding, int triagePriority,
			String injuryDescription) {
		this.name = name;
		this.heartRate = heartRate;
		this.isBleeding = isBleeding;
		this.triagePriority = triagePriority;
		this.isDead = false;
		this.consciousness = "Full";
		this.injuryDescription = injuryDescription;

		// פירוק מחרוזת לחץ הדם (למשל "120/80") לערכים מספריים
		if (bloodPressure != null && bloodPressure.contains("/")) {
			String[] bpParts = bloodPressure.split("/");
			this.systolicBP = Integer.parseInt(bpParts[0].trim());
			this.diastolicBP = Integer.parseInt(bpParts[1].trim());
		} else {
			this.systolicBP = 120;
			this.diastolicBP = 80;
		}
	}

	public String getId() {
		return name;
	}

	/** קביעת סיווג טריאז' ידנית ע"י החובש (1=אדום, 2=צהוב, 3=ירוק) - נועלת את הסיווג. */
	public void setManualTriage(int priority) {
		this.triagePriority = priority;
		this.triageLocked = true;
	}

	public int getTriagePriority() {
		return triagePriority;
	}

	/** האם החובש כבר סיווג את הפצוע ידנית - התג הוויזואלי בזירה מוצג רק אחרי זה. */
	public boolean isTriageLocked() {
		return triageLocked;
	}

	public String getInjuryDescription() {
		return injuryDescription;
	}

	/** מחיל תוצאה מובנית שחזרה מה-AI על מצב הפצוע */
	public void applyAiOutcome(AiTreatmentOutcome outcome) {
		this.aiStatusMessage = outcome.message();
		if (outcome.bleedingStopped()) {
			this.isBleeding = false;
		}
		if (outcome.stabilized()) {
			this.stabilized = true;
		}
		if (outcome.evacuated()) {
			this.evacuated = true;
		}
	}

	public boolean isEvacuated() {
		return evacuated;
	}

	public String getStatusText() {
		if (!evacuated && !isDead && aiStatusMessage != null) {
			return "Patient: " + name + "\nמצב עדכני (AI):\n" + aiStatusMessage;
		}
		return getVitalsText();
	}

	/**
	 * מצב הפצוע בשורה אחת עם קודים, לקריאות ה-AI (חוסך טוקנים לעומת פסקה).
	 * prev היא התגובה הקודמת של ה-AI, כדי שהמודל ידע מה כבר נעשה.
	 */
	public String toAiLine() {
		return toAiLine(true);
	}

	public String toAiLine(boolean withPrev) {
		String state = evacuated ? "evacuated" : isDead ? "dead" : "alive";
		StringBuilder sb = new StringBuilder();
		sb.append("id=").append(name).append(" injury=\"").append(injuryDescription).append("\" HR=").append(heartRate)
				.append(" BP=").append(systolicBP).append('/').append(diastolicBP).append(" AVPU=").append(consciousness)
				.append(" bleeding=").append(isBleeding ? "active" : "no").append(" stabilized=")
				.append(stabilized).append(" triage=").append(priorityLabel().split(" ")[0]).append(" state=")
				.append(state);
		if (withPrev && aiStatusMessage != null) {
			String prev = aiStatusMessage.length() > 200 ? aiStatusMessage.substring(0, 200) + "..." : aiStatusMessage;
			sb.append(" prev=\"").append(prev.replace('"', '\'')).append('"');
		}
		return sb.toString();
	}

	/** מדדים גולמיים בלבד - זמין תמיד, גם אחרי שהתקבלה תגובת AI (בניגוד ל-getStatusText). */
	public String getVitalsText() {
		if (evacuated) {
			return "Patient: " + name + "\n✅ EVACUATED (Triage was: " + priorityLabel() + ")";
		}

		if (isDead) {
			return "Patient: " + name + "\n🚨 DEAD-medical falier!";
		}

		String bleedingStatus = isBleeding ? "CRITICAL: Active Bleed" : "STABLE: Controlled";
		String priorityStr = priorityLabel();

		return "Patient: " + name + " | Triage: " + priorityStr + "\n" + "Injury: " + injuryDescription + "\n" + "HR: "
				+ heartRate + " bpm | BP: " + systolicBP + "/" + diastolicBP + "\n" + "Consciousness: " + consciousness
				+ " | Status: " + bleedingStatus;
	}

	/** התגובה האחרונה מה-AI, או null אם עדיין לא התקבלה. */
	public String getAiMessage() {
		return aiStatusMessage;
	}

	private String priorityLabel() {
		return (triagePriority == 1) ? "RED (Urgent)"
				: (triagePriority == 2) ? "YELLOW" : (triagePriority == 3) ? "GREEN" : "BLACK";
	}

	public void updateCondition(int secondsElapsed) {
		if (isDead || evacuated)
			return;

		// אם ה-AI כבר קבע שהמצב התייצב, נעצור את ההידרדרות
		if (stabilized) {
			return;
		}

		if (isBleeding) {
			secondsAccumulator += secondsElapsed;

			// כל 5 שניות במצטבר תחת דימום פעיל, המדדים מחמירים
			if (secondsAccumulator >= 5) {
				this.systolicBP -= 3;
				this.heartRate += 4; // טכיקרדיה בעקבות איבוד דם
				secondsAccumulator = 0;
			}

			// החמרת מצב הכרה
			if (this.systolicBP < 85 && !this.consciousness.equals("Unconscious")) {
				this.consciousness = "Unconscious";
			}

			// תנאי תמותה קריטיים: לחץ דם מתחת ל-50 או דופק מעל 160
			if (this.systolicBP <= 50 || this.heartRate >= 160) {
				this.isDead = true;
				this.consciousness = "Dead (no vital signs)";
				this.heartRate = 0;
				this.systolicBP = 0;
				this.diastolicBP = 0;
				this.triagePriority = 4; // תג שחור
			}

			// אם הדופק עובר סף קריטי, הדחיפות הופכת לאדומה אוטומטית - אלא אם נעולה ידנית
			if (this.heartRate > 120 && triagePriority != 1 && !isDead && !triageLocked) {
				triagePriority = 1;
			}
		}
	}

	public boolean isDead() {
		return isDead;
	}

	// --- Getters בסיסיים שיכולים לשמש בעתיד ---
	public int getHeartRate() {
		return heartRate;
	}

	public int getSystolicBP() {
		return systolicBP;
	}

	public int getDiastolicBP() {
		return diastolicBP;
	}

	public boolean getIsBleeding() {
		return isBleeding;
	}
}
