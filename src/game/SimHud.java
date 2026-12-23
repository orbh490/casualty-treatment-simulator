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
	/** שעון האנימציות בכרטיס הפצוע (סריקת א.ק.ג. ופעימת פס הדימום). */
	private float anim;
	private float animSinceRedraw;
	private static final float ANIM_FRAME = 1f / 30f;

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
		// אנימציות הכרטיס: מציירים מחדש עד 30 פעם בשנייה, רק כשמוצג פצוע חי
		if (shown != null && !shown.isDead() && !shown.isEvacuated() && card.isAttached()) {
			anim += tpf;
			animSinceRedraw += tpf;
			if (animSinceRedraw >= ANIM_FRAME) {
				animSinceRedraw = 0f;
				card.redraw();
			}
		}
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
			super(assetManager, "HudPatient", 340, 470);
		}

		@Override
		protected void paint(Graphics2D g) {
			int w = width();
			boolean rtl = I18n.rtl();
			if (shown == null) {
				paintRaw(g, w, 20, w - 20);
				return;
			}
			Patient p = shown;
			// בזמן שהודעת התוצאה של אותו פצוע מוצגת, לא מכפילים אותה בכרטיס
			String ai = resultAge >= 0 && result.patient == p ? null : p.getAiMessage();
			Font aiF = Theme.font(13.5f);
			float aiH = ai == null || ai.isBlank() ? 0
					: Paint.wrappedHeight(ai, aiF, g.getFontRenderContext(), w - 20 - 28, 20) + 22;
			boolean resolved = p.isDead() || p.isEvacuated();
			float bodyH = resolved ? 54 : 104 + 8 + 38;
			float h = Math.min(height(), 70 + bodyH + 10 + (aiH > 0 ? aiH + 10 : 0));
			Paint.round(g, 0, 0, w, h, 18, Theme.HUD_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 18, Theme.HAIRLINE, 1f);

			// שם, תג טריאז' ופציעה
			float l = 16, r = w - 16;
			Paint.text(g, I18n.patient(p.getId()), Theme.font(Weight.SEMIBOLD, 21f), Theme.TEXT, l, r, 36, -1);
			triageTag(g, p, l, 16, !rtl, r);
			Paint.text(g, Paint.fit(g, I18n.injury(p.getInjuryDescription()), Theme.font(13f), r - l),
					Theme.font(13f), Theme.TEXT_2, l, r, 58, -1);

			float y = 70, il = 10, ir = w - 10;
			if (resolved) {
				String txt = p.isDead() ? I18n.t("hud.deadTxt")
						: I18n.t("hud.evacTxt", p.isTriageLocked() ? I18n.triage(p.getTriagePriority())
								: I18n.t("triage.none"));
				Color bg = p.isDead() ? new Color(255, 255, 255, 14) : Theme.alpha(Theme.MONITOR, 0.14f);
				Paint.round(g, il, y, ir - il, 44, 12, bg);
				Paint.text(g, txt, Theme.font(Weight.MEDIUM, 15f), p.isDead() ? Theme.TEXT_2 : Theme.TEXT, il + 14,
						ir - 14, y + 28, -1);
				y += 54;
			} else {
				float cw = (ir - il - 8) / 2f, ch = 104;
				float hrX = rtl ? ir - cw : il, bpX = rtl ? il : il + cw + 8;
				// דופק
				cellHead(g, hrX, y, cw, I18n.t("vitals.hr"), trend(p, 0), true);
				Font big = Theme.font(Weight.MEDIUM, 38f);
				String hr = String.valueOf(p.getHeartRate());
				float hw = Paint.ltrWidth(g, hr, big);
				Paint.ltr(g, hr, big, Theme.MONITOR, rtl ? hrX + cw - 12 - hw : hrX + 12, y + 64);
				ecgLine(g, rtl ? hrX + cw - 12 - 118 : hrX + 12, y + 74, 118, 18);
				// לחץ דם
				cellHead(g, bpX, y, cw, I18n.t("vitals.bp"), trend(p, 1), false);
				String sys = String.valueOf(p.getSystolicBP()), dia = "/" + p.getDiastolicBP();
				Font mid = Theme.font(Weight.MEDIUM, 20f);
				float sw = Paint.ltrWidth(g, sys, big), dw = Paint.ltrWidth(g, dia, mid);
				float sx = rtl ? bpX + cw - 12 - sw - dw : bpX + 12;
				Paint.ltr(g, sys, big, Theme.BP, sx, y + 64);
				Paint.ltr(g, dia, mid, Theme.TEXT_2, sx + sw, y + 64);
				Consciousness c = p.getConsciousness();
				Paint.text(g, I18n.consciousness(c), Theme.font(12.5f),
						c == Consciousness.ALERT ? Theme.TEXT_2 : Theme.WARN, bpX + 12, bpX + cw - 12, y + 88, -1);
				y += ch + 8;

				// פס דימום
				boolean bleeding = p.getIsBleeding();
				// פעימה איטית בזמן דימום (0.22 עד 0.42, מחזור של 1.6 שניות), כמו בעיצוב
				float pulse = 0.32f - 0.10f * (float) Math.cos(anim * 2 * Math.PI / 1.6);
				Paint.round(g, il, y, ir - il, 38, 10,
						bleeding ? new Color(201, 58, 49, Math.round(pulse * 255)) : Theme.alpha(Theme.MONITOR, 0.12f));
				Color drop = bleeding ? Theme.BP : Theme.MONITOR;
				float dx = rtl ? ir - 14 - 11 : il + 14;
				drop(g, dx, y + 12, drop);
				float tl = rtl ? il + 14 : dx + 19, tr = rtl ? dx - 8 : ir - 14;
				Paint.text(g, I18n.t(bleeding ? "hud.bleeding" : "hud.controlled"), Theme.font(Weight.MEDIUM, 14f),
						Theme.TEXT, tl, tr, y + 24, -1);
				y += 38 + 10;
			}

			// תגובת ה-AI האחרונה
			if (aiH > 0) {
				Paint.round(g, il, y, ir - il, aiH, 12, Theme.FILL_SOFT);
				float bar = rtl ? ir - 3 : il;
				Paint.round(g, bar, y + 8, 3, aiH - 16, 1.5f, Theme.alpha(Theme.MONITOR, 0.7f));
				Paint.paragraph(g, ai, aiF, Theme.TEXT_SOFT, il + 14, ir - 14, y + 11, 20);
			}
		}

		/** כותרת תא: שם המדד בצד ההתחלה ומילת מגמה צבעונית בצד הסוף. */
		private void cellHead(Graphics2D g, float x, float y, float cw, String label, int trend, boolean hr) {
			Paint.round(g, x, y, cw, 104, 12, Theme.FILL_SOFT);
			Paint.text(g, label, Theme.font(11.5f), Theme.TEXT_MUTED, x + 12, x + cw - 12, y + 20, -1);
			String word = I18n.t(trend > 0 ? "hud.trend.up" : trend < 0 ? "hud.trend.down" : "hud.trend.steady");
			// מחמיר: דופק עולה או לחץ יורד. משתפר: ההפך.
			boolean worse = hr ? trend > 0 : trend < 0;
			Color c = trend == 0 ? Theme.TEXT_MUTED : worse ? Theme.BP : Theme.MONITOR;
			Paint.text(g, word, Theme.font(11.5f), c, x + 12, x + cw - 12, y + 20, 1);
		}

		/** קו א.ק.ג. קטן (שתי פעימות), כמו בעיצוב. */
		private void ecgLine(Graphics2D g, float x, float y, float w, float h) {
			float[] px = { 0, 20, 24, 28, 33, 36, 39, 42, 45, 60, 66, 72, 84, 88, 92, 97, 100, 103, 106, 109, 128 };
			float[] py = { 15, 15, 13, 15, 15, 18, 2, 20, 15, 15, 12, 15, 15, 13, 15, 15, 18, 2, 20, 15, 15 };
			java.awt.geom.Path2D path = new java.awt.geom.Path2D.Float();
			for (int i = 0; i < px.length; i++) {
				float ax = x + px[i] / 128f * w, ay = y + py[i] / 22f * h;
				if (i == 0) {
					path.moveTo(ax, ay);
				} else {
					path.lineTo(ax, ay);
				}
			}
			g.setStroke(new java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_ROUND,
					java.awt.BasicStroke.JOIN_ROUND));
			// קו עמום מלא, ומעליו סריקה שמתקדמת משמאל לימין כל 2.4 שניות
			g.setColor(Theme.alpha(Theme.MONITOR, 0.22f));
			g.draw(path);
			float t = (anim % 2.4f) / 2.4f;
			float head = x + t * w;
			java.awt.Shape clip = g.getClip();
			g.clipRect((int) Math.floor(x - 2), (int) Math.floor(y - 2), (int) Math.ceil(head - x + 2), (int) Math.ceil(h + 4));
			g.setColor(Theme.MONITOR);
			g.draw(path);
			g.setClip(clip);
			// נקודה זוהרת בראש הסריקה
			float hy = y + ecgY(px, py, t * 128f) / 22f * h;
			g.setColor(Theme.alpha(Theme.MONITOR, 0.35f));
			g.fill(new java.awt.geom.Ellipse2D.Float(head - 4, hy - 4, 8, 8));
			g.setColor(Theme.MONITOR);
			g.fill(new java.awt.geom.Ellipse2D.Float(head - 2, hy - 2, 4, 4));
		}

		/** גובה הקו (ביחידות 0..22) בנקודה px על ציר 0..128. */
		private float ecgY(float[] px, float[] py, float at) {
			for (int i = 1; i < px.length; i++) {
				if (at <= px[i]) {
					float k = (at - px[i - 1]) / Math.max(0.001f, px[i] - px[i - 1]);
					return py[i - 1] + k * (py[i] - py[i - 1]);
				}
			}
			return py[py.length - 1];
		}

		private void drop(Graphics2D g, float x, float y, Color c) {
			java.awt.geom.Path2D d = new java.awt.geom.Path2D.Float();
			d.moveTo(x + 5.5f, y);
			d.curveTo(x + 3.5f, y + 4, x, y + 7, x, y + 10);
			d.curveTo(x, y + 13.2f, x + 2.5f, y + 15, x + 5.5f, y + 15);
			d.curveTo(x + 8.5f, y + 15, x + 11, y + 13.2f, x + 11, y + 10);
			d.curveTo(x + 11, y + 7, x + 7.5f, y + 4, x + 5.5f, y);
			d.closePath();
			g.setColor(c);
			g.fill(d);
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
			super(assetManager, "HudHints", 360, 34);
		}

		@Override
		protected void paint(Graphics2D g) {
			String[][] keys = { { "I", I18n.t("hud.kit") }, { "F", I18n.t("hud.end") },
					{ "Esc", I18n.t("hud.pause") } };
			Font kf = Theme.font(Weight.MEDIUM, 11.5f), tf = Theme.font(12.5f);
			boolean rtl = I18n.rtl();
			// מוצמד לפינה: בעברית לשמאל (מתחילים משמאל), באנגלית לימין
			float total = 0;
			float[] ws = new float[keys.length], caps = new float[keys.length];
			for (int i = 0; i < keys.length; i++) {
				g.setFont(kf);
				caps[i] = Math.max(22, ui.kit.Text.width(g, keys[i][0]) + 12);
				g.setFont(tf);
				ws[i] = caps[i] + 8 + ui.kit.Text.width(g, keys[i][1]) + 14;
				total += ws[i];
			}
			total += 5; // רווח אחרי המילה האחרונה, כמו לפני המקש הראשון
			float x = rtl ? 0 : width() - total;
			Paint.round(g, x, 0, total, 34, 17, Theme.HUD_PANEL);
			Paint.roundStroke(g, x, 0, total, 34, 17, Theme.HAIRLINE, 1f);
			float cx = rtl ? x + total : x;
			for (int i = 0; i < keys.length; i++) {
				float bx = rtl ? cx - ws[i] : cx;
				float capX = rtl ? bx + ws[i] - 8 - caps[i] : bx + 8;
				Paint.round(g, capX, 6, caps[i], 22, 6, Theme.FILL_HOVER);
				Paint.text(g, keys[i][0], kf, Theme.TEXT, capX, capX + caps[i], 21, 0);
				float tl = rtl ? bx + 6 : capX + caps[i] + 8, tr = rtl ? capX - 8 : bx + ws[i] - 6;
				Paint.text(g, keys[i][1], tf, Theme.TEXT_2, tl, tr, 22, -1);
				cx += rtl ? -ws[i] : ws[i];
			}
		}
	}
}
