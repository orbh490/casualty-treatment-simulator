package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

public class DebriefWindow extends JFrame {

	private static final Color HEADER_BG = new Color(58, 72, 43);
	private static final Color HEADER_FG = Color.WHITE;
	private static final Color CONTENT_BG = new Color(240, 237, 227);

	private JTextArea reportArea;

	public DebriefWindow() {
		setTitle("תחקיר אירוע רפואי (AI Debriefing)");
		setSize(520, 620);
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		setLayout(new BorderLayout());
		getContentPane().setBackground(CONTENT_BG);

		JPanel headerPanel = new JPanel();
		headerPanel.setBackground(HEADER_BG);
		headerPanel.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 10));
		JLabel titleLabel = new JLabel("סיכום ותחקיר זירה", SwingConstants.CENTER);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
		titleLabel.setForeground(HEADER_FG);
		headerPanel.add(titleLabel);
		add(headerPanel, BorderLayout.NORTH);

		reportArea = new JTextArea();
		reportArea.setEditable(false);
		reportArea.setFont(new Font("Arial", Font.PLAIN, 14));
		reportArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		reportArea.setLineWrap(true);
		reportArea.setWrapStyleWord(true);
		reportArea.setBackground(CONTENT_BG);
		reportArea.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		reportArea.setText("\n\n   משדר נתוני זירה...\n   מנתח החלטות רפואיות בעזרת AI...\n   אנא המתן...");

		JScrollPane scrollPane = new JScrollPane(reportArea);
		scrollPane.setBorder(BorderFactory.createEmptyBorder());
		add(scrollPane, BorderLayout.CENTER);
	}

	// פונקציה שתופעל כשהתשובה מהשרת תגיע
	public void setReport(String report) {
		reportArea.setText(report);
	}
}
