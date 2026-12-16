package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;

import ui.kit.Paint;
import ui.kit.Text;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * רכיב טעינה משותף למסך הפתיחה ולחלון התחקיר: קו א.ק.ג. שנע על המסך ומצייר
 * פעימה בערך כל שנייה, ומתחתיו רשימת שלבים שכל אחד מקבל סימן כשהוא מסתיים.
 * הכול מצויר ב-Java2D (גם הסימנים), בלי קבצי תמונה. בטוח לקרוא לו מכל thread:
 * העדכונים עוברים ל-EDT.
 */
public class LoadingPanel extends JComponent {

	public static final Color OLIVE = new Color(58, 72, 43);
	public static final Color SAND = new Color(240, 237, 227);
	private static final Color TRACE = Theme.MONITOR;
	private static final Color MONITOR_BG = new Color(8, 11, 8, 200);
	private static final Color GRID = new Color(95, 197, 135, 18);
	private static final Color MUTED = Theme.TEXT_MUTED;
	private static final Color WARN = Theme.WARN;
	private static final Color FAIL = Theme.ERROR;

	public enum State {
		PENDING, RUNNING, OK, WARN, FAIL
	}

	private static final class Step {
		final String label;
		State state = State.PENDING;
		String detail = "";

		Step(String label) {
			this.label = label;
		}
	}

	private static final int TRACE_H = 92;
	private static final int ROW_H = 30;
	private static final int PAD = 22;
	private static final double PX_PER_SEC = 150; // מהירות הסריקה; פעימה כל שנייה

	private final List<Step> steps = new ArrayList<>();
	private final Timer timer;
	private final Font labelFont = Theme.font(15f);
	private final Font detailFont = Theme.font(12.5f);

	private float[] ys = new float[0]; // גובה הקו לכל עמודת פיקסלים (NaN = עוד לא צויר)
	private double head; // מיקום ראש הסריקה בפיקסלים
	private double clock; // זמן הסימולציה של הא.ק.ג. בשניות
	private long lastNanos = System.nanoTime();
	private boolean beating = true;

	public LoadingPanel(List<String> stepLabels) {
		setSteps(stepLabels);
		setOpaque(false);
		timer = new Timer(1000 / 30, e -> tick());
		timer.start();
	}

	/** מחליף את רשימת השלבים (למשל בניסיון חוזר של התחקיר). */
	public void setSteps(List<String> stepLabels) {
		onEdt(() -> {
			steps.clear();
			stepLabels.forEach(l -> steps.add(new Step(l)));
			revalidate();
			repaint();
		});
	}

	public void start(int i) {
		set(i, State.RUNNING, "");
	}

	public void ok(int i, String detail) {
		set(i, State.OK, detail);
	}

	public void warn(int i, String detail) {
		set(i, State.WARN, detail);
	}

	public void fail(int i, String detail) {
		set(i, State.FAIL, detail);
	}

	/** עוצר את הקו (קו ישר) - למשל כשיש כשל שמחכה להחלטה. */
	public void setBeating(boolean on) {
		onEdt(() -> beating = on);
	}

	/** חובה לקרוא כשהרכיב יורד מהמסך, כדי שהטיימר לא ימשיך לרוץ. */
	public void stop() {
		onEdt(timer::stop);
	}

	private void set(int i, State s, String detail) {
		onEdt(() -> {
			if (i >= 0 && i < steps.size()) {
				steps.get(i).state = s;
				steps.get(i).detail = detail == null ? "" : detail;
				repaint();
			}
		});
	}

	private static void onEdt(Runnable r) {
		if (SwingUtilities.isEventDispatchThread()) {
			r.run();
		} else {
			SwingUtilities.invokeLater(r);
		}
	}

	@Override
	public Dimension getPreferredSize() {
		return new Dimension(440, TRACE_H + 18 + steps.size() * ROW_H + 10);
	}

	// ---------------------------------------------------------------- א.ק.ג.

