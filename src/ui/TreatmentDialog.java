package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import i18n.I18n;
import model.Consciousness;
import model.Patient;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.RoundedPanel;
import ui.kit.TextLabel;
import ui.kit.ThemeButton;
import ui.kit.WindowShell;

/**
 * דיאלוג דיווח טיפול: מדדי הפצוע בקצרה, בחירת טריאז' (לא חובה) ותיאור חופשי של
 * הטיפול. ה-API לא השתנה: showDialog, getSelectedTriage, getTreatmentText.
 * Esc סוגר בלי לשלוח, Ctrl+Enter שולח.
 */
public class TreatmentDialog extends JDialog {

	public static final int RED = 1;
	public static final int YELLOW = 2;
	public static final int GREEN = 3;

	private static final int W = 600;

	private final Patient patient;
	private final JTextArea treatmentField;
	private final ThemeButton send;
	private final TriageOption[] options = new TriageOption[3];
	private int selected;
	private boolean confirmed = false;

	public TreatmentDialog(Patient patient) {
		super((Frame) null, I18n.t("treat.head") + " - " + I18n.patient(patient.getId()), true);
		this.patient = patient;
		setUndecorated(true);
		RoundedPanel surface = WindowShell.install(this, this);

		JPanel body = new JPanel();
		body.setOpaque(false);
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
		surface.add(body, BorderLayout.CENTER);
		int inner = W - 52;

		// כותרת: שם, פציעה וכפתור סגירה. גרירה מהכותרת.
		JPanel header = row();
		JPanel names = new JPanel();
		names.setOpaque(false);
		names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
		names.add(new TextLabel(I18n.t("treat.head"), 12.5f, Theme.TEXT_MUTED).width(inner - 60));
		names.add(new TextLabel(I18n.patient(patient.getId()), Theme.font(Weight.SEMIBOLD, 22f), Theme.TEXT)
				.width(inner - 60).lineHeight(30));
		names.add(new TextLabel(I18n.t("treat.injury", I18n.injury(patient.getInjuryDescription())), 13.5f,
				Theme.TEXT_2).width(inner - 60));
		header.add(names, BorderLayout.CENTER);
		JComponent close = WindowShell.closeButton(() -> setVisible(false));
		JPanel closeWrap = new JPanel(new BorderLayout());
		closeWrap.setOpaque(false);
		closeWrap.add(close, BorderLayout.NORTH);
		header.add(closeWrap, BorderLayout.LINE_END);
		WindowShell.dragBy(this, header);
		WindowShell.dragBy(this, names);
		body.add(header);
		body.add(gap(16));

		// מדדים בקצרה
		JPanel vitals = new JPanel(new GridLayout(1, 4, 8, 0));
		vitals.setOpaque(false);
		boolean dead = patient.isDead();
		vitals.add(new Chip(I18n.t("vitals.hr"), dead ? "0" : String.valueOf(patient.getHeartRate()), true,
				Theme.MONITOR));
		vitals.add(new Chip(I18n.t("vitals.bp"),
				dead ? "0/0" : patient.getSystolicBP() + "/" + patient.getDiastolicBP(), true, Theme.BP));
		Consciousness c = patient.getConsciousness();
		vitals.add(new Chip(I18n.t("vitals.avpu"), I18n.consciousness(c), false,
				c == Consciousness.ALERT ? Theme.TEXT : Theme.WARN));
		boolean bleeding = patient.getIsBleeding() && !dead;
		vitals.add(new Chip(I18n.t("vitals.bleeding"),
				I18n.t(bleeding ? "vitals.bleeding.active" : "vitals.bleeding.none"), false,
				bleeding ? Theme.ERROR : Theme.MONITOR));
		limit(vitals, 64);
		body.add(vitals);
		body.add(gap(20));

		// תגובת ה-AI האחרונה, כדי שבהמשך הטיפול רואים מה נאמר בפעם הקודמת
		String lastAi = dead ? null : patient.getAiMessage();
		if (lastAi != null && !lastAi.isBlank()) {
			body.add(lastAiPanel(lastAi.strip(), inner));
			body.add(gap(20));
		}


		// טריאז'
		JPanel triHead = row();
		triHead.add(new TextLabel(I18n.t("treat.triage"), Theme.font(Weight.MEDIUM, 14f), Theme.TEXT).width(200),
				BorderLayout.LINE_START);
		triHead.add(new TextLabel(I18n.t("treat.optional"), 12f, Theme.TEXT_MUTED).align(1).width(320),
				BorderLayout.CENTER);
		body.add(triHead);
		body.add(gap(8));
		JPanel tri = new JPanel(new GridLayout(1, 3, 10, 0));
		tri.setOpaque(false);
		for (int i = 0; i < 3; i++) {
			options[i] = new TriageOption(i + 1);
			tri.add(options[i]);
		}
		limit(tri, 74);
		body.add(tri);
		// מסמנים מראש רק סיווג שהחובש כבר בחר - אחרת שום דבר לא מסומן, כדי שאישור
		// של טיפול בלבד לא ייחשב כסיווג
		if (patient.isTriageLocked()) {
			selected = Math.max(1, Math.min(3, patient.getTriagePriority()));
		}
		body.add(gap(20));

		// תיאור הטיפול
		body.add(new TextLabel(I18n.t("treat.ask"), Theme.font(Weight.MEDIUM, 14f), Theme.TEXT).width(inner));
		body.add(gap(8));
		treatmentField = new JTextArea(5, 20) {
			@Override
			protected void paintComponent(Graphics g0) {
				super.paintComponent(g0);
				if (getText().isEmpty()) {
					Graphics2D g = (Graphics2D) g0.create();
					g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
							RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
					Insets in = getInsets();
					Paint.text(g, I18n.t("treat.placeholder"), getFont(), Theme.TEXT_MUTED, in.left,
							getWidth() - in.right, in.top + g.getFontMetrics(getFont()).getAscent(), -1);
					g.dispose();
				}
			}
		};
		treatmentField.setLineWrap(true);
		treatmentField.setWrapStyleWord(true);
		treatmentField.setOpaque(false);
		treatmentField.setFont(Theme.font(15f));
		treatmentField.setForeground(Theme.TEXT);
		treatmentField.setCaretColor(Theme.TEXT);
		treatmentField.setSelectionColor(Theme.alpha(Theme.PRIMARY, 0.45f));
		treatmentField.setSelectedTextColor(Color.WHITE);
		treatmentField.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		treatmentField.setFocusTraversalKeys(java.awt.KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
		JScrollPane scroll = new JScrollPane(treatmentField);
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.setBorder(null);
		RoundedPanel field = new RoundedPanel(new BorderLayout(), Theme.INSET, 12).withBorder(Theme.HAIRLINE);
		field.add(scroll);
		limit(field, 132);
		body.add(field);
		body.add(gap(8));
		body.add(new TextLabel(I18n.t("treat.note"), 12.5f, Theme.TEXT_MUTED).width(inner));
		body.add(gap(20));

		// כפתורים
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
		buttons.setOpaque(false);
		ThemeButton cancel = new ThemeButton(I18n.t("common.cancel"), ThemeButton.Kind.SECONDARY).size(20, 44);
		send = new ThemeButton(I18n.t("treat.send"), ThemeButton.Kind.PRIMARY).size(24, 44);
		send.setFont(Theme.font(Weight.SEMIBOLD, 15f));
		cancel.setFont(Theme.font(15f));
		cancel.setForeground(Theme.TEXT);
		send.setForeground(Color.WHITE);
		cancel.addActionListener(e -> setVisible(false));
		send.addActionListener(e -> confirm());
		buttons.add(cancel);
		buttons.add(send);
		limit(buttons, 50);
		body.add(buttons);

		treatmentField.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				refresh();
			}

			public void removeUpdate(DocumentEvent e) {
				refresh();
			}

			public void changedUpdate(DocumentEvent e) {
				refresh();
			}
		});
		WindowShell.bindKey(this, WindowShell.esc(), "cancel", () -> setVisible(false));
		WindowShell.bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "send",
				this::confirm);

		ComponentOrientation o = I18n.rtl() ? ComponentOrientation.RIGHT_TO_LEFT : ComponentOrientation.LEFT_TO_RIGHT;
		getRootPane().applyComponentOrientation(o);
		refresh();
		setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		pack();
		setSize(W + WindowShell.SHADOW * 2, getHeight());
		setLocationRelativeTo(null);
	}

	private void confirm() {
		if (!send.isEnabled()) {
			return;
		}
		confirmed = true;
		setVisible(false);
	}

	/** הכפתור הראשי: "שליחת טיפול" אם יש טקסט, "שמירת סיווג" אם נבחר רק סיווג. */
	private void refresh() {
		boolean hasText = !treatmentField.getText().isBlank();
		boolean triageChanged = selected != 0 && !(patient.isTriageLocked() && patient.getTriagePriority() == selected);
		send.setText(I18n.t(hasText || !triageChanged ? "treat.send" : "treat.save"));
		send.setEnabled(hasText || triageChanged);
		send.revalidate();
		for (TriageOption t : options) {
			t.repaint();
		}
	}

	/** כרטיס "תגובה אחרונה מה-AI": פס צבעוני בצד ההתחלה, כותרת קטנה וטקסט. ארוך מדי נגלל. */
	private static JComponent lastAiPanel(String text, int inner) {
		final int maxText = 150;
		RoundedPanel card = new RoundedPanel(new BorderLayout(), Theme.FILL_SOFT, 12) {
			@Override
			protected void paintComponent(Graphics g0) {
				super.paintComponent(g0);
				Graphics2D g = (Graphics2D) g0.create();
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				float x = I18n.rtl() ? getWidth() - 3 : 0;
				Paint.round(g, x, 10, 3, getHeight() - 20, 1.5f, Theme.alpha(Theme.MONITOR, 0.7f));
				g.dispose();
			}
		};
		card.setBorder(BorderFactory.createEmptyBorder(10, 16, 12, 16));
		JPanel col = new JPanel();
		col.setOpaque(false);
		col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
		col.add(new TextLabel(I18n.t("treat.lastAi"), Theme.font(Weight.MEDIUM, 12f), Theme.MONITOR).width(inner - 32));
		col.add(gap(4));
		TextLabel msg = new TextLabel(text, 14f, Theme.TEXT_SOFT).width(inner - 32);
		if (msg.getPreferredSize().height > maxText) {
			JPanel holder = new JPanel(new BorderLayout());
			holder.setOpaque(false);
			holder.add(msg, BorderLayout.NORTH);
			JScrollPane sp = new JScrollPane(holder, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
					JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
			sp.setOpaque(false);
			sp.getViewport().setOpaque(false);
			sp.setBorder(null);
			sp.getVerticalScrollBar().setUI(new InventoryWindow.ThinScroll());
			sp.getVerticalScrollBar().setOpaque(false);
			sp.getVerticalScrollBar().setPreferredSize(new java.awt.Dimension(8, 0));
			sp.getVerticalScrollBar().setUnitIncrement(14);
			sp.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
			sp.setPreferredSize(new java.awt.Dimension(inner - 32, maxText));
			sp.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, maxText));
			col.add(sp);
		} else {
			col.add(msg);
		}
		card.add(col);
		card.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
		card.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private static JPanel row() {

		JPanel p = new JPanel(new BorderLayout(12, 0));
		p.setOpaque(false);
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	private static Box.Filler gap(int h) {
		return (Box.Filler) Box.createRigidArea(new Dimension(0, h));
	}

	private static void limit(JComponent c, int h) {
		c.setPreferredSize(new Dimension(W - 52, h));
		c.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
		c.setAlignmentX(LEFT_ALIGNMENT);
	}

	/** מדד אחד בשורת המדדים. */
	private static final class Chip extends JComponent {
		private final String label, value;
		private final boolean numeric;
		private final Color color;

		Chip(String label, String value, boolean numeric, Color color) {
			this.label = label;
			this.value = value;
			this.numeric = numeric;
			this.color = color;
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			int w = getWidth(), h = getHeight();
			Paint.round(g, 0, 0, w, h, 12, Theme.FILL_SOFT);
			Paint.text(g, label, Theme.font(11.5f), Theme.TEXT_MUTED, 12, w - 12, 22, -1);
			if (numeric) {
				Font f = Theme.font(Weight.SEMIBOLD, 18f);
				float vw = Paint.ltrWidth(g, value, f);
				Paint.ltr(g, value, f, color, I18n.rtl() ? w - 12 - vw : 12, 48);
			} else {
				Paint.text(g, Paint.fit(g, value, Theme.font(Weight.MEDIUM, 14.5f), w - 24),
						Theme.font(Weight.MEDIUM, 14.5f), color, 12, w - 12, 47, -1);
			}
			g.dispose();
		}
	}

	/** כרטיס בחירת טריאז'. לחיצה חוזרת מבטלת את הבחירה. */
	private final class TriageOption extends JComponent {
		private final int priority;
		private boolean hover;

		TriageOption(int priority) {
			this.priority = priority;
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			setFocusable(true);
			addMouseListener(new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					toggle();
				}

				@Override
				public void mouseEntered(MouseEvent e) {
					hover = true;
					repaint();
				}

				@Override
				public void mouseExited(MouseEvent e) {
					hover = false;
					repaint();
				}
			});
			getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggle");
			getActionMap().put("toggle", new javax.swing.AbstractAction() {
				@Override
				public void actionPerformed(java.awt.event.ActionEvent e) {
					toggle();
				}
			});
			addFocusListener(new java.awt.event.FocusAdapter() {
				@Override
				public void focusGained(java.awt.event.FocusEvent e) {
					repaint();
				}

				@Override
				public void focusLost(java.awt.event.FocusEvent e) {
					repaint();
				}
			});
		}

		private void toggle() {
			selected = selected == priority ? 0 : priority;
			refresh();
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			aa(g);
			int w = getWidth(), h = getHeight();
			boolean on = selected == priority;
			Color tc = Theme.triageColor(priority);
			Paint.round(g, 0, 0, w, h, 14, on ? Theme.alpha(tc, 0.22f) : hover ? Theme.FILL : Theme.FILL_SOFT);
			Paint.roundStroke(g, 0, 0, w, h, 14, on ? tc : Theme.HAIRLINE, on ? 2f : 1f);
			if (isFocusOwner()) {
				Paint.roundStroke(g, 2, 2, w - 4, h - 4, 12, Theme.alpha(Theme.TEXT, 0.6f), 1.5f);
			}
			boolean rtl = I18n.rtl();
			float dx = rtl ? w - 22 : 22;
			Paint.dot(g, dx, 28, 7, tc);
			float l = rtl ? 14 : 38, r = rtl ? w - 38 : w - 14;
			Paint.text(g, I18n.triage(priority), Theme.font(Weight.SEMIBOLD, 15.5f), Theme.TEXT, l, r, 33, -1);
			Paint.text(g, Paint.fit(g, I18n.t("treat.desc." + priority), Theme.font(12f), w - 28),
					Theme.font(12f), Theme.TEXT_2, 14, w - 14, 57, -1);
			g.dispose();
		}
	}

	private static void aa(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
	}

	/** מציג את הדיאלוג (חוסם עד לסגירה) ומחזיר האם המשתמש אישר (ולא ביטל/סגר). */
	public boolean showDialog() {
		toFront();
		treatmentField.requestFocusInWindow();
		setVisible(true);
		return confirmed;
	}

	/** הסיווג שנבחר, או 0 אם החובש לא בחר צבע. */
	public int getSelectedTriage() {
		return selected;
	}

	public String getTreatmentText() {
		return treatmentField.getText().trim();
	}
}
