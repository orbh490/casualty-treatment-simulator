package ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import i18n.I18n;
import network.AiError;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Panels;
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

	private final DebriefInfo info;
	private final CardLayout cards = new CardLayout();
	private final JPanel center = Panels.clear(cards);
	private final LoadingPanel loading = new LoadingPanel(steps());
	private final DebriefDoc report = new DebriefDoc(W - 80);
	private final DebriefDoc timeline = new DebriefDoc(W - 80);
	private final TextLabel errorText = new TextLabel("", 14f, Theme.ERROR_TEXT).width(W - 220);
	private final ThemeButton copy = new ThemeButton(I18n.t("debrief.copy"), ThemeButton.Kind.SECONDARY).size(20, 44);
	private String copyText = "";
	private Runnable retryAction;

	/** onNewExercise נקרא בלחיצה על "תרגיל חדש", לפני שהחלון נסגר. */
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

		center.add(card(loadingCard()), "loading");
		center.add(card(scroll(report)), "report");
		center.add(errorCard(), "error");

		JPanel body = Panels.clear(new BorderLayout(0, 18));
		body.setBorder(BorderFactory.createEmptyBorder(24, 28, 22, 28));
		body.add(header(), BorderLayout.NORTH);
		body.add(center, BorderLayout.CENTER);
		body.add(footer(onNewExercise), BorderLayout.SOUTH);
		surface.add(body);

		WindowShell.bindKey(this, WindowShell.esc(), "close", this::dispose);
		Panels.orient(this);
		setSize(W + WindowShell.SHADOW * 2, H);
	}

	// ---------------------------------------------------------------- בנייה

	private JComponent header() {
		JPanel names = Panels.column();
		names.add(new TextLabel(I18n.t("debrief.title"), Theme.font(Weight.SEMIBOLD, 22f), Theme.TEXT).width(400)
				.lineHeight(30));
		names.add(new TextLabel(I18n.t("debrief.scenario", I18n.casualties(info.patientCount()),
				I18n.t("arena." + info.arena().name())), 13.5f, Theme.TEXT_2).width(400));
		JPanel end = Panels.clear(new FlowLayout(FlowLayout.TRAILING, 10, 0));
		end.add(new TimePill(info.seconds()));
		end.add(WindowShell.closeButton(this::dispose));

		JPanel head = Panels.clear(new BorderLayout(14, 0));
		head.add(Panels.logo(44, 44, 4, 40), BorderLayout.LINE_START);
		head.add(names, BorderLayout.CENTER);
		head.add(end, BorderLayout.LINE_END);
		WindowShell.dragBy(this, head);
		WindowShell.dragBy(this, names);

		JPanel north = Panels.column();
		north.add(head);
		if (!info.casualties().isEmpty()) {
			north.add(Panels.gap(18));
			north.add(new CasualtyStrip(info.casualties(), W - 56));
		}
		return north;
	}

	private JComponent loadingCard() {
		JPanel col = Panels.column();
		col.setBorder(BorderFactory.createEmptyBorder(30, 40, 20, 40));
		loading.setAlignmentX(LEFT_ALIGNMENT);
		col.add(loading);
		col.add(Panels.gap(10));
		col.add(new TextLabel(I18n.t("debrief.wait"), 12.5f, Theme.TEXT_MUTED).align(0).width(500));
		JPanel top = Panels.clear(new BorderLayout());
		top.add(col, BorderLayout.NORTH);
		return top;
	}

	private JComponent errorCard() {
		ThemeButton retry = new ThemeButton(I18n.t("common.retry"), ThemeButton.Kind.SECONDARY).size(18, 40);
		retry.setName("retry");
		retry.setFont(Theme.font(Weight.MEDIUM, 14f));
		retry.addActionListener(e -> {
			if (retryAction != null) {
				retryAction.run();
			}
		});
		RoundedPanel banner = new RoundedPanel(new BorderLayout(14, 0), Theme.alpha(Theme.ERROR, 0.12f), 14)
				.withBorder(Theme.alpha(Theme.ERROR, 0.35f));
		banner.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		banner.add(errorText, BorderLayout.CENTER);
		banner.add(retry, BorderLayout.LINE_END);
		JPanel p = Panels.clear(new BorderLayout(0, 12));
		p.add(banner, BorderLayout.NORTH);
		p.add(card(scroll(timeline)), BorderLayout.CENTER);
		return p;
	}

	private JComponent footer(Runnable onNewExercise) {
		copy.setFont(Theme.font(14.5f));
		copy.setEnabled(false);
		copy.addActionListener(e -> copyToClipboard());
		ThemeButton again = new ThemeButton(I18n.t("debrief.again"), ThemeButton.Kind.PRIMARY).size(26, 44);
		again.addActionListener(e -> {
			onNewExercise.run();
			dispose();
		});
		JPanel foot = Panels.clear(new FlowLayout(FlowLayout.TRAILING, 10, 0));
		foot.add(copy);
		foot.add(again);
		return foot;
	}

	private static List<String> steps() {
		return List.of(I18n.t("debrief.step.log"), I18n.t("debrief.step.protocol"), I18n.t("debrief.step.write"));
	}

	private static JComponent card(JComponent inner) {
		RoundedPanel p = new RoundedPanel(new BorderLayout(), Theme.FILL_SOFT, 16).withBorder(Theme.HAIRLINE);
		p.add(inner);
		return p;
	}

	private static JScrollPane scroll(JComponent c) {
		JScrollPane s = Panels.scroll(c, 24);
		s.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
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
			report.setBlocks(DebriefDoc.ofReport(text));
			copyText = text;
			copy.setEnabled(true);
			cards.show(center, "report");
		});
	}

	/** כשל לפי סוג (B6): הודעה מתורגמת, ניסיון חוזר, וציר זמן קריא של התרגיל. */
	public void showError(AiError error, String rawLog, Runnable retry) {
		SwingUtilities.invokeLater(() -> {
			loading.setBeating(false);
			retryAction = retry;
			errorText.setText(I18n.t("debrief.err", I18n.aiError(error)));
			timeline.setBlocks(DebriefDoc.ofTimeline(info.events()));
			copyText = rawLog == null ? "" : rawLog;
			copy.setEnabled(!copyText.isEmpty());
			cards.show(center, "error");
		});
	}

	private static final class TimePill extends JComponent {
		private final String label, time;

		TimePill(int seconds) {
			label = I18n.t("debrief.time");
			time = Text.clock(seconds);
		}

		@Override
		public Dimension getPreferredSize() {
			Graphics2D g = Paint.smooth(Paint.scratch());
			g.setFont(Theme.font(12.5f));
			float w = Text.width(g, label) + Paint.ltrWidth(g, time, Theme.font(Weight.SEMIBOLD, 15f)) + 38;
			g.dispose();
			return new Dimension(Math.round(w), 32);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = Paint.begin(g0);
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
}
