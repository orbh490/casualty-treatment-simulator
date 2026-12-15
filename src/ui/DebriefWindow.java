package ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * חלון התחקיר. בזמן ההמתנה ל-AI מוצג אותו LoadingPanel של מסך הפתיחה, וכשהתשובה
 * מגיעה הוא מתחלף בטקסט. בכשל מוצג היומן הגולמי וכפתור "נסה שוב", כדי שהחובש
 * לא יישאר בלי כלום. כל המתודות בטוחות לקריאה מכל thread.
 */
public class DebriefWindow extends JFrame {

	private static final Color HEADER_BG = LoadingPanel.OLIVE;
	private static final Color HEADER_FG = Color.WHITE;
	private static final Color CONTENT_BG = LoadingPanel.SAND;

	public static final List<String> STEPS = List.of("אוסף יומן אירועים", "משווה לפרוטוקול", "כותב תחקיר");

	private final CardLayout cards = new CardLayout();
	private final JPanel center = new JPanel(cards);
	private final LoadingPanel loading = new LoadingPanel(STEPS);
	private final JTextArea reportArea = new JTextArea();
	private final JPanel errorBar = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
	private final JLabel errorText = new JLabel("", SwingConstants.CENTER);
	private Runnable retryAction;

	public DebriefWindow() {
		setTitle("תחקיר אירוע רפואי (AI Debriefing)");
		setSize(560, 640);
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		setLayout(new BorderLayout());
		getContentPane().setBackground(CONTENT_BG);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				loading.stop();
			}
		});

		JPanel headerPanel = new JPanel();
		headerPanel.setBackground(HEADER_BG);
		headerPanel.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 10));
		JLabel titleLabel = new JLabel("סיכום ותחקיר זירה", SwingConstants.CENTER);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
		titleLabel.setForeground(HEADER_FG);
		headerPanel.add(titleLabel);
		add(headerPanel, BorderLayout.NORTH);

		reportArea.setEditable(false);
		reportArea.setFont(new Font("Arial", Font.PLAIN, 14));
		reportArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		reportArea.setLineWrap(true);
		reportArea.setWrapStyleWord(true);
		reportArea.setBackground(CONTENT_BG);
		reportArea.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		JScrollPane scrollPane = new JScrollPane(reportArea);
		scrollPane.setBorder(BorderFactory.createEmptyBorder());

		JPanel loadingCard = new JPanel(new BorderLayout());
		loadingCard.setBackground(CONTENT_BG);
		loadingCard.setBorder(BorderFactory.createEmptyBorder(40, 10, 10, 10));
		loadingCard.add(loading, BorderLayout.NORTH);
		center.add(loadingCard, "loading");
		center.add(scrollPane, "report");
		add(center, BorderLayout.CENTER);

		errorBar.setBackground(CONTENT_BG);
		errorBar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		errorText.setFont(new Font("Arial", Font.PLAIN, 13));
		errorText.setForeground(new Color(150, 40, 30));
		errorText.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		JButton retry = new JButton("נסה שוב");
		retry.setName("retry");
		retry.setFont(new Font("Arial", Font.BOLD, 14));
		retry.setBackground(HEADER_BG);
		retry.setForeground(Color.WHITE);
		retry.addActionListener(e -> {
			if (retryAction != null) {
				retryAction.run();
			}
		});
		errorBar.add(retry);
		errorBar.add(errorText);
		errorBar.setVisible(false);
		add(errorBar, BorderLayout.SOUTH);
	}

	/** הלוח שמציג את השלבים בזמן ההמתנה (שלבים לפי STEPS). */
	public LoadingPanel loading() {
		return loading;
	}

	/** מחזיר את החלון למצב המתנה, למשל לפני ניסיון חוזר. */
	public void showLoading() {
		SwingUtilities.invokeLater(() -> {
			loading.setSteps(STEPS);
			loading.setBeating(true);
			errorBar.setVisible(false);
			cards.show(center, "loading");
		});
	}

	public void showReport(String report) {
		SwingUtilities.invokeLater(() -> {
			errorBar.setVisible(false);
			reportArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
			reportArea.setText(report);
			reportArea.setCaretPosition(0);
			cards.show(center, "report");
		});
	}

	/** כשל: היומן הגולמי במקום התחקיר, וכפתור "נסה שוב" שמריץ את retry. */
	public void showError(String message, String rawLog, Runnable retry) {
		SwingUtilities.invokeLater(() -> {
			retryAction = retry;
			errorText.setText(message);
			errorBar.setVisible(true);
			// היומן הגולמי ברובו קודים באנגלית, ולכן נקרא משמאל לימין
			reportArea.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
			reportArea.setText("Raw event log (no AI debrief):\n\n" + rawLog);
			reportArea.setCaretPosition(0);
			cards.show(center, "report");
		});
	}
}
