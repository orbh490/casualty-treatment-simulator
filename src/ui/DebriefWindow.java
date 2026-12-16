package ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.font.FontRenderContext;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import game.LogEvent;
import i18n.I18n;
import network.AiError;
import network.AiTreatmentService;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.RoundedPanel;
import ui.kit.Text;
import ui.kit.TextLabel;
import ui.kit.ThemeButton;
import ui.kit.WindowShell;

/**
 * חלון התחקיר: כותרת עם התרחיש והזמן, שורת תוצאות לכל פצוע, ובמרכז אחד משלושה
 * מצבים - המתנה (מוניטור ושלבים), התחקיר עצמו מחולק לפרקים, או כשל עם הודעה ברורה,
 * כפתור ניסיון חוזר וציר זמן קריא של התרגיל. בתחתית: העתקה ו"תרגיל חדש".
 * כל המתודות הציבוריות בטוחות לקריאה מכל thread.
 */
public class DebriefWindow extends JFrame {

	private static final int W = 780, H = 780;
	private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

	/** שמות השלבים בזמן ההמתנה, בשפה הנוכחית. */
	public static final List<String> STEPS = List.of("debrief.step.log", "debrief.step.protocol",
			"debrief.step.write");

	private final DebriefInfo info;
	private final CardLayout cards = new CardLayout();
	private final JPanel center = new JPanel(cards);
	private final LoadingPanel loading = new LoadingPanel(steps());
	private final Doc report = new Doc();
	private final Doc timeline = new Doc();
	private final TextLabel errorText = new TextLabel("", 14f, Theme.ERROR_TEXT).width(W - 220);
	private final ThemeButton copy;
	private String copyText = "";
	private Runnable retryAction;

	/** בלי פרטי תרחיש (תאימות לחיווט הישן). */
	public DebriefWindow() {
		this(null, null);
	}

