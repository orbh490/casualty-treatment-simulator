package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Font;
import java.awt.Frame;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

import model.Patient;

/**
 * דיאלוג דיווח טיפול: תיאור חופשי של הטיפול + בחירת סיווג טריאז' ידנית.
 */
public class TreatmentDialog extends JDialog {

	public static final int RED = 1;
	public static final int YELLOW = 2;
	public static final int GREEN = 3;

	private static final Color HEADER_BG = new Color(58, 72, 43);
	private static final Color HEADER_FG = Color.WHITE;
	private static final Color CONTENT_BG = new Color(240, 237, 227);
	private static final Color CONFIRM_BG = new Color(58, 72, 43);
	private static final Color TRIAGE_RED = new Color(180, 30, 30);
	private static final Color TRIAGE_YELLOW = new Color(175, 140, 0);
	private static final Color TRIAGE_GREEN = new Color(40, 130, 40);

	private final JRadioButton redButton;
	private final JRadioButton yellowButton;
	private final JRadioButton greenButton;
	private final JTextArea treatmentField;
	private boolean confirmed = false;

	public TreatmentDialog(Patient patient) {
		super((Frame) null, "דיווח טיפול רפואי - " + patient.getId(), true);
		setLayout(new BorderLayout());
		setSize(440, 460);
		getContentPane().setBackground(CONTENT_BG);

		JPanel headerPanel = new JPanel();
		headerPanel.setBackground(HEADER_BG);
		headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		JLabel titleLabel = new JLabel("דיווח טיפול - " + patient.getId(), SwingConstants.CENTER);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
		titleLabel.setForeground(HEADER_FG);
		headerPanel.add(titleLabel);
		add(headerPanel, BorderLayout.NORTH);

		JTextArea statusArea = new JTextArea(patient.getStatusText());
		statusArea.setEditable(false);
		statusArea.setLineWrap(true);
		statusArea.setWrapStyleWord(true);
		// הטקסט הזה בנוי בעיקר מתוויות אנגליות (Patient/Triage/HR/BP/Status) עם
		// מילים/שורות בודדות בעברית בתוכו - כיוון בסיס LEFT_TO_RIGHT נותן ל-Java
		// BiDi לסדר את השורות הרוב-אנגליות נכון, ועדיין להציג את המקטעים העבריים
		// (כמו שורת "פציעה:") מימין לשמאל בתוך זה
		statusArea.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
		statusArea.setFont(new Font("Arial", Font.PLAIN, 13));
		statusArea.setBackground(CONTENT_BG);
		statusArea.setBorder(BorderFactory.createEmptyBorder(10, 12, 5, 12));

		JPanel triagePanel = new JPanel();
		triagePanel.setLayout(new BoxLayout(triagePanel, BoxLayout.Y_AXIS));
		triagePanel.setBackground(CONTENT_BG);
		triagePanel.setBorder(BorderFactory.createTitledBorder("סיווג טריאז'"));
		triagePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

		redButton = new JRadioButton("אדום (דחוף לפינוי)");
		yellowButton = new JRadioButton("צהוב (נושם בכוחות עצמו)");
		greenButton = new JRadioButton("ירוק (פצוע קל, הולך ונושם בכוחות עצמו)");
		redButton.setForeground(TRIAGE_RED);
		yellowButton.setForeground(TRIAGE_YELLOW);
		greenButton.setForeground(TRIAGE_GREEN);
		for (JRadioButton button : new JRadioButton[] { redButton, yellowButton, greenButton }) {
			button.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
			button.setBackground(CONTENT_BG);
			button.setFont(button.getFont().deriveFont(Font.BOLD));
			// ComponentOrientation לבד לא תמיד הופך את מיקום העיגול ביחס לטקסט -
			// כופים במפורש: הטקסט העברי מימין, עיגול הבחירה משמאלו
			button.setHorizontalTextPosition(SwingConstants.LEFT);
			button.setHorizontalAlignment(SwingConstants.RIGHT);
		}

		ButtonGroup group = new ButtonGroup();
		group.add(redButton);
		group.add(yellowButton);
		group.add(greenButton);

		// מסמנים מראש רק סיווג שהחובש כבר בחר - אחרת שום כפתור לא מסומן, כדי שאישור
		// של טיפול בלבד לא ייחשב כסיווג (ולא יקפיץ את תג הטריאז' מעל הפצוע)
		if (patient.isTriageLocked()) {
			switch (patient.getTriagePriority()) {
				case 1 -> redButton.setSelected(true);
				case 2 -> yellowButton.setSelected(true);
				default -> greenButton.setSelected(true);
			}
		}

		triagePanel.add(redButton);
		triagePanel.add(yellowButton);
		triagePanel.add(greenButton);

		JPanel topPanel = new JPanel(new BorderLayout());
		topPanel.setBackground(CONTENT_BG);
		topPanel.add(statusArea, BorderLayout.NORTH);
		topPanel.add(triagePanel, BorderLayout.CENTER);

		JPanel centerPanel = new JPanel(new BorderLayout(5, 5));
		centerPanel.setBackground(CONTENT_BG);
		centerPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 10, 10));
		centerPanel.add(topPanel, BorderLayout.NORTH);

		treatmentField = new JTextArea(5, 20);
		treatmentField.setLineWrap(true);
		treatmentField.setWrapStyleWord(true);
		treatmentField.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		treatmentField.setFont(new Font("Arial", Font.PLAIN, 13));
		JScrollPane scrollPane = new JScrollPane(treatmentField);
		scrollPane.setBorder(BorderFactory.createTitledBorder("פרט את הטיפול שאתה מבצע עכשיו בשטח"));
		centerPanel.add(scrollPane, BorderLayout.CENTER);

		add(centerPanel, BorderLayout.CENTER);

		JPanel buttonPanel = new JPanel();
		buttonPanel.setBackground(CONTENT_BG);
		buttonPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 10, 10));

		JButton okButton = new JButton("אישור");
		okButton.setBackground(CONFIRM_BG);
		okButton.setForeground(HEADER_FG);
		okButton.setFont(new Font("Arial", Font.BOLD, 13));
		okButton.setBorder(BorderFactory.createEmptyBorder(8, 24, 8, 24));
		okButton.setFocusPainted(false);

		JButton cancelButton = new JButton("ביטול");
		cancelButton.setBorder(BorderFactory.createEmptyBorder(8, 24, 8, 24));
		cancelButton.setFocusPainted(false);

		okButton.addActionListener(e -> {
			confirmed = true;
			setVisible(false);
		});
		cancelButton.addActionListener(e -> setVisible(false));
		buttonPanel.add(okButton);
		buttonPanel.add(cancelButton);
		add(buttonPanel, BorderLayout.SOUTH);

		setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		setLocationRelativeTo(null);
	}

	/** מציג את הדיאלוג (חוסם עד לסגירה) ומחזיר האם המשתמש אישר (ולא ביטל/סגר). */
	public boolean showDialog() {
		toFront();
		setVisible(true);
		return confirmed;
	}

	/** הסיווג שנבחר, או 0 אם החובש לא בחר צבע. */
	public int getSelectedTriage() {
		if (redButton.isSelected())
			return RED;
		if (yellowButton.isSelected())
			return YELLOW;
		if (greenButton.isSelected())
			return GREEN;
		return 0;
	}

	public String getTreatmentText() {
		return treatmentField.getText().trim();
	}
}
