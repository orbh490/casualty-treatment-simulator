package game.ui.hud;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.HashMap;
import java.util.Map;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.Consciousness;
import model.Patient;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * כרטיס הפצוע הנצפה: שם, פציעה וטריאז', דופק ולחץ דם עם מגמה, הכרה, דימום, ותגובת
 * ה-AI האחרונה. סריקת הא.ק.ג. ופעימת פס הדימום מצוירות עד 30 פעם בשנייה.
 */
public final class PatientCard extends CanvasSprite {

	private static final float ANIM_FRAME = 1f / 30f, SWEEP_SECONDS = 2.4f;
	/** בלי שינוי במדד כל כך הרבה שניות, המגמה חוזרת ל"יציב". */
	private static final int STEADY_SECONDS = 8;
	private static final int HR = 0, BP = 1;
	private static final int CELL_H = 104, STRIP_H = 38;
	/** שתי פעימות א.ק.ג., בתיבה של 128 על 22. */
	private static final float[] ECG_X = { 0, 20, 24, 28, 33, 36, 39, 42, 45, 60, 66, 72, 84, 88, 92, 97, 100, 103, 106,
			109, 128 };
	private static final float[] ECG_Y = { 15, 15, 13, 15, 15, 18, 2, 20, 15, 15, 12, 15, 15, 13, 15, 15, 18, 2, 20, 15,
			15 };

	/** המדדים האחרונים שנראו אצל פצוע, לאן השתנו (1 עלה, 1- ירד) ומתי. */
	private static final class Trend {
		final int[] last = new int[2], direction = new int[2], changedAt = new int[2];
	}

	private final Map<String, Trend> trends = new HashMap<>();
	private Patient patient;
	/** פצוע שהודעת התוצאה שלו על המסך; תגובת ה-AI שלו לא מוכפלת בכרטיס. */
	private Patient resultShown;
	private float anim, sinceRedraw;

	public PatientCard(AssetManager assets) {
		super(assets, "HudPatient", 340, 470);
	}

	/** null מסתיר את הכרטיס. seconds: זמן התרגיל, לחישוב המגמה. */
	public void show(Patient p, int seconds) {
		patient = p;
		if (p != null) {
			track(p, seconds);
		}
	}

	public Patient patient() {
		return patient;
	}

	public void setResultShown(Patient p) {
		resultShown = p;
	}

	/** מצייר מחדש ומצרף לשכבה, או מסיר אם אין פצוע. */
	public void refresh(Node layer) {
		if (patient == null) {
			detach();
			return;
		}
		redraw();
		attachTo(layer);
	}

	/** בכל פריים: מקדם את האנימציות, רק כשמוצג פצוע חי. */
	public void animate(float tpf) {
		if (patient == null || resolved() || !isAttached()) {
			return;
		}
		anim += tpf;
		sinceRedraw += tpf;
		if (sinceRedraw >= ANIM_FRAME) {
			sinceRedraw = 0f;
			redraw();
		}
	}

	private boolean resolved() {
		return patient.isDead() || patient.isEvacuated();
	}

	private void track(Patient p, int seconds) {
		int[] now = { p.getHeartRate(), p.getSystolicBP() };
		Trend t = trends.get(p.getId());
		if (t == null) {
			t = new Trend();
			trends.put(p.getId(), t);
		} else {
			for (int i = 0; i < now.length; i++) {
				if (now[i] != t.last[i]) {
					t.direction[i] = Integer.signum(now[i] - t.last[i]);
					t.changedAt[i] = seconds;
				} else if (seconds - t.changedAt[i] > STEADY_SECONDS) {
					t.direction[i] = 0;
				}
			}
		}
		System.arraycopy(now, 0, t.last, 0, now.length);
	}

	// ---------------------------------------------------------------- ציור

