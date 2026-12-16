package ui.kit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JButton;

import ui.Theme;

/**
 * כפתור בשפה העיצובית: ראשי (אדום), משני (מילוי שקוף) או שקט (טקסט בלבד). מצויר
 * כולו ב-Java2D - פינות עגולות, ריחוף, לחיצה וטבעת פוקוס גלויה למקלדת.
 */
public class ThemeButton extends JButton {

	public enum Kind {
		PRIMARY, SECONDARY, QUIET
	}

	private final Kind kind;
	private boolean hover, pressed, focusRing;
	private int radius = Theme.RADIUS_BUTTON;
	private int padX = 22, height = 42;

	public ThemeButton(String text, Kind kind) {
		super(text);
		this.kind = kind;
		setFont(Theme.font(kind == Kind.PRIMARY ? Theme.Weight.SEMIBOLD : Theme.Weight.REGULAR, 15f));
		setForeground(kind == Kind.PRIMARY ? Color.WHITE : kind == Kind.QUIET ? Theme.TEXT_2 : Theme.TEXT);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setFocusPainted(false);
		setOpaque(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		addMouseListener(new MouseAdapter() {
			@Override
			public void mouseEntered(MouseEvent e) {
				hover = true;
				repaint();
			}

			@Override
			public void mouseExited(MouseEvent e) {
				hover = false;
				pressed = false;
				repaint();
			}

			@Override
			public void mousePressed(MouseEvent e) {
				pressed = true;
				focusRing = false; // טבעת הפוקוס רק לניווט במקלדת
				repaint();
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				pressed = false;
				repaint();
			}
		});
		addFocusListener(new FocusAdapter() {
			@Override
			public void focusGained(FocusEvent e) {
				focusRing = e.getCause() == FocusEvent.Cause.TRAVERSAL_FORWARD
						|| e.getCause() == FocusEvent.Cause.TRAVERSAL_BACKWARD;
				repaint();
			}

			@Override
			public void focusLost(FocusEvent e) {
				focusRing = false;
				repaint();
			}
		});
	}

	public ThemeButton size(int padX, int height) {
		this.padX = padX;
		this.height = height;
		revalidate();
		return this;
	}

	public ThemeButton radius(int r) {
		this.radius = r;
		repaint();
		return this;
	}

	@Override
	public Dimension getPreferredSize() {
		FontMetrics fm = getFontMetrics(getFont());
		return new Dimension(fm.stringWidth(getText()) + padX * 2 + 6, height + 6);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		// 3 פיקסלים מכל צד שמורים לטבעת הפוקוס
		float x = 3, y = 3, w = getWidth() - 6, h = getHeight() - 6;
		float r = Math.min(radius, h / 2f) * 2f;
		RoundRectangle2D shape = new RoundRectangle2D.Float(x, y, w, h, r, r);
		Color fill = switch (kind) {
		case PRIMARY -> isEnabled() ? (hover ? Theme.PRIMARY_HOVER : Theme.PRIMARY) : Theme.FILL;
		case SECONDARY -> hover ? Theme.FILL_HOVER : Theme.FILL;
		case QUIET -> hover ? Theme.FILL : null;
		};
		if (pressed && isEnabled()) {
			fill = fill == null ? Theme.FILL_HOVER : fill.darker();
		}
		if (fill != null) {
			g.setColor(fill);
			g.fill(shape);
		}
		if (kind == Kind.SECONDARY || (kind == Kind.PRIMARY && !isEnabled())) {
			g.setColor(Theme.OUTLINE);
			g.setStroke(new BasicStroke(1f));
			g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, r, r));
		}
		if (focusRing && isFocusOwner()) {
			g.setColor(Theme.TEXT);
			g.setStroke(new BasicStroke(2f));
			g.draw(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, r + 4, r + 4));
		}
		g.setFont(getFont());
		g.setColor(isEnabled() ? getForeground() : Theme.TEXT_MUTED);
		FontMetrics fm = g.getFontMetrics();
		Text.drawCentered(g, getText(), getWidth() / 2f, (getHeight() - fm.getHeight()) / 2f + fm.getAscent());
		g.dispose();
	}
}
