package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import java.util.concurrent.SynchronousQueue;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import game.PatientRegistry;
import knowledge.KnowledgePack;
import network.GeminiClient;

/**
 * חלון פתיחה קטן בלי מסגרת, לפני שחלון המשחק עולה: טוען את חבילת הידע, בודק
 * אותה ובודק חיבור ל-Gemini. כשל ברשת או במפתח לא חוסם את המשחק - השחקן בוחר
 * "נסה שוב" או "המשך בלי AI". חבילה חסרה היא רק אזהרה.
 */
public final class StartupWindow {

	/** מה שהמשחק מקבל מההכנה: החבילה (אולי ריקה) והאם להשתמש ב-AI. */
	public record Result(KnowledgePack pack, boolean aiEnabled) {
	}

	private static final long MIN_SHOW_MS = 1500;
	private static final List<String> STEPS = List.of("טוען חבילת ידע", "בודק תקינות", "מודד גודל",
			"בודק חיבור ל-Gemini", "מוכן");

	private final JWindow window = new JWindow();
	private final LoadingPanel loading = new LoadingPanel(STEPS);
	private final JPanel choicePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
	private final JLabel choiceText = new JLabel("", SwingConstants.CENTER);
	private final SynchronousQueue<Boolean> choice = new SynchronousQueue<>();

	private StartupWindow() {
		JPanel root = new JPanel(new BorderLayout());
		root.setBackground(LoadingPanel.SAND);
		root.setBorder(BorderFactory.createLineBorder(LoadingPanel.OLIVE, 2));

		JPanel header = new JPanel(new BorderLayout());
		header.setBackground(LoadingPanel.OLIVE);
		header.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
		JLabel title = new JLabel("סימולטור טיפול בפצועים", SwingConstants.RIGHT);
		title.setFont(new Font("Arial", Font.BOLD, 20));
		title.setForeground(Color.WHITE);
		JLabel sub = new JLabel("מכינים את התרגיל", SwingConstants.RIGHT);
		sub.setFont(new Font("Arial", Font.PLAIN, 13));
		sub.setForeground(new Color(214, 220, 196));
		header.add(title, BorderLayout.NORTH);
		header.add(sub, BorderLayout.SOUTH);
		root.add(header, BorderLayout.NORTH);
		root.add(loading, BorderLayout.CENTER);

		JPanel bottom = new JPanel(new BorderLayout(0, 8));
		bottom.setBackground(LoadingPanel.SAND);
		bottom.setBorder(BorderFactory.createEmptyBorder(0, 18, 16, 18));
		choiceText.setFont(new Font("Arial", Font.PLAIN, 13));
		choiceText.setForeground(new Color(120, 40, 30));
		choiceText.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		choicePanel.setBackground(LoadingPanel.SAND);
		choicePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		choicePanel.add(button("נסה שוב", true));
		choicePanel.add(button("המשך בלי AI", false));
		bottom.add(choiceText, BorderLayout.NORTH);
		bottom.add(choicePanel, BorderLayout.SOUTH);
		choiceText.setVisible(false);
		choicePanel.setVisible(false);
		root.add(bottom, BorderLayout.SOUTH);

		window.setContentPane(root);
		window.setSize(480, 400);
		window.setLocationRelativeTo(null);
		window.setAlwaysOnTop(true); // מסך פתיחה קצר; לא ייעלם מאחורי חלונות אחרים
	}

	private JButton button(String text, boolean retry) {
		JButton b = new JButton(text);
		b.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		b.setName(retry ? "retry" : "continue");
		b.setFont(new Font("Arial", retry ? Font.BOLD : Font.PLAIN, 14));
		b.setFocusPainted(true);
		b.setBackground(retry ? LoadingPanel.OLIVE : Color.WHITE);
		b.setForeground(retry ? Color.WHITE : LoadingPanel.OLIVE);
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
			choiceText.setVisible(on);
			choicePanel.setVisible(on);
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
			loading.warn(0, "לא נמצאה חבילה - ממשיכים בלי הקשר");
		} else {
			loading.ok(0, pack.moduleNames().size() + " מודולים");
		}
		sleep(150);

		loading.start(1);
		List<String> unmapped = pack.unmapped(PatientRegistry.injuryTypes());
		if (pack.isEmpty()) {
			loading.warn(1, "דילוג");
		} else if (!pack.problems().isEmpty()) {
			loading.warn(1, pack.problems().get(0));
		} else if (!unmapped.isEmpty()) {
			loading.warn(1, unmapped.size() + " פציעות בלי מיפוי");
		} else {
			loading.ok(1, "כל הפציעות ממופות");
		}
		pack.problems().forEach(p -> System.out.println("[KNOWLEDGE] " + p));
		unmapped.forEach(u -> System.out.println("[KNOWLEDGE] unmapped injury: " + u));
		sleep(150);

		loading.start(2);
		if (pack.isEmpty()) {
			loading.warn(2, "דילוג");
		} else {
			KnowledgePack.Scenario all = pack.forInjuries(PatientRegistry.injuryTypes());
			String detail = "עד כ-" + String.format("%,d", all.estimatedTokens()) + " טוקנים לתרחיש";
			if (all.overBudget()) {
				loading.warn(2, detail + " - מעל התקציב");
			} else {
				loading.ok(2, detail);
			}
			System.out.println("[KNOWLEDGE] full scenario ~" + all.estimatedTokens() + " tokens (budget "
					+ pack.maxScenarioTokens() + ", debrief lines trimmed: " + all.debriefTrimmed() + ")");
		}
		sleep(150);

		boolean ai = checkGemini();
		loading.ok(4, ai ? "" : "בלי AI");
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
				loading.ok(3, "מחובר");
				return true;
			} catch (IllegalStateException e) {
				error = "מפתח ה-API לא מוגדר (GEMINI_API_KEY)";
			} catch (Exception e) {
				error = "אין חיבור ל-Gemini: " + e.getMessage();
			}
			System.out.println("[STARTUP] " + error);
			loading.fail(3, error);
			loading.setBeating(false);
			showChoice("בלי AI הטיפולים לא ייבדקו. אפשר לנסות שוב או להמשיך.");
			boolean retry;
			try {
				retry = choice.take();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
			if (!retry) {
				loading.warn(3, "ממשיכים בלי AI");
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
