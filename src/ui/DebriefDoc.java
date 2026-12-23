package ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.font.FontRenderContext;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

import game.LogEvent;
import i18n.I18n;
import network.Prompts;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/**
 * תצוגת המסמך בחלון התחקיר: התחקיר עצמו (כותרות פרקים, נקודות ופסקאות) או ציר
 * הזמן של התרגיל. ofReport ו-ofTimeline בונים את התוכן, setBlocks מציג אותו.
 */
final class DebriefDoc extends JComponent implements Scrollable {

	enum Kind {
		HEAD, BULLET, PARA, MUTED
	}

	enum Tone {
		PLAIN, WARN, BAD
	}

	sealed interface Block {
	}

	/** שורת טקסט. section: מספר הפרק של כותרת (קובע את צבע הנקודה), או -1. */
	record Line(Kind kind, String text, int section) implements Block {
	}

	/** אירוע בציר הזמן. sub (מה ה-AI קבע) יכול להיות null. */
	record Event(String time, String text, String sub, Tone tone) implements Block {
	}

	private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
	private static final Color[] SECTION = { Theme.MONITOR, Theme.WARN, Theme.TEXT_2, Theme.ERROR };
	private static final float PAD = 22, TIME_W = 54;

	private final Font headF = Theme.font(Weight.SEMIBOLD, 16f), bodyF = Theme.font(14.5f), smallF = Theme.font(13f),
			timeF = Theme.font(Weight.MEDIUM, 13f);
	private final int defaultWidth;
	private List<Block> blocks = List.of();

	/** defaultWidth: הרוחב לחישוב הגובה לפני שהרכיב נפרס. */
	DebriefDoc(int defaultWidth) {
		this.defaultWidth = defaultWidth;
	}

	void setBlocks(List<Block> b) {
		blocks = b;
		revalidate();
		repaint();
		SwingUtilities.invokeLater(() -> scrollRectToVisible(new Rectangle(0, 0, 1, 1)));
	}

	// ---------------------------------------------------------------- תוכן

	private static String norm(String s) {
		return s.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
	}

	/** מפרק את התחקיר לפרקים לפי הכותרות הקבועות (B2), נקודות ופסקאות. */
	static List<Block> ofReport(String text) {
		List<String> heads = Prompts.debriefHeadings(I18n.lang());
		String none = norm(Prompts.debriefNoneFound(I18n.lang()));
		List<Block> out = new ArrayList<>();
		for (String raw : text.split("\n")) {
			String line = raw.replace("**", "").replaceAll("^#+\\s*", "").trim();
			if (line.isEmpty()) {
				continue;
			}
			int h = -1;
			for (int i = 0; i < heads.size(); i++) {
				if (norm(line).equals(norm(heads.get(i)))) {
					h = i;
				}
			}
			if (h >= 0) {
				out.add(new Line(Kind.HEAD, line.replaceAll(":$", ""), h));
			} else if (line.startsWith("- ") || line.startsWith("• ") || line.startsWith("* ")) {
				String b = line.substring(2).trim();
				out.add(new Line(norm(b).equals(none) ? Kind.MUTED : Kind.BULLET, b, -1));
			} else {
				out.add(new Line(norm(line).equals(none) ? Kind.MUTED : Kind.PARA, line, -1));
			}
		}
		return out;
	}

	/** ציר הזמן של התרגיל, כשאין תחקיר להציג. */
	static List<Block> ofTimeline(List<LogEvent> events) {
		List<Block> out = new ArrayList<>();
		out.add(new Line(Kind.HEAD, I18n.t("debrief.logTitle"), -1));
		if (events.isEmpty()) {
			out.add(new Line(Kind.MUTED, I18n.t("debrief.noLog"), -1));
			return out;
		}
		for (LogEvent e : events) {
			String who = e.patientId() == null ? "" : I18n.patient(e.patientId());
			String main, sub = null;
			Tone tone = Tone.PLAIN;
			switch (e.type()) {
			case TREATMENT -> {
				main = e.treatment();
				if (e.outcome() == null || e.outcome().notEvaluated()) {
					sub = I18n.t("debrief.ev.notJudged");
					tone = Tone.WARN;
				} else {
					sub = e.outcome().message();
				}
			}
			case TRIAGE -> main = I18n.t("debrief.ev.triage", I18n.triage(e.triage()));
			case DEATH -> {
				main = I18n.t("debrief.ev.death");
				tone = Tone.BAD;
			}
			default -> main = e.text();
			}
			out.add(new Event(Text.clock(e.seconds()), (who.isEmpty() ? "" : who + ": ") + main, sub, tone));
		}
		return out;
	}