	public DebriefWindow(DebriefInfo info, Runnable onNewExercise) {
		this.info = info;
		setTitle(I18n.t("debrief.title"));
		setUndecorated(true);
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		RoundedPanel surface = WindowShell.install(this, this);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				loading.stop();
			}
		});

		JPanel body = new JPanel(new BorderLayout(0, 18));
		body.setOpaque(false);
		body.setBorder(BorderFactory.createEmptyBorder(24, 28, 22, 28));
		surface.add(body);

		// ---- כותרת
		JPanel north = new JPanel();
		north.setOpaque(false);
		north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
		JPanel head = new JPanel(new BorderLayout(14, 0));
		head.setOpaque(false);
		head.setAlignmentX(LEFT_ALIGNMENT);
		head.add(new Logo(), BorderLayout.LINE_START);
		JPanel names = new JPanel();
		names.setOpaque(false);
		names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
		names.add(new TextLabel(I18n.t("debrief.title"), Theme.font(Weight.SEMIBOLD, 22f), Theme.TEXT).width(400)
				.lineHeight(30));
		if (info != null) {
			String sc = I18n.casualties(info.patientCount());
			names.add(new TextLabel(I18n.t("debrief.scenario", sc, I18n.t("arena." + info.arena().name())), 13.5f,
					Theme.TEXT_2).width(400));
		}
		head.add(names, BorderLayout.CENTER);
		JPanel end = new JPanel(new FlowLayout(FlowLayout.TRAILING, 10, 0));
		end.setOpaque(false);
		if (info != null) {
			end.add(new TimePill(info.seconds()));
		}
		end.add(WindowShell.closeButton(this::dispose));
		head.add(end, BorderLayout.LINE_END);
		WindowShell.dragBy(this, head);
		WindowShell.dragBy(this, names);
		north.add(head);
		if (info != null && !info.casualties().isEmpty()) {
			north.add(Box.createRigidArea(new Dimension(0, 18)));
			Casualties cs = new Casualties(info.casualties());
			cs.setAlignmentX(LEFT_ALIGNMENT);
			north.add(cs);
		}
		body.add(north, BorderLayout.NORTH);

		// ---- מרכז: המתנה / תחקיר / כשל
		center.setOpaque(false);
		JPanel loadingCard = new JPanel(new BorderLayout());
		loadingCard.setOpaque(false);
		JPanel lc = new JPanel();
		lc.setOpaque(false);
		lc.setLayout(new BoxLayout(lc, BoxLayout.Y_AXIS));
		lc.setBorder(BorderFactory.createEmptyBorder(30, 40, 20, 40));
		loading.setAlignmentX(LEFT_ALIGNMENT);
		lc.add(loading);
		lc.add(Box.createRigidArea(new Dimension(0, 10)));
		lc.add(new TextLabel(I18n.t("debrief.wait"), 12.5f, Theme.TEXT_MUTED).align(0).width(500));
		loadingCard.add(lc, BorderLayout.NORTH);
		center.add(card(loadingCard), "loading");
		center.add(card(scroll(report)), "report");

		JPanel errorCard = new JPanel(new BorderLayout(0, 12));
		errorCard.setOpaque(false);
		RoundedPanel banner = new RoundedPanel(new BorderLayout(14, 0), Theme.alpha(Theme.ERROR, 0.12f), 14)
				.withBorder(Theme.alpha(Theme.ERROR, 0.35f));
		banner.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		banner.add(errorText, BorderLayout.CENTER);
		ThemeButton retry = new ThemeButton(I18n.t("common.retry"), ThemeButton.Kind.SECONDARY).size(18, 40);
		retry.setName("retry");
		retry.setFont(Theme.font(Weight.MEDIUM, 14f));
		retry.setForeground(Theme.TEXT);
		retry.addActionListener(e -> {
			if (retryAction != null) {
				retryAction.run();
			}
		});
		JPanel rw = new JPanel(new BorderLayout());
		rw.setOpaque(false);
		rw.add(retry, BorderLayout.CENTER);
		banner.add(rw, BorderLayout.LINE_END);
		errorCard.add(banner, BorderLayout.NORTH);
		errorCard.add(card(scroll(timeline)), BorderLayout.CENTER);
		center.add(errorCard, "error");
		body.add(center, BorderLayout.CENTER);

		// ---- תחתית
		JPanel foot = new JPanel(new FlowLayout(FlowLayout.TRAILING, 10, 0));
		foot.setOpaque(false);
		copy = new ThemeButton(I18n.t("debrief.copy"), ThemeButton.Kind.SECONDARY).size(20, 44);
		copy.setFont(Theme.font(14.5f));
		copy.setForeground(Theme.TEXT);
		copy.setEnabled(false);
		copy.addActionListener(e -> copyToClipboard());
		foot.add(copy);
		if (onNewExercise != null) {
			ThemeButton again = new ThemeButton(I18n.t("debrief.again"), ThemeButton.Kind.PRIMARY).size(26, 44);
			again.setFont(Theme.font(Weight.SEMIBOLD, 15f));
			again.setForeground(Color.WHITE);
			again.addActionListener(e -> {
				onNewExercise.run();
				dispose();
			});
			foot.add(again);
		}
		body.add(foot, BorderLayout.SOUTH);

		WindowShell.bindKey(this, WindowShell.esc(), "close", this::dispose);
		getRootPane().applyComponentOrientation(
				I18n.rtl() ? ComponentOrientation.RIGHT_TO_LEFT : ComponentOrientation.LEFT_TO_RIGHT);
		setSize(W + WindowShell.SHADOW * 2, H);
	}

	private static List<String> steps() {
		List<String> out = new ArrayList<>();
		for (String k : STEPS) {
			out.add(I18n.t(k));
		}
		return out;
	}

	private static JComponent card(JComponent inner) {
		RoundedPanel p = new RoundedPanel(new BorderLayout(), Theme.FILL_SOFT, 16).withBorder(Theme.HAIRLINE);
		p.add(inner);
		return p;
	}

	private static JScrollPane scroll(JComponent c) {
		JScrollPane s = new JScrollPane(c);
		s.setOpaque(false);
		s.getViewport().setOpaque(false);
		s.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		s.getVerticalScrollBar().setUI(new InventoryWindow.ThinScroll());
		s.getVerticalScrollBar().setOpaque(false);
		s.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
		s.getVerticalScrollBar().setUnitIncrement(24);
		s.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		return s;
	}

	private void copyToClipboard() {
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(copyText), null);
		copy.setText(I18n.t("debrief.copied"));
		copy.revalidate();
		Timer t = new Timer(1800, e -> {
			copy.setText(I18n.t("debrief.copy"));
			copy.revalidate();
		});
		t.setRepeats(false);
		t.start();
	}

	// ---------------------------------------------------------------- API

	/** הלוח שמציג את השלבים בזמן ההמתנה (שלבים לפי STEPS). */
	public LoadingPanel loading() {
		return loading;
	}

	/** סימון השלבים בשפה הנוכחית: כמה אירועים נאספו וכמה מודולים של ידע. */
	public void progress(int events, int modules) {
		loading.ok(0, I18n.t("debrief.events", events));
		loading.ok(1, modules > 0 ? I18n.t("debrief.modules", modules) : I18n.t("debrief.noPack"));
		loading.start(2);
	}

	/** מחזיר את החלון למצב המתנה, למשל לפני ניסיון חוזר. */
	public void showLoading() {
		SwingUtilities.invokeLater(() -> {
			loading.setSteps(steps());
			loading.setBeating(true);
			copy.setEnabled(false);
			cards.show(center, "loading");
		});
	}

	public void showReport(String text) {
		SwingUtilities.invokeLater(() -> {
			loading.setBeating(false);
			report.setBlocks(parseReport(text));
			copyText = text;
			copy.setEnabled(true);
			cards.show(center, "report");
		});
	}

	/** כשל לפי סוג (B6): הודעה מתורגמת, ניסיון חוזר, וציר זמן קריא של התרגיל. */
	public void showError(AiError error, String rawLog, Runnable retry) {
		showErrorText(I18n.t("debrief.err", I18n.aiError(error)), rawLog, retry);
	}

	/** כשל עם הודעה חופשית (תאימות). */
	public void showError(String message, String rawLog, Runnable retry) {
		showErrorText(message, rawLog, retry);
	}

	private void showErrorText(String message, String rawLog, Runnable retry) {
		SwingUtilities.invokeLater(() -> {
			loading.setBeating(false);
			retryAction = retry;
			errorText.setText(message);
			timeline.setBlocks(buildTimeline());
			copyText = rawLog == null ? "" : rawLog;
			copy.setEnabled(!copyText.isEmpty());
			cards.show(center, "error");
		});
	}

	// ---------------------------------------------------------------- תוכן

	private static String norm(String s) {
		return s.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
	}

	/** מפרק את התחקיר לפרקים לפי הכותרות הקבועות (B2), נקודות ופסקאות. */
	private List<Block> parseReport(String text) {
		List<String> heads = AiTreatmentService.debriefHeadings(I18n.lang());
		String none = norm(AiTreatmentService.debriefNoneFound(I18n.lang()));
		List<Block> out = new ArrayList<>();
		int section = -1;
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
				section = h;
				out.add(new Block(Kind.HEAD, line.replaceAll(":$", ""), null, h));
			} else if (line.startsWith("- ") || line.startsWith("• ") || line.startsWith("* ")) {
				String b = line.substring(2).trim();
				out.add(new Block(norm(b).equals(none) ? Kind.MUTED : Kind.BULLET, b, null, section));
			} else {
				out.add(new Block(norm(line).equals(none) ? Kind.MUTED : Kind.PARA, line, null, section));
			}
		}
		return out;
	}

	private List<Block> buildTimeline() {
		List<Block> out = new ArrayList<>();
		out.add(new Block(Kind.HEAD, I18n.t("debrief.logTitle"), null, -1));
		if (info == null || info.events().isEmpty()) {
			out.add(new Block(Kind.MUTED, I18n.t("debrief.noLog"), null, -1));
			return out;
		}
		for (LogEvent e : info.events()) {
			String time = String.format("%02d:%02d", e.seconds() / 60, e.seconds() % 60);
			String who = e.patientId() == null ? "" : I18n.patient(e.patientId());
			String main, sub = null;
			int tone;
			switch (e.type()) {
			case TREATMENT -> {
				main = e.treatment();
				if (e.outcome() == null || e.outcome().notEvaluated()) {
					sub = I18n.t("debrief.ev.notJudged");
					tone = 2;
				} else {
					sub = e.outcome().message();
					tone = 0;
				}
			}
			case TRIAGE -> {
				main = I18n.t("debrief.ev.triage", I18n.triage(e.triage()));
				tone = 10 + e.triage();
			}
			case DEATH -> {
				main = I18n.t("debrief.ev.death");
				tone = 3;
			}
			default -> {
				main = e.text();
				tone = -1;
			}
			}
			out.add(new Block(Kind.EVENT, (who.isEmpty() ? "" : who + ": ") + main, new String[] { time, sub },
					tone));
		}
		return out;
	}

	private enum Kind {
		HEAD, BULLET, PARA, MUTED, EVENT
	}

	private record Block(Kind kind, String text, String[] extra, int tone) {
	}

	private static final Color[] SECTION = { Theme.MONITOR, Theme.WARN, Theme.TEXT_2, Theme.ERROR };

	/** תצוגת מסמך: כותרות פרקים, נקודות ופסקאות, או שורות ציר זמן. */
	private static final class Doc extends JComponent implements Scrollable {
		private List<Block> blocks = List.of();
		private static final float PAD = 22;
		private final Font headF = Theme.font(Weight.SEMIBOLD, 16f), bodyF = Theme.font(14.5f),
				smallF = Theme.font(13f);

		void setBlocks(List<Block> b) {
			blocks = b;
			revalidate();
			repaint();
			SwingUtilities.invokeLater(() -> scrollRectToVisible(new java.awt.Rectangle(0, 0, 1, 1)));
		}

		private float layout(Graphics2D g, float width, boolean paint) {
			boolean rtl = I18n.rtl();
			float l = PAD, r = width - PAD, y = 14;
			boolean first = true;
			for (Block b : blocks) {
				switch (b.kind) {
				case HEAD -> {
					y += first ? 4 : 18;
					if (paint) {
						Color c = b.tone >= 0 ? SECTION[b.tone % SECTION.length] : Theme.TEXT_MUTED;
						Paint.dot(g, rtl ? r - 5 : l + 5, y + 13, 4.5f, c);
						Paint.text(g, b.text, headF, Theme.TEXT, rtl ? l : l + 18, rtl ? r - 18 : r, y + 19, -1);
					}
					y += 34;
				}
				case BULLET, PARA, MUTED -> {
					float il = rtl ? l : l + 18, ir = rtl ? r - 18 : r;
					Color c = b.kind == Kind.MUTED ? Theme.TEXT_MUTED : Theme.TEXT_SOFT;
					float h = Paint.wrappedHeight(b.text, bodyF, FRC, ir - il, 23);
					if (paint) {
						if (b.kind == Kind.BULLET) {
							Paint.dot(g, rtl ? r - 5 : l + 5, y + 12, 2.2f, Theme.TEXT_MUTED);
						}
						Paint.paragraph(g, b.text, bodyF, c, il, ir, y, 23);
					}
					y += h + 6;
				}
				case EVENT -> {
					float tw = 54;
					float il = rtl ? l : l + tw, ir = rtl ? r - tw : r;
					String sub = b.extra[1];
					float h1 = Paint.wrappedHeight(b.text == null ? "" : b.text, bodyF, FRC, ir - il, 22);
					float h2 = sub == null ? 0 : Paint.wrappedHeight(sub, smallF, FRC, ir - il, 19) + 2;
					if (paint) {
						g.setColor(Theme.HAIRLINE);
						g.fillRect(Math.round(l), Math.round(y - 6), Math.round(r - l), 1);
						Font tf = Theme.font(Weight.MEDIUM, 13f);
						float tx = rtl ? r - Paint.ltrWidth(g, b.extra[0], tf) : l;
						Paint.ltr(g, b.extra[0], tf, Theme.TEXT_MUTED, tx, y + 16);
						Color c = b.tone >= 11 ? Theme.triageColor(b.tone - 10)
								: b.tone == 3 ? Theme.ERROR : Theme.TEXT;
						Paint.paragraph(g, b.text == null ? "" : b.text, bodyF, b.tone >= 11 ? Theme.TEXT : c, il, ir,
								y, 22);
						if (sub != null) {
							Paint.paragraph(g, sub, smallF, b.tone == 2 ? Theme.WARN : Theme.TEXT_2, il, ir,
									y + h1 + 2, 19);
						}
					}
					y += h1 + h2 + 14;
				}
				}
				first = false;
			}
			return y + 10;
		}

		@Override
		public Dimension getPreferredSize() {
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 1,
					java.awt.image.BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			float w = getWidth() > 0 ? getWidth() : W - 80;
			int h = Math.round(layout(g, w, false));
			g.dispose();
			return new Dimension(Math.round(w), h);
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
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			layout(g, getWidth(), true);
			g.dispose();
		}

		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
			return 24;
		}

		@Override
		public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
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

	/** שורת התוצאות של הפצועים, נשברת לשורות. */
	private static final class Casualties extends JComponent {
		private final List<DebriefInfo.CasualtyResult> list;
		private static final int CW = 172, CH = 62, GAP = 10;

		Casualties(List<DebriefInfo.CasualtyResult> list) {
			this.list = list;
		}

		private int perRow(int width) {
			return Math.max(1, (width + GAP) / (CW + GAP));
		}

		@Override
		public Dimension getPreferredSize() {
			int w = getWidth() > 0 ? getWidth() : W - 56;
			int rows = (list.size() + perRow(w) - 1) / perRow(w);
			return new Dimension(w, rows * CH + (rows - 1) * GAP);
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			int w = getWidth(), per = perRow(w);
			float cw = (w - (per - 1) * GAP) / (float) per;
			cw = Math.min(cw, 220);
			boolean rtl = I18n.rtl();
			for (int i = 0; i < list.size(); i++) {
				DebriefInfo.CasualtyResult c = list.get(i);
				int col = i % per, row = i / per;
				float x = rtl ? w - (col + 1) * cw - col * GAP : col * (cw + GAP);
				float y = row * (CH + GAP);
				Paint.round(g, x, y, cw, CH, 14, Theme.FILL_SOFT);
				Paint.roundStroke(g, x, y, cw, CH, 14, Theme.HAIRLINE, 1f);
				float l = x + 14, r = x + cw - 14;
				Paint.text(g, I18n.patient(c.id()), Theme.font(Weight.SEMIBOLD, 15f), Theme.TEXT, l, r, y + 25, -1);
				// תג טריאז' קטן בצד הסוף
				String tl = c.dead() ? I18n.triage(4) : c.triage() > 0 ? I18n.triage(c.triage()) : I18n.t("triage.none");
				Font tf = Theme.font(Weight.MEDIUM, 11f);
				g.setFont(tf);
				float tw = Text.width(g, tl) + 16;
				float tx = rtl ? l : r - tw;
				if (c.dead()) {
					Paint.round(g, tx, y + 10, tw, 20, 10, Theme.TRIAGE_BLACK);
					Paint.roundStroke(g, tx, y + 10, tw, 20, 10, new Color(255, 255, 255, 60), 1f);
				} else if (c.triage() > 0) {
					Paint.round(g, tx, y + 10, tw, 20, 10, Theme.triageColor(c.triage()));
				} else {
					Paint.roundDashed(g, tx, y + 10, tw, 20, 10, new Color(255, 255, 255, 90));
				}
				Color tc = c.triage() == 2 && !c.dead() ? new Color(30, 26, 12)
						: c.triage() > 0 || c.dead() ? Color.WHITE : Theme.TEXT_2;
				Paint.text(g, tl, tf, tc, tx, tx + tw, y + 24, 0);
				String out = c.evacuated() ? I18n.t("debrief.evacuated")
						: c.dead() ? I18n.t("debrief.died") : I18n.t("debrief.onScene");
				Color oc = c.evacuated() ? Theme.MONITOR : c.dead() ? Theme.ERROR : Theme.WARN;
				Paint.text(g, out, Theme.font(12.5f), oc, l, r, y + 48, -1);
			}
			g.dispose();
		}
	}

	private static final class TimePill extends JComponent {
		private final String label, time;

		TimePill(int seconds) {
			label = I18n.t("debrief.time");
			time = String.format("%02d:%02d", seconds / 60, seconds % 60);
			setPreferredSize(new Dimension(150, 32));
		}

		@Override
		public Dimension getPreferredSize() {
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 1,
					java.awt.image.BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			aa(g);
			g.setFont(Theme.font(12.5f));
			float w = Text.width(g, label) + Paint.ltrWidth(g, time, Theme.font(Weight.SEMIBOLD, 15f)) + 38;
			g.dispose();
			return new Dimension(Math.round(w), 32);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			int w = getWidth();
			Paint.round(g, 0, 0, w, 32, 16, Theme.FILL);
			Font tf = Theme.font(Weight.SEMIBOLD, 15f);
			float tw = Paint.ltrWidth(g, time, tf);
			boolean rtl = I18n.rtl();
			float tx = rtl ? 14 : w - 14 - tw;
			Paint.ltr(g, time, tf, Theme.TEXT, tx, 21);
			float ll = rtl ? tx + tw + 10 : 14, lr = rtl ? w - 14 : tx - 10;
			Paint.text(g, label, Theme.font(12.5f), Theme.TEXT_2, ll, lr, 20.5f, -1);
			g.dispose();
		}
	}

	private static final class Logo extends JComponent {
		Logo() {
			setPreferredSize(new Dimension(44, 44));
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			game.MainMenuScreen.drawLogo(g, 0, 4, 40);
			g.dispose();
		}
	}

	private static void aa(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
	}
}
