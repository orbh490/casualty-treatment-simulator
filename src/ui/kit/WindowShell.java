package ui.kit;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;

import ui.Theme;

/**
 * מסגרת אחידה לכל החלונות: חלון בלי מסגרת של Windows, משטח עגול עם קו מתאר עדין
 * וצל רך מסביב. אם המערכת לא תומכת בשקיפות לפי פיקסל, נופלים לחלון אטום רגיל.
 * החלון נגרר מכל אזור שסומן כ"ידית" (בדרך כלל הכותרת).
 */
public final class WindowShell {

	/** רוחב השוליים השקופים שבהם מצויר הצל. */
	public static final int SHADOW = 18;

	private WindowShell() {
	}

	/**
	 * מתקין את המסגרת על חלון שעוד לא הוצג (חייב להיות undecorated) ומחזיר את המשטח
	 * הפנימי, שאליו מוסיפים את התוכן. הגודל שנותנים לחלון כולל את שולי הצל.
	 */
	public static RoundedPanel install(Window window, RootPaneContainer rpc) {
		boolean translucent = translucencySupported();
		JPanel outer = new ShadowPanel(translucent);
		RoundedPanel surface = new RoundedPanel(new BorderLayout(), Theme.WINDOW, Theme.RADIUS_WINDOW)
				.withBorder(Theme.HAIRLINE);
		if (!translucent) {
			surface.setFill(Theme.SURFACE);
			surface.setRadius(0);
		}
		outer.add(surface, BorderLayout.CENTER);
		rpc.setContentPane(outer);
		if (translucent) {
			window.setBackground(new Color(0, 0, 0, 0));
		}
		return surface;
	}

	/** הופך רכיב (למשל הכותרת) לידית גרירה של החלון. */
	public static void dragBy(Window window, Component handle) {
		MouseAdapter m = new MouseAdapter() {
			private Point start;

			@Override
			public void mousePressed(MouseEvent e) {
				start = e.getLocationOnScreen();
				start.translate(-window.getX(), -window.getY());
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				if (start != null) {
					Point p = e.getLocationOnScreen();
					window.setLocation(p.x - start.x, p.y - start.y);
				}
			}
		};
		handle.addMouseListener(m);
		handle.addMouseMotionListener(m);
	}

	/** מקש שמפעיל פעולה בכל מקום בחלון (Esc לסגירה, Ctrl+Enter לשליחה...). */
	public static void bindKey(RootPaneContainer rpc, KeyStroke key, String name, Runnable action) {
		JComponent root = rpc.getRootPane();
		root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
		root.getActionMap().put(name, new javax.swing.AbstractAction() {
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e) {
				action.run();
			}
		});
	}

	/** כפתור סגירה עגול עם X מצויר (הגופן לא כולל את התו ✕). */
	public static JComponent closeButton(Runnable action) {
		JComponent b = new JComponent() {
			boolean hover;
			{
				setPreferredSize(new java.awt.Dimension(32, 32));
				setMaximumSize(getPreferredSize());
				setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
				addMouseListener(new MouseAdapter() {
					@Override
					public void mouseClicked(MouseEvent e) {
						action.run();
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
			}

			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = (Graphics2D) g0.create();
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				if (hover) {
					g.setColor(Theme.FILL_HOVER);
					g.fillOval(0, 0, 32, 32);
				}
				g.setColor(hover ? Theme.TEXT : Theme.TEXT_2);
				g.setStroke(new java.awt.BasicStroke(1.7f, java.awt.BasicStroke.CAP_ROUND,
						java.awt.BasicStroke.JOIN_ROUND));
				g.draw(new java.awt.geom.Line2D.Float(11, 11, 21, 21));
				g.draw(new java.awt.geom.Line2D.Float(21, 11, 11, 21));
				g.dispose();
			}
		};
		b.setToolTipText(i18n.I18n.t("common.close"));
		return b;
	}

	public static KeyStroke esc() {
		return KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
	}

	private static boolean translucencySupported() {
		try {
			GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
			return gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
		} catch (Exception e) {
			return false;
		}
	}

	/** שוליים שקופים עם צל רך בכמה שכבות סביב המשטח. */
	private static final class ShadowPanel extends JPanel {
		private final boolean translucent;

		ShadowPanel(boolean translucent) {
			super(new BorderLayout());
			this.translucent = translucent;
			setOpaque(!translucent);
			setBackground(Theme.SURFACE);
			int pad = translucent ? SHADOW : 0;
			setBorder(BorderFactory.createEmptyBorder(pad, pad, pad + 4, pad));
		}

		@Override
		protected void paintComponent(Graphics g0) {
			if (!translucent) {
				super.paintComponent(g0);
				return;
			}
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth(), h = getHeight();
			for (int i = SHADOW; i > 0; i -= 2) {
				float a = 0.045f * (1f - i / (float) SHADOW) + 0.004f;
				g.setColor(new Color(0, 0, 0, a));
				float r = (Theme.RADIUS_WINDOW + i) * 2f;
				g.fill(new RoundRectangle2D.Float(SHADOW - i, SHADOW - i + 4, w - 2 * (SHADOW - i), h - 2 * (SHADOW - i) - 4,
						r, r));
			}
			g.dispose();
		}
	}
}
