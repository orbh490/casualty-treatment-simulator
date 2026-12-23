package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.concurrent.SynchronousQueue;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;

import game.PatientRegistry;
import i18n.I18n;
import knowledge.KnowledgePack;
import network.AiError;
import network.GeminiClient;
import ui.Theme.Weight;
import ui.kit.Panels;
import ui.kit.RoundedPanel;
import ui.kit.TextLabel;
import ui.kit.ThemeButton;
import ui.kit.WindowShell;

/**
 * חלון פתיחה קטן בלי מסגרת, לפני שחלון המשחק עולה: טוען את חבילת הידע, בודק
 * אותה ובודק חיבור ל-Gemini. כשל ברשת או במפתח לא חוסם את המשחק - השחקן בוחר
 * "ניסיון חוזר" או "המשך בלי בינה מלאכותית". חבילה חסרה היא רק אזהרה.
 */
public final class StartupWindow {

	/** מה שהמשחק מקבל מההכנה: החבילה (אולי ריקה) והאם להשתמש ב-AI. */
	public record Result(KnowledgePack pack, boolean aiEnabled) {
	}

	private static final long MIN_SHOW_MS = 1500;
	private static final int W = 540;

	private final JWindow window = new JWindow();
	private final LoadingPanel loading = new LoadingPanel(List.of(I18n.t("startup.step.load"),
			I18n.t("startup.step.check"), I18n.t("startup.step.size"), I18n.t("startup.step.ai"),
			I18n.t("startup.step.ready")));
	private final RoundedPanel choiceBox = new RoundedPanel(new BorderLayout(0, 12),
			Theme.alpha(Theme.ERROR, 0.10f), 14).withBorder(Theme.alpha(Theme.ERROR, 0.3f));
	private final TextLabel choiceText = new TextLabel("", 13.5f, Theme.ERROR_TEXT).width(W - 80);
	private final SynchronousQueue<Boolean> choice = new SynchronousQueue<>();

	private StartupWindow() {
		RoundedPanel surface = WindowShell.install(window, window);
		JPanel body = Panels.column();
		body.setBorder(BorderFactory.createEmptyBorder(26, 28, 24, 28));
		surface.add(body);

		JPanel header = Panels.clear(new BorderLayout(14, 0));
		header.add(Panels.logo(44, 48, 2, 44), BorderLayout.LINE_START);
		JPanel names = Panels.column();
		names.add(new TextLabel(I18n.t("app.title"), Theme.font(Weight.SEMIBOLD, 21f), Theme.TEXT).width(W - 120)
				.lineHeight(29));
		names.add(new TextLabel(I18n.t("startup.preparing"), 13.5f, Theme.TEXT_2).width(W - 120));
		header.add(names, BorderLayout.CENTER);
		WindowShell.dragBy(window, header);
		WindowShell.dragBy(window, names);
		body.add(header);
		body.add(Panels.gap(22));
		loading.setAlignmentX(JComponent.LEFT_ALIGNMENT);
		body.add(loading);

		choiceBox.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		choiceBox.setAlignmentX(JComponent.LEFT_ALIGNMENT);
		choiceBox.add(choiceText, BorderLayout.CENTER);
		JPanel choicePanel = Panels.clear(new FlowLayout(FlowLayout.TRAILING, 8, 0));
		choicePanel.add(button(I18n.t("startup.continue"), false));
		choicePanel.add(button(I18n.t("startup.retry"), true));
		choiceBox.add(choicePanel, BorderLayout.SOUTH);
		choiceBox.setVisible(false);
		body.add(Panels.gap(8));
		body.add(choiceBox);

		Panels.orient(window);
		window.setSize(W + WindowShell.SHADOW * 2, 420);
		window.setLocationRelativeTo(null);
		window.setAlwaysOnTop(true); // מסך פתיחה קצר; לא ייעלם מאחורי חלונות אחרים
	}

	private ThemeButton button(String text, boolean retry) {
		ThemeButton b = new ThemeButton(text, retry ? ThemeButton.Kind.PRIMARY : ThemeButton.Kind.SECONDARY)
				.size(18, 40);
		b.setName(retry ? "retry" : "continue");
		b.setFont(Theme.font(retry ? Weight.SEMIBOLD : Weight.REGULAR, 14f));
		b.addActionListener(e -> {
			showChoice(null);
			choice.offer(retry);
		});
		return b;
	}