	private void tick() {
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - lastNanos) / 1e9);
		lastNanos = now;
		advance(dt);
		repaint(0, 0, getWidth(), TRACE_H);
	}

	/** מקדם את הסריקה ב-dt שניות וממלא את העמודות שהראש עבר בהן. נגיש לבדיקות. */
	void advance(double dt) {
		int w = Math.max(1, getWidth() - 2 * PAD);
		if (ys.length != w) {
			ys = new float[w];
			java.util.Arrays.fill(ys, Float.NaN);
			head = 0;
		}
		double pixels = dt * PX_PER_SEC;
		int from = (int) head;
		head += pixels;
		clock += dt;
		int to = (int) head;
		for (int x = from; x <= to; x++) {
			double t = clock - (to - x) / PX_PER_SEC;
			ys[Math.floorMod(x, w)] = beating ? (float) ecg(t) : 0f;
		}
		head %= w;
	}

	/** פעימה אחת בשנייה: גלי P, QRS ו-T כסכום של גאוסיאנים. */
	static double ecg(double t) {
		double p = t - Math.floor(t);
		return g(p, 0.16, 0.025, 0.10) + g(p, 0.27, 0.009, -0.12) + g(p, 0.30, 0.011, 1.0)
				+ g(p, 0.33, 0.011, -0.28) + g(p, 0.56, 0.045, 0.24);
	}

	private static double g(double x, double mu, double sigma, double amp) {
		double d = (x - mu) / sigma;
		return amp * Math.exp(-0.5 * d * d);
	}

	// ---------------------------------------------------------------- ציור

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		if (isOpaque()) {
			g.setColor(getBackground());
			g.fillRect(0, 0, getWidth(), getHeight());
		}
		paintTrace(g);
		paintSteps(g);
		g.dispose();
	}

	/** מסך מוניטור כהה ועגול עם רשת עדינה וקו ירוק זוהר. */
	private void paintTrace(Graphics2D g) {
		int w = getWidth() - 2 * PAD, top = 6, h = TRACE_H - 12, mid = top + (int) (h * 0.64);
		Paint.round(g, PAD - 10, top, w + 20, h, 14, MONITOR_BG);
		Paint.roundStroke(g, PAD - 10, top, w + 20, h, 14, Theme.HAIRLINE, 1f);
		g.setColor(GRID);
		g.setStroke(new BasicStroke(1f));
		for (int x = PAD + 10; x < PAD + w; x += 22) {
			g.drawLine(x, top + 8, x, top + h - 8);
		}
		for (int y = top + 12; y < top + h - 6; y += 22) {
			g.drawLine(PAD, y, PAD + w, y);
		}
		if (ys.length != w || w <= 0) {
			return;
		}
		int gap = 26; // הקטע הריק לפני הראש, כמו במוניטור אמיתי
		int hx = (int) head;
		Path2D path = new Path2D.Float();
		boolean pen = false;
		for (int x = 0; x < w; x++) {
			int ahead = Math.floorMod(x - hx, w);
			float v = ys[x];
			if (Float.isNaN(v) || (ahead > 0 && ahead < gap)) {
				pen = false;
				continue;
			}
			double y = mid - v * h * 0.55;
			if (pen) {
				path.lineTo(PAD + x, y);
			} else {
				path.moveTo(PAD + x, y);
				pen = true;
			}
		}
		g.setColor(Theme.alpha(TRACE, 0.18f));
		g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(path);
		g.setColor(TRACE);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(path);
		float hv = ys[Math.floorMod(hx, w)];
		if (!Float.isNaN(hv)) {
			int hy = (int) (mid - hv * h * 0.55);
			Paint.dot(g, PAD + hx, hy, 7, Theme.alpha(TRACE, 0.25f));
			Paint.dot(g, PAD + hx, hy, 3.5f, Theme.TEXT);
		}
	}

	private void paintSteps(Graphics2D g) {
		boolean rtl = i18n.I18n.rtl();
		int l = PAD, r = getWidth() - PAD;
		int y = TRACE_H + 8;
		for (Step s : steps) {
			int cy = y + ROW_H / 2;
			paintMark(g, s.state, rtl ? r - 9 : l + 9, cy);
			float tl = rtl ? l : l + 28, tr = rtl ? r - 28 : r;
			Color c = s.state == State.PENDING ? MUTED : s.state == State.RUNNING ? Theme.TEXT : Theme.TEXT_SOFT;
			g.setFont(labelFont);
			float lw = Text.width(g, s.label);
			Paint.text(g, s.label, labelFont, c, tl, tr, cy + 5, -1);
			if (!s.detail.isEmpty()) {
				Color dc = s.state == State.FAIL ? FAIL : s.state == State.WARN ? WARN : MUTED;
				float maxW = tr - tl - lw - 16;
				String d = Paint.fit(g, s.detail, detailFont, maxW);
				Paint.text(g, d, detailFont, dc, tl, tr, cy + 5, 1);
			}
			y += ROW_H;
		}
	}

	private void paintMark(Graphics2D g, State state, int cx, int cy) {
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		switch (state) {
		case PENDING -> {
			g.setColor(new Color(255, 255, 255, 50));
			g.setStroke(new BasicStroke(1.4f));
			g.drawOval(cx - 7, cy - 7, 14, 14);
		}
		case RUNNING -> {
			// קשת מסתובבת
			g.setColor(new Color(255, 255, 255, 30));
			g.drawOval(cx - 7, cy - 7, 14, 14);
			g.setColor(Theme.TEXT);
			int a = (int) ((clock * 360) % 360);
			g.drawArc(cx - 7, cy - 7, 14, 14, -a, 100);
		}
		case OK -> {
			Paint.dot(g, cx, cy, 9, Theme.alpha(TRACE, 0.2f));
			g.setColor(TRACE);
			Path2D p = new Path2D.Float();
			p.moveTo(cx - 4, cy);
			p.lineTo(cx - 1, cy + 3);
			p.lineTo(cx + 4.5f, cy - 3.5f);
			g.draw(p);
		}
		case WARN -> {
			Paint.dot(g, cx, cy, 9, Theme.alpha(WARN, 0.2f));
			g.setColor(WARN);
			g.drawLine(cx, cy - 4, cx, cy + 1);
			g.fillOval(cx - 1, cy + 3, 3, 3);
		}
		case FAIL -> {
			Paint.dot(g, cx, cy, 9, Theme.alpha(FAIL, 0.2f));
			g.setColor(FAIL);
			g.drawLine(cx - 3, cy - 3, cx + 3, cy + 3);
			g.drawLine(cx + 3, cy - 3, cx - 3, cy + 3);
		}
		}
	}

	/** הרכיב צריך repaint מלא כשהקשת של שלב פעיל מסתובבת. */
	@Override
	public void repaint(long tm, int x, int y, int width, int height) {
		boolean running = steps.stream().anyMatch(s -> s.state == State.RUNNING);
		if (running && height == TRACE_H) {
			super.repaint(tm, 0, 0, getWidth(), getHeight());
		} else {
			super.repaint(tm, x, y, width, height);
		}
	}
}