	// ---------------------------------------------------------------- ציור

	/** עובר על הבלוקים ומחזיר את הגובה הכולל; מצייר רק אם g לא null. */
	private float layout(Graphics2D g, float width) {
		float l = PAD, r = width - PAD, y = 14;
		boolean first = true;
		for (Block b : blocks) {
			y = switch (b) {
			case Line line when line.kind == Kind.HEAD -> head(g, line, l, r, y + (first ? 4 : 18));
			case Line line -> line(g, line, l, r, y);
			case Event e -> event(g, e, l, r, y);
			};
			first = false;
		}
		return y + 10;
	}

	private float head(Graphics2D g, Line b, float l, float r, float y) {
		if (g != null) {
			boolean rtl = I18n.rtl();
			Color c = b.section >= 0 ? SECTION[b.section % SECTION.length] : Theme.TEXT_MUTED;
			Paint.dot(g, rtl ? r - 5 : l + 5, y + 13, 4.5f, c);
			Paint.text(g, b.text, headF, Theme.TEXT, rtl ? l : l + 18, rtl ? r - 18 : r, y + 19, -1);
		}
		return y + 34;
	}

	private float line(Graphics2D g, Line b, float l, float r, float y) {
		boolean rtl = I18n.rtl();
		float il = rtl ? l : l + 18, ir = rtl ? r - 18 : r;
		if (g != null) {
			if (b.kind == Kind.BULLET) {
				Paint.dot(g, rtl ? r - 5 : l + 5, y + 12, 2.2f, Theme.TEXT_MUTED);
			}
			Paint.paragraph(g, b.text, bodyF, b.kind == Kind.MUTED ? Theme.TEXT_MUTED : Theme.TEXT_SOFT, il, ir, y, 23);
		}
		return y + Paint.wrappedHeight(b.text, bodyF, FRC, ir - il, 23) + 6;
	}

	private float event(Graphics2D g, Event e, float l, float r, float y) {
		boolean rtl = I18n.rtl();
		float il = rtl ? l : l + TIME_W, ir = rtl ? r - TIME_W : r;
		float textH = Paint.wrappedHeight(e.text, bodyF, FRC, ir - il, 22);
		float subH = e.sub == null ? 0 : Paint.wrappedHeight(e.sub, smallF, FRC, ir - il, 19) + 2;
		if (g != null) {
			g.setColor(Theme.HAIRLINE);
			g.fillRect(Math.round(l), Math.round(y - 6), Math.round(r - l), 1);
			Paint.ltr(g, e.time, timeF, Theme.TEXT_MUTED, rtl ? r - Paint.ltrWidth(g, e.time, timeF) : l, y + 16);
			Paint.paragraph(g, e.text, bodyF, e.tone == Tone.BAD ? Theme.ERROR : Theme.TEXT, il, ir, y, 22);
			if (e.sub != null) {
				Paint.paragraph(g, e.sub, smallF, e.tone == Tone.WARN ? Theme.WARN : Theme.TEXT_2, il, ir,
						y + textH + 2, 19);
			}
		}
		return y + textH + subH + 14;
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = Paint.begin(g0);
		layout(g, getWidth());
		g.dispose();
	}

	@Override
	public Dimension getPreferredSize() {
		float w = getWidth() > 0 ? getWidth() : defaultWidth;
		return new Dimension(Math.round(w), Math.round(layout(null, w)));
	}

	@Override
	public void setBounds(int x, int y, int w, int h) {
		boolean changed = w != getWidth();
		super.setBounds(x, y, w, h);
		if (changed) {
			SwingUtilities.invokeLater(this::revalidate);
		}
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) {
		return 24;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
		return r.height - 40;
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return false;
	}
}
