package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Font;
import java.util.Map;
import java.util.TreeMap;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

import model.MedicalInventory;

/**
 * חלון נפרד המציג את ניהול המלאי המלא של התיק בזמן אמת.
 */
public class InventoryWindow extends JFrame {

	private static final Color HEADER_BG = new Color(58, 72, 43);
	private static final Color HEADER_FG = Color.WHITE;
	private static final Color CONTENT_BG = new Color(240, 237, 227);

	private MedicalInventory inventory;
	private JTextPane inventoryArea;

	public InventoryWindow(MedicalInventory inventory) {
		this.inventory = inventory;

		setTitle("תיק חובש - ניהול מלאי וציוד");
		setSize(360, 460);
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE); // סגירת החלון לא סוגרת את הסימולטור כולו
		setLayout(new BorderLayout());
		getContentPane().setBackground(CONTENT_BG);

		JPanel headerPanel = new JPanel();
		headerPanel.setBackground(HEADER_BG);
		headerPanel.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 10));
		JLabel titleLabel = new JLabel("תוכן התיק המבצעי", SwingConstants.CENTER);
		titleLabel.setFont(new Font("Arial", Font.BOLD, 16));
		titleLabel.setForeground(HEADER_FG);
		headerPanel.add(titleLabel);
		add(headerPanel, BorderLayout.NORTH);

		inventoryArea = new JTextPane();
		inventoryArea.setEditable(false);
		inventoryArea.setFont(new Font("Monospaced", Font.PLAIN, 14));
		inventoryArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
		inventoryArea.setBackground(CONTENT_BG);
		inventoryArea.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

		JScrollPane scrollPane = new JScrollPane(inventoryArea);
		scrollPane.setBorder(BorderFactory.createEmptyBorder());
		add(scrollPane, BorderLayout.CENTER);

		refreshInventoryDisplay();

		// טיימר שמרענן את תצוגת המלאי בחלון כל חצי שניה
		Timer refreshTimer = new Timer(500, e -> refreshInventoryDisplay());
		refreshTimer.start();
	}

	/**
	 * מעדכן את הטקסט בחלון לפי מצב המלאי הנוכחי במפה, ממוין אלפביתית, כשפריטים
	 * שאזלו מודגשים באדום.
	 */
	public void refreshInventoryDisplay() {
		StyledDocument doc = inventoryArea.getStyledDocument();
		doc.putProperty("IGNORE_CHARSET_DIRECTIVE", Boolean.TRUE);

		SimpleAttributeSet normal = new SimpleAttributeSet();
		SimpleAttributeSet outOfStock = new SimpleAttributeSet();
		StyleConstants.setForeground(outOfStock, Color.RED);
		StyleConstants.setBold(outOfStock, true);

		try {
			doc.remove(0, doc.getLength());
			doc.insertString(doc.getLength(), "=== פריטים וכמויות בתיק ===\n\n", normal);

			for (Map.Entry<String, Integer> entry : new TreeMap<>(inventory.getAllItems()).entrySet()) {
				String line = String.format("• %-25s : %2d\n", entry.getKey(), entry.getValue());
				doc.insertString(doc.getLength(), line, entry.getValue() == 0 ? outOfStock : normal);
			}
		} catch (BadLocationException e) {
			// לא אמור לקרות - תמיד כותבים בסוף המסמך
			throw new IllegalStateException(e);
		}
	}
}
