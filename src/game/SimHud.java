package game;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.scene.Node;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.Consciousness;
import model.Patient;
import model.AiTreatmentOutcome;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * התצוגה בזמן התרגיל (HUD), מצוירת ב-Java2D: שעון ומונה פצועים למעלה, כרטיס הפצוע
 * הנצפה בפינת ההתחלה (מדדים עם מגמה, הכרה, דימום, טריאז' ותגובת ה-AI), כוונת עם
 * שם הפצוע שמכוונים אליו, פס טיפול, הודעת תוצאה שנעלמת לבד, ותזכורת מקשים.
 * תצוגה בלבד: לא משנה שום מצב של הסימולציה.
 */
public class SimHud {

	private static final int MARGIN = 20;
	private static final float RESULT_SECONDS = 9f, RESULT_FADE = 0.8f;

	private final AssetManager assetManager;
	private final Node guiNode;
	private final int screenWidth, screenHeight;
	private final Node root = new Node("Hud");

	private TopBar top;
	private PatientCard card;
	private Crosshair crosshair;
	private Progress progress;
	private Result result;
	private Hints hints;

	// מצב תצוגה
	private int seconds;
	private int onScene = -1, evacuated, dead;
	private Patient shown;
	private String rawPatientText, rawAiText;
	private Patient aim;
	private final Map<String, int[]> lastVitals = new HashMap<>();
	private final Map<String, int[]> trends = new HashMap<>();

	private boolean treatmentActive = false;
	// שניות מהרגע שה-AI קבע את המשך האמיתי (לא מרגע שליחת הטיפול) - כך יש קצב
	// אחד בלבד לאורך כל האנימציה
	private float treatmentElapsedSinceKnown = 0f;
	private float treatmentTargetDuration = -1f; // -1 = עדיין לא ידוע (ה-AI טרם ענה)
	private int progressStep = -1;
	private float resultAge = -1f;

	public SimHud(AssetManager assetManager, Node guiNode, BitmapFont guiFont, int screenWidth, int screenHeight) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
	}

	public void init() {
		top = new TopBar();
		card = new PatientCard();
		crosshair = new Crosshair();
		progress = new Progress();
		result = new Result();
		hints = new Hints();
		layout();
		top.attachTo(root);
		crosshair.attachTo(root);
		hints.attachTo(root);
		top.redraw();
		crosshair.redraw();
		hints.redraw();
		guiNode.attachChild(root);
	}

	private void layout() {
		boolean rtl = I18n.rtl();
		top.setTopLeft((screenWidth - top.width()) / 2f, screenHeight - 14, 5f);
		card.setTopLeft(rtl ? screenWidth - MARGIN - card.width() : MARGIN, screenHeight - MARGIN, 5f);
		crosshair.setPosition(Math.round((screenWidth - crosshair.width()) / 2f),
				Math.round(screenHeight / 2f - crosshair.height() + 20), 5f);
		progress.setPosition((screenWidth - progress.width()) / 2f, screenHeight / 2f + 70, 6f);
		result.setPosition((screenWidth - result.width()) / 2f, 70, 6f);
		hints.setPosition(rtl ? MARGIN : screenWidth - MARGIN - hints.width(), MARGIN, 5f);
	}

	// ---------------------------------------------------------------- API חדש

	/** כרטיס הפצוע הנצפה. null מסתיר אותו. */
	public void showPatient(Patient p) {
		shown = p;
		rawPatientText = null;
		rawAiText = null;
		if (p != null) {
			trackTrend(p);
		}
		refreshCard();
	}

	/** הפצוע שהכוונת עליו כרגע (או null). תצוגה בלבד; מצייר מחדש רק כשמשתנה. */
	public void setAim(Patient p) {
		if (p == aim) {
			return;
		}
		aim = p;
		crosshair.redraw();
	}

	/** מונה פצועים בזירה / פונו / מתו. */
	public void updateTally(Collection<Patient> all) {
		int s = 0, e = 0, d = 0;
		for (Patient p : all) {
			if (p.isEvacuated()) {
				e++;
			} else if (p.isDead()) {
				d++;
			} else {
				s++;
			}
		}
		if (s != onScene || e != evacuated || d != dead) {
			onScene = s;
			evacuated = e;
			dead = d;
			top.redraw();
		}
	}

	/** הודעת תוצאה אחרי טיפול. itemLeft = כמה נשארו מהפריט שנוצל, או -1. */
	public void showTreatmentResult(Patient p, AiTreatmentOutcome o, int itemLeft) {
		result.set(p, o, itemLeft);
		result.redraw();
		result.setAlpha(1f);
		result.attachTo(root);
		resultAge = 0f;
		refreshCard();
	}

	// ---------------------------------------------------------------- API קיים (תאימות)

	/** מציג טקסט מדדים גולמי (הדרך הישנה). ריק מסתיר את הכרטיס. */
	public void showPatientText(String text) {
		shown = null;
		rawPatientText = text == null || text.isBlank() ? null : text;
		refreshCard();
	}

	/** תגובת ה-AI האחרונה (הדרך הישנה) - מוצגת בתחתית הכרטיס. */
	public void showAiMessage(String text) {
		rawAiText = text == null || text.isBlank() ? null : text;
		refreshCard();
	}

	public void updateTimer(int totalSecondsElapsed) {
		if (totalSecondsElapsed != seconds) {
			seconds = totalSecondsElapsed;
			top.redraw();
		}
	}

	public boolean isTreatmentActive() {
		return treatmentActive;
	}

	/** מציג את פס הטיפול ומאפס אותו. */
	public void startTreatmentProgress() {
		treatmentActive = true;
		treatmentElapsedSinceKnown = 0f;
		treatmentTargetDuration = -1f;
		progressStep = -1;
		progress.target = shown != null ? shown : aim;
		progress.redraw();
		progress.attachTo(root);
	}

	/** מסתיר את פס הטיפול - נקרא כשתגובת ה-AI בפועל מתקבלת. */
	public void hideTreatmentProgress() {
		treatmentActive = false;
		progress.detach();
	}

	/** נקרא ברגע שה-AI קבע את משך הטיפול - מאותו רגע הפס מתחיל להתקדם. */
	public void setTreatmentTargetDuration(double seconds) {
		treatmentTargetDuration = (float) seconds;
		treatmentElapsedSinceKnown = 0f;
	}

	/** כל frame: התקדמות פס הטיפול ודעיכת הודעת התוצאה. */
	public void update(float tpf) {
		if (treatmentActive) {
			if (treatmentTargetDuration >= 0) {
				treatmentElapsedSinceKnown += tpf;
			}
			int step = treatmentTargetDuration < 0 ? -1 : Math.round(fraction() * 240);
			int secs = (int) Math.ceil(Math.max(0, treatmentTargetDuration - treatmentElapsedSinceKnown));
			int key = step * 1000 + secs;
			if (key != progressStep) {
				progressStep = key;
				progress.redraw();
			}
		}
		if (resultAge >= 0) {
			resultAge += tpf;
			if (resultAge > RESULT_SECONDS) {
				float a = 1f - (resultAge - RESULT_SECONDS) / RESULT_FADE;
				if (a <= 0) {
					result.detach();
					resultAge = -1f;
					refreshCard();
				} else {
					result.setAlpha(a);
				}
			}
		}
	}

	private float fraction() {
		return treatmentTargetDuration <= 0 ? 1f : Math.min(1f, treatmentElapsedSinceKnown / treatmentTargetDuration);
	}

	// ---------------------------------------------------------------- עזר

	private void refreshCard() {
		if (shown == null && rawPatientText == null) {
			card.detach();
			return;
		}
		card.redraw();
		card.attachTo(root);
	}

	/** מגמת דופק/לחץ: משווה לערך הקודם שנראה; "יציב" אחרי 8 שניות בלי שינוי. */
	private void trackTrend(Patient p) {
		int[] now = { p.getHeartRate(), p.getSystolicBP() };
		int[] prev = lastVitals.get(p.getId());
		int[] tr = trends.computeIfAbsent(p.getId(), k -> new int[4]); // hrDir, bpDir, hrAt, bpAt
		if (prev != null) {
			for (int i = 0; i < 2; i++) {
				if (now[i] != prev[i]) {
					tr[i] = Integer.signum(now[i] - prev[i]);
					tr[i + 2] = seconds;
				} else if (seconds - tr[i + 2] > 8) {
					tr[i] = 0;
				}
			}
		}
		lastVitals.put(p.getId(), now);
	}

	private int trend(Patient p, int i) {
		int[] tr = trends.get(p.getId());
		return tr == null ? 0 : tr[i];
	}

	private static String clock(int s) {
		return String.format("%02d:%02d", s / 60, s % 60);
	}

	private static void triageTag(Graphics2D g, Patient p, float x, float y, boolean alignEnd, float edge) {
		String label;
		Color fill;
		Color text = Color.WHITE;
		if (p.isDead()) {
			label = I18n.triage(4);
			fill = Theme.TRIAGE_BLACK;
		} else if (p.isTriageLocked()) {
			label = I18n.triage(p.getTriagePriority());
			fill = Theme.triageColor(p.getTriagePriority());
			if (p.getTriagePriority() == 2) {
				text = new Color(30, 26, 12);
			}
		} else {
			label = I18n.t("triage.none");
			fill = null;
			text = Theme.TEXT_2;
		}
		Font f = Theme.font(Weight.MEDIUM, 12f);
		g.setFont(f);
		float w = ui.kit.Text.width(g, label) + 22;
		float tx = alignEnd ? edge - w : x;
		if (fill != null) {
			Paint.round(g, tx, y, w, 24, 12, fill);
			if (p.isDead()) {
				Paint.roundStroke(g, tx, y, w, 24, 12, new Color(255, 255, 255, 60), 1f);
			}
		} else {
			Paint.roundDashed(g, tx, y, w, 24, 12, new Color(255, 255, 255, 90));
		}
		Paint.text(g, label, f, text, tx, tx + w, y + 16.5f, 0);
	}

	// ---------------------------------------------------------------- רכיבים

	private final class TopBar extends CanvasSprite {
		TopBar() {
			super(assetManager, "HudTop", 520, 44);
		}

		@Override
		protected void paint(Graphics2D g) {
			Font num = Theme.font(Weight.SEMIBOLD, 18f);
			Font small = Theme.font(13f);
			String t = clock(seconds);
			float tw = Paint.ltrWidth(g, t, num) + 40;
			String[] parts = onScene < 0 ? new String[0]
					: new String[] { onScene + " " + I18n.t("hud.onScene"), evacuated + " " + I18n.t("hud.evacuated"),
							dead + " " + I18n.t("hud.dead") };
			Color[] dots = { Theme.TEXT_2, Theme.MONITOR, Theme.ERROR };
			g.setFont(small);
			float[] pw = new float[parts.length];
			float total = tw;
			for (int i = 0; i < parts.length; i++) {
				pw[i] = ui.kit.Text.width(g, parts[i]) + 30;
				total += pw[i];
			}
			float x = (width() - total) / 2f;
			Paint.round(g, x, 2, total, 40, 20, Theme.HUD_PANEL);
			Paint.roundStroke(g, x, 2, total, 40, 20, Theme.HAIRLINE, 1f);
			// השעון תמיד במרכז-ההתחלה, ואחריו המונים, לפי כיוון השפה
			boolean rtl = I18n.rtl();
			float cx = rtl ? x + total : x;
			float clockX = rtl ? cx - tw : cx;
			Paint.dot(g, clockX + 18, 22, 3.5f, Theme.PRIMARY);
			Paint.ltr(g, t, num, Theme.TEXT, clockX + 28, 29);
			cx += rtl ? -tw : tw;
			for (int i = 0; i < parts.length; i++) {
				float px = rtl ? cx - pw[i] : cx;
				g.setColor(Theme.HAIRLINE);
				g.fillRect(Math.round(rtl ? px + pw[i] - 1 : px), 12, 1, 20);
				float dotX = rtl ? px + pw[i] - 14 : px + 14;
				Paint.dot(g, dotX, 22, 3f, dots[i]);
				float tl = rtl ? px : px + 22, tr = rtl ? px + pw[i] - 22 : px + pw[i];
				Paint.text(g, parts[i], small, Theme.TEXT_SOFT, tl, tr, 27, -1);
				cx += rtl ? -pw[i] : pw[i];
			}
		}
	}

	private final class PatientCard extends CanvasSprite {
		PatientCard() {
			super(assetManager, "HudPatient", 380, 460);
		}

		@Override
		protected void paint(Graphics2D g) {
			int w = width();
			boolean rtl = I18n.rtl();
			float l = 20, r = w - 20;
			if (shown == null) {
				paintRaw(g, w, l, r);
				return;
			}
			Patient p = shown;
			// גובה לפי התוכן
			// בזמן שהודעת התוצאה של אותו פצוע מוצגת, לא מכפילים אותה בכרטיס
			String ai = resultAge >= 0 && result.patient == p ? null : p.getAiMessage();
			Font aiF = Theme.font(13.5f);
			float aiH = ai == null || ai.isBlank() ? 0
					: Paint.wrappedHeight(ai, aiF, g.getFontRenderContext(), r - l - 4, 20) + 22;
			float h = 20 + 52 + 12 + 136 + (aiH > 0 ? aiH + 14 : 0) + 14;
			h = Math.min(h, height());
			Paint.round(g, 0, 0, w, h, 18, Theme.HUD_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 18, Theme.HAIRLINE, 1f);

			// שם, טריאז' ופציעה
			Paint.text(g, I18n.patient(p.getId()), Theme.font(Weight.SEMIBOLD, 20f), Theme.TEXT, l, r, 44, -1);
			triageTag(g, p, l, 24, rtl ? false : true, r);
			Paint.text(g, Paint.fit(g, I18n.injury(p.getInjuryDescription()), Theme.font(13.5f), r - l),
					Theme.font(13.5f), Theme.TEXT_2, l, r, 68, -1);

			// ארבעה מדדים ברשת 2x2
			float gy = 84, gw = (r - l - 10) / 2f, gh = 63;
			boolean dead = p.isDead();
			cell(g, 0, 0, l, gy, gw, gh, I18n.t("vitals.hr"), dead ? "0" : String.valueOf(p.getHeartRate()), "bpm",
					Theme.MONITOR, dead ? 0 : trend(p, 0));
			cell(g, 1, 0, l, gy, gw, gh, I18n.t("vitals.bp"),
					dead ? "0/0" : p.getSystolicBP() + "/" + p.getDiastolicBP(), "mmHg", Theme.BP,
					dead ? 0 : trend(p, 1));
			Consciousness c = p.getConsciousness();
			cellText(g, 0, 1, l, gy, gw, gh, I18n.t("vitals.avpu"), I18n.consciousness(c),
					c == Consciousness.ALERT ? Theme.TEXT : c == Consciousness.DEAD ? Theme.TEXT_MUTED : Theme.WARN);
			boolean bleeding = p.getIsBleeding() && !dead;
			cellText(g, 1, 1, l, gy, gw, gh, I18n.t("vitals.bleeding"),
					I18n.t(bleeding ? "vitals.bleeding.active" : "vitals.bleeding.none"),
					bleeding ? Theme.ERROR : Theme.MONITOR);

			// תגובת ה-AI האחרונה
			if (aiH > 0) {
				float ay = gy + 2 * gh + 10 + 14;
				Paint.round(g, l, ay, r - l, aiH, 12, Theme.FILL_SOFT);
				float bar = rtl ? r - 3 : l;
				Paint.round(g, bar, ay + 8, 3, aiH - 16, 1.5f, Theme.alpha(Theme.MONITOR, 0.7f));
				Paint.paragraph(g, ai, aiF, Theme.TEXT_SOFT, l + 12, r - 12, ay + 11, 20);
			}
		}

		private float cellX(int col, float l, float gw) {
			int slot = I18n.rtl() ? 1 - col : col;
			return l + slot * (gw + 10);
		}

		private void cell(Graphics2D g, int col, int row, float l, float gy, float gw, float gh, String label,
				String value, String unit, Color c, int trend) {
			float x = cellX(col, l, gw), y = gy + row * (gh + 10);
			Paint.round(g, x, y, gw, gh, 12, Theme.FILL_SOFT);
			Paint.text(g, label, Theme.font(12f), Theme.TEXT_MUTED, x + 12, x + gw - 12, y + 20, -1);
			Font vf = Theme.font(Weight.SEMIBOLD, 22f);
			Font uf = Theme.font(11.5f);
			float vw = Paint.ltrWidth(g, value, vf), uw = Paint.ltrWidth(g, unit, uf);
			// מספר + יחידה תמיד משמאל לימין; מוצמדים לצד ההתחלה של התא
			float vx = I18n.rtl() ? x + gw - 12 - vw - 5 - uw : x + 12;
			Paint.ltr(g, value, vf, c, vx, y + 50);
			Paint.ltr(g, unit, uf, Theme.TEXT_MUTED, vx + vw + 5, y + 50);
			if (trend != 0) {
				float ax = I18n.rtl() ? x + 16 : x + gw - 16, ay = y + 42;
				arrow(g, ax, ay, trend > 0, trend > 0 ? Theme.WARN : Theme.ERROR);
			}
		}

		private void cellText(Graphics2D g, int col, int row, float l, float gy, float gw, float gh, String label,
				String value, Color c) {
			float x = cellX(col, l, gw), y = gy + row * (gh + 10);
			Paint.round(g, x, y, gw, gh, 12, Theme.FILL_SOFT);
			Paint.text(g, label, Theme.font(12f), Theme.TEXT_MUTED, x + 12, x + gw - 12, y + 20, -1);
			Paint.text(g, value, Theme.font(Weight.MEDIUM, 16f), c, x + 12, x + gw - 12, y + 47, -1);
		}

		private void arrow(Graphics2D g, float cx, float cy, boolean up, Color c) {
			java.awt.geom.Path2D t = new java.awt.geom.Path2D.Float();
			float d = up ? -1 : 1;
			t.moveTo(cx - 5, cy - 3 * d);
			t.lineTo(cx + 5, cy - 3 * d);
			t.lineTo(cx, cy + 4 * d);
			t.closePath();
			g.setColor(c);
			g.fill(t);
		}

		/** מצב תאימות: טקסט גולמי כפי שהגיע (לפני המעבר ל-showPatient). */
		private void paintRaw(Graphics2D g, int w, float l, float r) {
			String text = rawPatientText + (rawAiText != null ? "\n\n" + rawAiText : "");
			Font f = Theme.font(13.5f);
			float h = Math.min(height(), Paint.wrappedHeight(text, f, g.getFontRenderContext(), r - l, 20) + 36);
			Paint.round(g, 0, 0, w, h, 18, Theme.HUD_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 18, Theme.HAIRLINE, 1f);
			Paint.paragraph(g, text, f, Theme.TEXT_SOFT, l, r, 18, 20);
		}
	}

	private final class Crosshair extends CanvasSprite {
		Crosshair() {
			super(assetManager, "HudCrosshair", 320, 96);
		}

		@Override
		protected void paint(Graphics2D g) {
			float cx = width() / 2f, cy = 20;
			boolean on = aim != null;
			g.setStroke(new java.awt.BasicStroke(1.6f));
			g.setColor(new Color(0, 0, 0, 90));
			g.draw(new java.awt.geom.Ellipse2D.Float(cx - 10, cy - 9, 20, 20));
			g.setColor(on ? Theme.TEXT : new Color(236, 232, 222, 170));
			g.draw(new java.awt.geom.Ellipse2D.Float(cx - 10, cy - 10, 20, 20));
			Paint.dot(g, cx, cy, 2f, on ? Theme.PRIMARY : Theme.TEXT);
			if (!on) {
				return;
			}
			// תווית קטנה מתחת לכוונת: שם הפצוע ומה אפשר לעשות
			String name = I18n.patient(aim.getId());
			String hint = I18n.t("hud.lmb") + "   " + I18n.t("hud.rmb");
			Font nf = Theme.font(Weight.MEDIUM, 14f), hf = Theme.font(11.5f);
			g.setFont(nf);
			float w1 = ui.kit.Text.width(g, name);
			g.setFont(hf);
			float w2 = ui.kit.Text.width(g, hint);
			float bw = Math.max(w1, w2) + 28, bx = cx - bw / 2f;
			Paint.round(g, bx, 40, bw, 50, 12, Theme.HUD_PANEL);
			Paint.roundStroke(g, bx, 40, bw, 50, 12, Theme.HAIRLINE, 1f);
			Paint.text(g, name, nf, Theme.TEXT, bx, bx + bw, 60, 0);
			Paint.text(g, hint, hf, Theme.TEXT_2, bx, bx + bw, 79, 0);
		}
	}

	private final class Progress extends CanvasSprite {
		Patient target;

		Progress() {
			super(assetManager, "HudProgress", 400, 84);
		}

		@Override
		protected void paint(Graphics2D g) {
			int w = width(), h = height();
			Paint.round(g, 0, 0, w, h, 16, Theme.HUD_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 16, Theme.HAIRLINE, 1f);
			float l = 20, r = w - 20;
			String title = I18n.t("hud.treating") + (target != null ? ": " + I18n.patient(target.getId()) : "");
			Paint.text(g, title, Theme.font(Weight.MEDIUM, 15f), Theme.TEXT, l, r, 32, -1);
			boolean known = treatmentTargetDuration >= 0;
			String sub = known
					? I18n.t("hud.secondsLeft",
							(int) Math.ceil(Math.max(0, treatmentTargetDuration - treatmentElapsedSinceKnown)))
					: I18n.t("hud.waitingAi");
			Paint.text(g, sub, Theme.font(12.5f), Theme.TEXT_2, l, r, 32, 1);
			float by = 52, bw = r - l;
			Paint.round(g, l, by, bw, 8, 4, new Color(255, 255, 255, 22));
			if (known) {
				float fw = Math.max(8, bw * fraction());
				Paint.round(g, I18n.rtl() ? r - fw : l, by, fw, 8, 4, Theme.MONITOR);
			} else {
				// ממתינים לתשובה: מקטע קצר באמצע, בלי להעמיד פנים שיש התקדמות
				Paint.round(g, l + bw * 0.42f, by, bw * 0.16f, 8, 4, Theme.alpha(Theme.TEXT, 0.35f));
			}
		}
	}

	private final class Result extends CanvasSprite {
		private Patient patient;
		private AiTreatmentOutcome outcome;
		private int left;

		Result() {
			super(assetManager, "HudResult", 600, 170);
		}

		void set(Patient p, AiTreatmentOutcome o, int itemLeft) {
			patient = p;
			outcome = o;
			left = itemLeft;
		}

		@Override
		protected void paint(Graphics2D g) {
			if (outcome == null) {
				return;
			}
			int w = width();
			float l = 22, r = w - 22;
			boolean failed = outcome.notEvaluated();
			String msg = failed ? I18n.aiError(outcome.error()) : outcome.message();
			if (msg == null) {
				msg = "";
			}
			Font mf = Theme.font(14.5f);
			String item = outcome.itemUsed();
			boolean hasItem = !failed && item != null && !item.isBlank() && !item.equalsIgnoreCase("none");
			float mh = Paint.wrappedHeight(msg, mf, g.getFontRenderContext(), r - l, 21);
			float h = Math.min(height(), 44 + mh + (hasItem ? 30 : 0) + 14);
			float y0 = height() - h; // מוצמד לתחתית הקנבס
			Paint.round(g, 0, y0, w, h, 16, Theme.HUD_PANEL);
			Paint.roundStroke(g, 0, y0, w, h, 16, Theme.HAIRLINE, 1f);
			Color accent = failed ? Theme.WARN : Theme.MONITOR;
			float dotX = I18n.rtl() ? r - 4 : l + 4;
			Paint.dot(g, dotX, y0 + 24, 4f, accent);
			String head = I18n.t("hud.resultOf", patient != null ? I18n.patient(patient.getId()) : "");
			float hl = I18n.rtl() ? l : l + 16, hr = I18n.rtl() ? r - 16 : r;
			Paint.text(g, head, Theme.font(Weight.MEDIUM, 13f), Theme.TEXT_2, hl, hr, y0 + 29, -1);
			float y = Paint.paragraph(g, msg, mf, Theme.TEXT, l, r, y0 + 40, 21);
			if (hasItem) {
				String line = left >= 0 ? I18n.t("hud.itemUsed", I18n.item(item), left) : I18n.item(item);
				Paint.text(g, line, Theme.font(12.5f), Theme.TEXT_MUTED, l, r, y + 18, -1);
			}
		}
	}

	private final class Hints extends CanvasSprite {
		Hints() {
			super(assetManager, "HudHints", 280, 34);
		}

		@Override
		protected void paint(Graphics2D g) {
			String[][] keys = { { "I", I18n.t("hud.kit") }, { "F", I18n.t("hud.end") } };
			Font kf = Theme.font(Weight.MEDIUM, 11.5f), tf = Theme.font(12.5f);
			boolean rtl = I18n.rtl();
			// מוצמד לפינה: בעברית לשמאל (מתחילים משמאל), באנגלית לימין
			float total = 0;
			float[] ws = new float[keys.length];
			for (int i = 0; i < keys.length; i++) {
				g.setFont(tf);
				ws[i] = 22 + 8 + ui.kit.Text.width(g, keys[i][1]) + 14;
				total += ws[i];
			}
			float x = rtl ? 0 : width() - total;
			Paint.round(g, x, 0, total, 34, 17, Theme.HUD_PANEL);
			Paint.roundStroke(g, x, 0, total, 34, 17, Theme.HAIRLINE, 1f);
			float cx = rtl ? x + total : x;
			for (int i = 0; i < keys.length; i++) {
				float bx = rtl ? cx - ws[i] : cx;
				float capX = rtl ? bx + ws[i] - 8 - 22 : bx + 8;
				Paint.round(g, capX, 6, 22, 22, 6, Theme.FILL_HOVER);
				Paint.text(g, keys[i][0], kf, Theme.TEXT, capX, capX + 22, 21, 0);
				float tl = rtl ? bx + 6 : capX + 30, tr = rtl ? capX - 8 : bx + ws[i] - 6;
				Paint.text(g, keys[i][1], tf, Theme.TEXT_2, tl, tr, 22, -1);
				cx += rtl ? -ws[i] : ws[i];
			}
		}
	}
}