	@Override
	protected void paint(Graphics2D g) {
		int w = width();
		String ai = resultShown == patient ? null : patient.getAiMessage();
		Font aiF = Theme.font(13.5f);
		float aiH = ai == null || ai.isBlank() ? 0
				: Paint.wrappedHeight(ai, aiF, g.getFontRenderContext(), w - 20 - 28, 20) + 22;
		float bodyH = resolved() ? 54 : CELL_H + 8 + STRIP_H;
		float h = Math.min(height(), 70 + bodyH + 10 + (aiH > 0 ? aiH + 10 : 0));
		Paint.panel(g, 0, 0, w, h, 18, Theme.HUD_PANEL);
		head(g, 16, w - 16);

		float l = 10, r = w - 10, y = 70;
		if (resolved()) {
			outcome(g, l, r, y);
			y += 54;
		} else {
			float cw = (r - l - 8) / 2f;
			boolean rtl = I18n.rtl();
			heartRate(g, rtl ? r - cw : l, y, cw);
			bloodPressure(g, rtl ? l : l + cw + 8, y, cw);
			y += CELL_H + 8;
			bleeding(g, l, r, y);
			y += STRIP_H + 10;
		}
		if (aiH > 0) {
			Paint.round(g, l, y, r - l, aiH, 12, Theme.FILL_SOFT);
			float bar = I18n.rtl() ? r - 3 : l;
			Paint.round(g, bar, y + 8, 3, aiH - 16, 1.5f, Theme.alpha(Theme.MONITOR, 0.7f));
			Paint.paragraph(g, ai, aiF, Theme.TEXT_SOFT, l + 14, r - 14, y + 11, 20);
		}
	}

	/** שם, תג טריאז' ופציעה. */
	private void head(Graphics2D g, float l, float r) {
		Paint.text(g, I18n.patient(patient.getId()), Theme.font(Weight.SEMIBOLD, 21f), Theme.TEXT, l, r, 36, -1);
		int tag = patient.isDead() ? 4 : patient.isTriageLocked() ? patient.getTriagePriority() : 0;
		Paint.triageTag(g, tag, l, r, 16, 24, 11, Theme.font(Weight.MEDIUM, 12f), 16.5f);
		Font f = Theme.font(13f);
		Paint.text(g, Paint.fit(g, I18n.injury(patient.getInjuryDescription()), f, r - l), f, Theme.TEXT_2, l, r, 58,
				-1);
	}

	/** פונה או מת: שורה אחת במקום המדדים. */
	private void outcome(Graphics2D g, float l, float r, float y) {
		boolean dead = patient.isDead();
		String txt = dead ? I18n.t("hud.deadTxt")
				: I18n.t("hud.evacTxt", patient.isTriageLocked() ? I18n.triage(patient.getTriagePriority())
						: I18n.t("triage.none"));
		Paint.round(g, l, y, r - l, 44, 12, dead ? new Color(255, 255, 255, 14) : Theme.alpha(Theme.MONITOR, 0.14f));
		Paint.text(g, txt, Theme.font(Weight.MEDIUM, 15f), dead ? Theme.TEXT_2 : Theme.TEXT, l + 14, r - 14, y + 28,
				-1);
	}

	private void heartRate(Graphics2D g, float x, float y, float cw) {
		boolean rtl = I18n.rtl();
		cellHead(g, x, y, cw, I18n.t("vitals.hr"), HR);
		Font big = Theme.font(Weight.MEDIUM, 38f);
		String hr = String.valueOf(patient.getHeartRate());
		Paint.ltr(g, hr, big, Theme.MONITOR, rtl ? x + cw - 12 - Paint.ltrWidth(g, hr, big) : x + 12, y + 64);
		ecgLine(g, rtl ? x + cw - 12 - 118 : x + 12, y + 74, 118, 18);
	}

	private void bloodPressure(Graphics2D g, float x, float y, float cw) {
		cellHead(g, x, y, cw, I18n.t("vitals.bp"), BP);
		Font big = Theme.font(Weight.MEDIUM, 38f), mid = Theme.font(Weight.MEDIUM, 20f);
		String sys = String.valueOf(patient.getSystolicBP()), dia = "/" + patient.getDiastolicBP();
		float sw = Paint.ltrWidth(g, sys, big), dw = Paint.ltrWidth(g, dia, mid);
		float sx = I18n.rtl() ? x + cw - 12 - sw - dw : x + 12;
		Paint.ltr(g, sys, big, Theme.BP, sx, y + 64);
		Paint.ltr(g, dia, mid, Theme.TEXT_2, sx + sw, y + 64);
		Consciousness c = patient.getConsciousness();
		Paint.text(g, I18n.consciousness(c), Theme.font(12.5f), c == Consciousness.ALERT ? Theme.TEXT_2 : Theme.WARN,
				x + 12, x + cw - 12, y + 88, -1);
	}

