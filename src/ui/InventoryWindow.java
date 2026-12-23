package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.Timer;

import i18n.I18n;
import model.MedicalInventory;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Panels;
import ui.kit.RoundedPanel;
import ui.kit.Text;
import ui.kit.TextLabel;
import ui.kit.WindowShell;

/**
 * תיק החובש בזמן אמת: פריטים לפי קטגוריות, עם פס כמות, סימון של מה שעומד להיגמר,
 * מה שאזל ומה שנוצל הרגע. מתרענן כל חצי שנייה. קריאה בלבד.
 */
public class InventoryWindow extends JFrame {

	private static final int W = 440, H = 640;
	private static final int CATEGORIES = 6;
	private static final long JUST_USED_MS = 5000;

	private final MedicalInventory inventory;
	private final Map<String, Integer> initial = new HashMap<>();
	private final Map<String, Integer> last = new HashMap<>();
	private final Map<String, Long> usedAt = new HashMap<>();
	private final TextLabel summary = new TextLabel("", 12.5f, Theme.TEXT_MUTED).width(W - 48);
	private final KitList list = new KitList();
	/** מרענן את התצוגה כל חצי שנייה, כל עוד החלון פתוח. */
	private final Timer refreshTimer = new Timer(500, e -> refreshInventoryDisplay());
	/** הקטגוריה המוצגת, או -1 לכולן. */
	private int category = -1;

	public InventoryWindow(MedicalInventory inventory) {
		this.inventory = inventory;
		setTitle(I18n.t("kit.title"));
		setUndecorated(true);
		setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE); // סגירת החלון לא סוגרת את הסימולטור
		RoundedPanel surface = WindowShell.install(this, this);
		last.putAll(inventory.getAllItems());
		initial.putAll(last);
		MedicalInventory.initialCounts().forEach((item, count) -> initial.merge(item, count, Math::max));

		JPanel top = Panels.column();
		top.setBorder(BorderFactory.createEmptyBorder(22, 24, 10, 24));
		top.add(header());
		top.add(Panels.gap(10));
		top.add(summary);
		top.add(Panels.gap(12));
		top.add(new Filter());
		surface.add(top, BorderLayout.NORTH);

		JScrollPane scroll = Panels.scroll(list, 24);
		scroll.setBorder(BorderFactory.createEmptyBorder(0, 14, 16, 14));
		surface.add(scroll, BorderLayout.CENTER);

		WindowShell.bindKey(this, WindowShell.esc(), "close", this::dispose);
		Panels.orient(this);
		setSize(W + WindowShell.SHADOW * 2, H);
		setLocationRelativeTo(null);

