package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.Path2D;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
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
	private static final Color TRACE = new Color(74, 104, 46);
	private static final Color GRID = new Color(222, 217, 200);
	private static final Color MUTED = new Color(128, 124, 110);
	private static final Color WARN = new Color(176, 120, 20);
	private static final Color FAIL = new Color(170, 40, 30);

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
	private final Font labelFont = new Font("Arial", Font.PLAIN, 15);
	private final Font detailFont = new Font("Arial", Font.PLAIN, 12);

	private float[] ys = new float[0]; // גובה הקו לכל עמודת פיקסלים (NaN = עוד לא צויר)
	private double head; // מיקום ראש הסריקה בפיקסלים
	private double clock; // זמן הסימולציה של הא.ק.ג. בשניות
	private long lastNanos = System.nanoTime();
	private boolean beating = true;

	public LoadingPanel(List<String> stepLabels) {
		setSteps(stepLabels);
		setOpaque(true);
		setBackground(SAND);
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
		g.setColor(getBackground());
		g.fillRect(0, 0, getWidth(), getHeight());
		paintTrace(g);
		paintSteps(g);
		g.dispose();
	}

	private void paintTrace(Graphics2D g) {
		int w = getWidth() - 2 * PAD, top = 14, h = TRACE_H - 24, mid = top + (int) (h * 0.68);
		g.setColor(GRID);
		g.setStroke(new BasicStroke(1f));
		for (int x = PAD; x <= PAD + w; x += 20) {
			g.drawLine(x, top, x, top + h);
		}
		for (int y = top; y <= top + h; y += 20) {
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
			double y = mid - v * h * 0.62;
			if (pen) {
				path.lineTo(PAD + x, y);
			} else {
				path.moveTo(PAD + x, y);
				pen = true;
			}
		}
		g.setColor(TRACE);
		g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(path);
		float hv = ys[Math.floorMod(hx, w)];
		if (!Float.isNaN(hv)) {
			g.setColor(OLIVE);
			int hy = (int) (mid - hv * h * 0.62);
			g.fillOval(PAD + hx - 4, hy - 4, 8, 8);
		}
	}

	private void paintSteps(Graphics2D g) {
		int right = getWidth() - PAD;
		int y = TRACE_H + 8;
		for (Step s : steps) {
			int cy = y + ROW_H / 2;
			paintMark(g, s.state, right - 9, cy);
			g.setFont(labelFont);
			g.setColor(s.state == State.PENDING ? MUTED : OLIVE);
			FontMetrics fm = g.getFontMetrics();
			int textRight = right - 28;
			drawRtl(g, s.label, textRight, cy + fm.getAscent() / 2 - 2);
			if (!s.detail.isEmpty()) {
				g.setFont(detailFont);
				g.setColor(s.state == State.FAIL ? FAIL : s.state == State.WARN ? WARN : MUTED);
				FontMetrics dm = g.getFontMetrics();
				int maxW = textRight - fm.stringWidth(s.label) - 16 - PAD;
				String d = fit(s.detail, dm, maxW);
				drawRtl(g, d, PAD + Math.min(maxW, dm.stringWidth(d)), cy + dm.getAscent() / 2 - 2);
			}
			y += ROW_H;
		}
	}

	/**
	 * מצייר טקסט עברי (גם עם מילים באנגלית בתוכו) בכיוון ימין-לשמאל, מיושר לימין
	 * ב-xRight. drawString רגיל מניח כיוון שמאל-לימין ומבלגן שורות מעורבות.
	 */
	private static void drawRtl(Graphics2D g, String text, int xRight, int baseline) {
		if (text.isEmpty()) {
			return;
		}
		AttributedString as = new AttributedString(text);
		as.addAttribute(TextAttribute.FONT, g.getFont());
		as.addAttribute(TextAttribute.RUN_DIRECTION, TextAttribute.RUN_DIRECTION_RTL);
		TextLayout layout = new TextLayout(as.getIterator(), g.getFontRenderContext());
		layout.draw(g, xRight - layout.getAdvance(), baseline);
	}

	private static String fit(String text, FontMetrics fm, int width) {
		if (fm.stringWidth(text) <= width) {
			return text;
		}
		String t = text;
		while (t.length() > 1 && fm.stringWidth(t + "…") > width) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "…";
	}

	private void paintMark(Graphics2D g, State state, int cx, int cy) {
		g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		switch (state) {
		case PENDING -> {
			g.setColor(GRID.darker());
			g.drawOval(cx - 6, cy - 6, 12, 12);
		}
		case RUNNING -> {
			// קשת מסתובבת
			g.setColor(TRACE);
			int a = (int) ((clock * 360) % 360);
			g.drawArc(cx - 7, cy - 7, 14, 14, -a, 270);
		}
		case OK -> {
			g.setColor(TRACE);
			Path2D p = new Path2D.Float();
			p.moveTo(cx - 6, cy);
			p.lineTo(cx - 2, cy + 5);
			p.lineTo(cx + 7, cy - 6);
			g.draw(p);
		}
		case WARN -> {
			g.setColor(WARN);
			g.drawLine(cx, cy - 7, cx, cy + 2);
			g.fillOval(cx - 2, cy + 5, 4, 4);
		}
		case FAIL -> {
			g.setColor(FAIL);
			g.drawLine(cx - 6, cy - 6, cx + 6, cy + 6);
			g.drawLine(cx + 6, cy - 6, cx - 6, cy + 6);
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