	private void showChoice(String message) {
		SwingUtilities.invokeLater(() -> {
			boolean on = message != null;
			choiceText.setText(on ? message : "");
			choiceBox.setVisible(on);
			// מגדילים את החלון כדי שהבחירה תיכנס, ומחזירים כשהיא נעלמת
			window.setSize(W + WindowShell.SHADOW * 2, on ? 560 : 420);
			window.revalidate();
			window.repaint();
		});
	}

	/** מציג את החלון, מריץ את ההכנה ב-thread הנוכחי (לא ה-EDT) וסוגר אותו בסוף. */
	public static Result run() {
		StartupWindow w = new StartupWindow();
		try {
			SwingUtilities.invokeAndWait(() -> w.window.setVisible(true));
		} catch (Exception e) {
			// אם אין תצוגה, ממשיכים בלי מסך פתיחה
		}
		long started = System.currentTimeMillis();
		Result result = w.prepare();
		long left = MIN_SHOW_MS - (System.currentTimeMillis() - started);
		sleep(Math.max(left, 0) + 350); // רגע כדי לראות את הסימון של "מוכן"
		w.loading.stop();
		SwingUtilities.invokeLater(w.window::dispose);
		return result;
	}

	private Result prepare() {
		loading.start(0);
		KnowledgePack pack = KnowledgePack.loadDefault();
		if (pack.isEmpty()) {
			loading.warn(0, I18n.t("startup.noPack"));
		} else {
			loading.ok(0, I18n.t("startup.modules", pack.moduleNames().size()));
		}
		sleep(150);

		loading.start(1);
		List<String> unmapped = pack.unmapped(PatientRegistry.injuryTypes());
		if (pack.isEmpty()) {
			loading.warn(1, I18n.t("startup.skip"));
		} else if (!pack.problems().isEmpty()) {
			loading.warn(1, I18n.t("startup.packProblem"));
		} else if (!unmapped.isEmpty()) {
			loading.warn(1, I18n.t("startup.unmapped", unmapped.size()));
		} else {
			loading.ok(1, I18n.t("startup.allMapped"));
		}
		pack.problems().forEach(p -> System.out.println("[KNOWLEDGE] " + p));
		unmapped.forEach(u -> System.out.println("[KNOWLEDGE] unmapped injury: " + u));
		sleep(150);

		loading.start(2);
		if (pack.isEmpty()) {
			loading.warn(2, I18n.t("startup.skip"));
		} else {
			KnowledgePack.Scenario all = pack.forInjuries(PatientRegistry.injuryTypes());
			String tokens = String.format("%,d", all.estimatedTokens());
			if (all.overBudget()) {
				loading.warn(2, I18n.t("startup.overBudget", tokens));
			} else {
				loading.ok(2, I18n.t("startup.tokens", tokens));
			}
			System.out.println("[KNOWLEDGE] full scenario ~" + all.estimatedTokens() + " tokens (budget "
					+ pack.maxScenarioTokens() + ", debrief lines trimmed: " + all.debriefTrimmed() + ")");
		}
		sleep(150);

		boolean ai = checkGemini();
		loading.ok(4, ai ? "" : I18n.t("startup.noAi"));
		return new Result(pack, ai);
	}

	/** מחזיר true אם Gemini זמין; בכשל שואל את השחקן עד שהוא בוחר להמשיך בלי AI. */
	private boolean checkGemini() {
		while (true) {
			loading.setBeating(true);
			loading.start(3);
			String error;
			try {
				new GeminiClient().checkModel();
				loading.ok(3, I18n.t("startup.connected"));
				return true;
			} catch (Exception e) {
				AiError kind = AiError.from(e);
				error = kind == AiError.NO_KEY ? I18n.t("startup.err.noKey")
						: kind == AiError.NETWORK ? I18n.t("startup.err.network") : I18n.aiError(kind);
				System.out.println("[STARTUP] " + kind + ": " + e.getMessage());
			}
			loading.fail(3, error);
			loading.setBeating(false);
			showChoice(I18n.t("startup.failText"));
			boolean retry;
			try {
				retry = choice.take();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
			if (!retry) {
				loading.warn(3, I18n.t("startup.continueNoAi"));
				loading.setBeating(true);
				return false;
			}
		}
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