		refreshInventoryDisplay();
		refreshTimer.start();
	}

	private JComponent header() {
		JPanel names = Panels.column();
		names.add(new TextLabel(I18n.t("kit.title"), Theme.font(Weight.SEMIBOLD, 21f), Theme.TEXT).width(320)
				.lineHeight(30));
		names.add(new TextLabel(I18n.t("kit.sub"), 13f, Theme.TEXT_2).width(320));
		JPanel close = Panels.clear(new BorderLayout());
		close.add(WindowShell.closeButton(this::dispose), BorderLayout.NORTH);
		JPanel head = Panels.clear(new BorderLayout(12, 0));
		head.add(names, BorderLayout.CENTER);
		head.add(close, BorderLayout.LINE_END);
		WindowShell.dragBy(this, head);
		WindowShell.dragBy(this, names);
		return head;
	}

	@Override
	public void dispose() {
		refreshTimer.stop();
		super.dispose();
	}

	/** קורא את המלאי, מסמן מה ירד מאז הפעם הקודמת, ומצייר מחדש. */
	public void refreshInventoryDisplay() {
		Map<String, Integer> now = inventory.getAllItems();
		long t = System.currentTimeMillis();
		int low = 0, out = 0;
		for (Map.Entry<String, Integer> e : now.entrySet()) {
			Integer prev = last.get(e.getKey());
			if (prev != null && e.getValue() < prev) {
				usedAt.put(e.getKey(), t);
			}
			initial.merge(e.getKey(), e.getValue(), Math::max);
			if (e.getValue() == 0) {
				out++;
			} else if (isLow(e.getKey(), e.getValue())) {
				low++;
			}
		}
		last.clear();
		last.putAll(now);
		List<String> parts = new ArrayList<>();
		if (low > 0) {
			parts.add(I18n.t("kit.lowCount", low));
		}
		if (out > 0) {
			parts.add(I18n.t("kit.outCount", out));
		}
		summary.setText(String.join(I18n.rtl() ? "  ,  " : ",  ", parts));
		list.revalidate();
		list.repaint();
	}

	private boolean isLow(String key, int count) {
		int max = initial.getOrDefault(key, count);
		return count > 0 && max > 1 && count <= Math.max(1, max / 4);
	}

	private List<String> itemsOf(int cat) {
		List<String> out = new ArrayList<>();
		for (String k : last.keySet()) {
			if (I18n.itemCategory(k) == cat) {
				out.add(k);
			}
		}
		out.sort((a, b) -> I18n.item(a).compareTo(I18n.item(b)));
		return out;
	}

	/** בורר קטגוריות בצורת גלולות שנשברות לשורות. */
	private final class Filter extends JComponent {
		private final List<float[]> boxes = new ArrayList<>();
		private int hover = -2;

		Filter() {
			setAlignmentX(LEFT_ALIGNMENT);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			MouseAdapter m = new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					int i = at(e.getX(), e.getY());
					if (i != -2) {
						category = i;
						repaint();
						list.revalidate();
						list.repaint();
					}
				}

				@Override
				public void mouseMoved(MouseEvent e) {
					int i = at(e.getX(), e.getY());
					if (i != hover) {
						hover = i;
						repaint();
					}
				}

				@Override
				public void mouseExited(MouseEvent e) {
					hover = -2;
					repaint();
				}
			};
			addMouseListener(m);
			addMouseMotionListener(m);
		}

		private String label(int i) {
			return i < 0 ? I18n.t("kit.all") : I18n.t("kit.cat." + i);
		}

		private int at(int x, int y) {
			for (float[] b : boxes) {
				if (x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + 30) {
					return (int) b[3];
				}
			}
			return -2;
		}

		/** מחשב מיקומים; מחזיר את הגובה. */
		private int layoutPills(Graphics2D g, int width) {
			boxes.clear();
			Font f = Theme.font(12.5f);
			g.setFont(f);
			float x = 0, y = 0;
			for (int i = -1; i < CATEGORIES; i++) {
				float w = Text.width(g, label(i)) + 26;
				if (x > 0 && x + w > width) {
					x = 0;
					y += 36;
				}
				float bx = I18n.rtl() ? width - x - w : x;
				boxes.add(new float[] { bx, y, w, i });
				x += w + 6;
			}
			return (int) y + 30;
		}

		@Override
		public Dimension getPreferredSize() {
			Graphics2D g = Paint.scratch();
			int h = layoutPills(g, getWidth() > 0 ? getWidth() : W - 48);
			g.dispose();
			return new Dimension(W - 48, h);
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = Paint.begin(g0);
			layoutPills(g, getWidth());
			for (float[] b : boxes) {
				int i = (int) b[3];
				boolean on = i == category;
				Paint.round(g, b[0], b[1], b[2], 30, 15,
						on ? Theme.TEXT : i == hover ? Theme.FILL_HOVER : Theme.FILL);
				Paint.text(g, label(i), Theme.font(on ? Weight.MEDIUM : Weight.REGULAR, 12.5f),
						on ? Theme.BG : Theme.TEXT_2, b[0], b[0] + b[2], b[1] + 19.5f, 0);
			}
			g.dispose();
		}
	}

	/** רשימת הפריטים, מקובצים לפי קטגוריה. */
	private final class KitList extends JComponent implements Scrollable {
		private static final int ROW = 48, HEAD = 40;

		private int contentHeight() {
			int h = 4;
			for (int c = 0; c < CATEGORIES; c++) {
				if (category >= 0 && c != category) {
					continue;
				}
				int n = itemsOf(c).size();
				if (n > 0) {
					h += HEAD + n * ROW + 8;
				}
			}
			return h;
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(W - 28, contentHeight());
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = Paint.begin(g0);
			int w = getWidth();
			float l = 10, r = w - 10, y = 4;
			for (int c = 0; c < CATEGORIES; c++) {
				if (category >= 0 && c != category) {
					continue;
				}
				List<String> items = itemsOf(c);
				if (items.isEmpty()) {
					continue;
				}
				Paint.text(g, I18n.t("kit.cat." + c), Theme.font(Weight.MEDIUM, 12.5f), Theme.TEXT_MUTED, l, r,
						y + 26, -1);
				y += HEAD;
				Paint.round(g, l - 4, y - 2, r - l + 8, items.size() * ROW + 4, 14, Theme.FILL_SOFT);
				for (int i = 0; i < items.size(); i++) {
					row(g, items.get(i), i == 0, l, r, y + i * ROW);
				}
				y += items.size() * ROW + 8;
			}
			g.dispose();
		}

		/** שורת פריט: שם בצד ההתחלה; כמות ופס בצד הסוף. */
		private void row(Graphics2D g, String item, boolean first, float l, float r, float y) {
			boolean rtl = I18n.rtl();
			int n = last.getOrDefault(item, 0), max = Math.max(1, initial.getOrDefault(item, n));
			boolean out = n == 0, low = isLow(item, n);
			Long used = usedAt.get(item);
			boolean just = used != null && System.currentTimeMillis() - used < JUST_USED_MS;
			if (just) {
				Paint.round(g, l, y + 2, r - l, ROW - 4, 10, Theme.alpha(Theme.MONITOR, 0.12f));
			}
			if (!first) {
				g.setColor(Theme.HAIRLINE);
				g.fillRect(Math.round(l + 12), Math.round(y), Math.round(r - l - 24), 1);
			}
			float numW = 64, barW = 70;
			float nameL = rtl ? l + 14 + numW + barW + 12 : l + 14;
			float nameR = rtl ? r - 14 : r - 14 - numW - barW - 12;
			Font nameF = Theme.font(14.5f);
			String tag = out ? I18n.t("kit.out") : just ? I18n.t("kit.justUsed") : null;
			Paint.text(g, Paint.fit(g, I18n.item(item), nameF, nameR - nameL), nameF,
					out ? Theme.TEXT_MUTED : Theme.TEXT, nameL, nameR, y + (tag != null ? 22 : 29), -1);
			if (tag != null) {
				Paint.text(g, tag, Theme.font(11.5f), out ? Theme.ERROR : Theme.MONITOR, nameL, nameR, y + 39, -1);
			}
			float barX = rtl ? l + 14 + numW : r - 14 - numW - barW, barY = y + ROW / 2f - 2.5f;
			Paint.round(g, barX, barY, barW, 5, 2.5f, new Color(255, 255, 255, 22));
			if (n > 0) {
				float fill = barW * n / max;
				Paint.round(g, rtl ? barX + barW - fill : barX, barY, Math.max(5, fill), 5, 2.5f,
						low ? Theme.WARN : Theme.MONITOR);
			}
			String count = n + " / " + max;
			Font countF = Theme.font(Weight.MEDIUM, 13.5f);
			Paint.ltr(g, count, countF, out ? Theme.ERROR : low ? Theme.WARN : Theme.TEXT_SOFT,
					rtl ? l + 14 : r - 14 - Paint.ltrWidth(g, count, countF), y + 29);
		}

		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
			return ROW / 2;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
			return r.height - ROW;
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
}