	/** פס הדימום: אדום ופועם באיטיות (מחזור של 1.6 שניות) כל עוד הדימום פעיל. */
	private void bleeding(Graphics2D g, float l, float r, float y) {
		boolean rtl = I18n.rtl(), active = patient.getIsBleeding();
		float pulse = 0.32f - 0.10f * (float) Math.cos(anim * 2 * Math.PI / 1.6);
		Paint.round(g, l, y, r - l, STRIP_H, 10,
				active ? new Color(201, 58, 49, Math.round(pulse * 255)) : Theme.alpha(Theme.MONITOR, 0.12f));
		float dx = rtl ? r - 14 - 11 : l + 14;
		drop(g, dx, y + 12, active ? Theme.BP : Theme.MONITOR);
		Paint.text(g, I18n.t(active ? "hud.bleeding" : "hud.controlled"), Theme.font(Weight.MEDIUM, 14f), Theme.TEXT,
				rtl ? l + 14 : dx + 19, rtl ? dx - 8 : r - 14, y + 24, -1);
	}

	/** כותרת תא: שם המדד בצד ההתחלה ומילת מגמה צבעונית בצד הסוף. */
	private void cellHead(Graphics2D g, float x, float y, float cw, String label, int vital) {
		int trend = trends.get(patient.getId()).direction[vital];
		Paint.round(g, x, y, cw, CELL_H, 12, Theme.FILL_SOFT);
		Paint.text(g, label, Theme.font(11.5f), Theme.TEXT_MUTED, x + 12, x + cw - 12, y + 20, -1);
		String word = I18n.t(trend > 0 ? "hud.trend.up" : trend < 0 ? "hud.trend.down" : "hud.trend.steady");
		// מחמיר: דופק עולה או לחץ יורד. משתפר: ההפך.
		boolean worse = vital == HR ? trend > 0 : trend < 0;
		Color c = trend == 0 ? Theme.TEXT_MUTED : worse ? Theme.BP : Theme.MONITOR;
		Paint.text(g, word, Theme.font(11.5f), c, x + 12, x + cw - 12, y + 20, 1);
	}

	/** קו א.ק.ג. קטן (שתי פעימות), כמו בעיצוב. */
	private void ecgLine(Graphics2D g, float x, float y, float w, float h) {
		Path2D path = new Path2D.Float();
		for (int i = 0; i < ECG_X.length; i++) {
			float ax = x + ECG_X[i] / 128f * w, ay = y + ECG_Y[i] / 22f * h;
			if (i == 0) {
				path.moveTo(ax, ay);
			} else {
				path.lineTo(ax, ay);
			}
		}
		g.setStroke(Paint.pen(1.5f));
		// קו עמום מלא, ומעליו סריקה שמתקדמת משמאל לימין כל 2.4 שניות
		g.setColor(Theme.alpha(Theme.MONITOR, 0.22f));
		g.draw(path);
		float t = (anim % SWEEP_SECONDS) / SWEEP_SECONDS;
		float head = x + t * w;
		Shape clip = g.getClip();
		g.clipRect((int) Math.floor(x - 2), (int) Math.floor(y - 2), (int) Math.ceil(head - x + 2), (int) Math.ceil(h + 4));
		g.setColor(Theme.MONITOR);
		g.draw(path);
		g.setClip(clip);
		// נקודה זוהרת בראש הסריקה
		float hy = y + ecgY(t * 128f) / 22f * h;
		g.setColor(Theme.alpha(Theme.MONITOR, 0.35f));
		g.fill(new Ellipse2D.Float(head - 4, hy - 4, 8, 8));
		g.setColor(Theme.MONITOR);
		g.fill(new Ellipse2D.Float(head - 2, hy - 2, 4, 4));
	}

	/** גובה הקו (ביחידות 0..22) בנקודה at על ציר 0..128. */
	private static float ecgY(float at) {
		for (int i = 1; i < ECG_X.length; i++) {
			if (at <= ECG_X[i]) {
				float k = (at - ECG_X[i - 1]) / Math.max(0.001f, ECG_X[i] - ECG_X[i - 1]);
				return ECG_Y[i - 1] + k * (ECG_Y[i] - ECG_Y[i - 1]);
			}
		}
		return ECG_Y[ECG_Y.length - 1];
	}

	private static void drop(Graphics2D g, float x, float y, Color c) {
		Path2D d = new Path2D.Float();
		d.moveTo(x + 5.5f, y);
		d.curveTo(x + 3.5f, y + 4, x, y + 7, x, y + 10);
		d.curveTo(x, y + 13.2f, x + 2.5f, y + 15, x + 5.5f, y + 15);
		d.curveTo(x + 8.5f, y + 15, x + 11, y + 13.2f, x + 11, y + 10);
		d.curveTo(x + 11, y + 7, x + 7.5f, y + 4, x + 5.5f, y);
		d.closePath();
		g.setColor(c);
		g.fill(d);
	}
}
