package game.ui;

import java.awt.Color;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.scene.Node;

import i18n.I18n;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * התפריט שנפתח ב-Esc בזמן תרגיל: המשך, סיום ותחקיר, חזרה לתפריט ויציאה מהמשחק.
 * פעולות שמוחקות את התרגיל מבקשות אישור באותו לוח. המסך רק מציג ומדווח על הבחירה;
 * עצירת השעון ושחרור העכבר הם של המנוע (Actions).
 */
public final class PauseMenu implements GuiPointer.Target {

	/** נקרא אחרי שהתפריט כבר נסגר, על התהליך של המנוע. */
	public interface Actions {
		void resume();

		void endExercise();

		void mainMenu();

		void quit();
	}

	private enum View {
		MENU, CONFIRM_MENU, CONFIRM_QUIT
	}

	/** אטום, כדי שהתווית של הפצוע שבכוונת לא תציץ מאחורי הכפתורים. */
	private static final Color PANEL = new Color(26, 32, 23);
	private static final float PAD = 28, ROW = 52, GAP = 10;

	private final Node guiNode;
	private final GuiPointer pointer;
	private final int w, h;
	/** קנה מידה ביחס לעיצוב (1280x720). */
	private final float s;
	private final Actions actions;
	private final Node root = new Node("PauseMenu");
	private final Shade shade;
	private final Panel panel;
	private View view = View.MENU;
	private boolean open;

	public PauseMenu(AssetManager assets, Node guiNode, InputManager input, int w, int h, Actions actions) {
		this.guiNode = guiNode;
		this.pointer = new GuiPointer(input);
		this.w = w;
		this.h = h;
		this.s = Math.min(w / 1280f, h / 720f);
		this.actions = actions;
		shade = new Shade(assets);
		panel = new Panel(assets);
		shade.attachTo(root);
		panel.attachTo(root);
		shade.setPosition(0, 0, 0f);
		panel.setPosition(Math.round((w - panel.width()) / 2f), Math.round((h - panel.height()) / 2f), 1f);
		root.setLocalTranslation(0, 0, 60f); // מעל ה-HUD
	}

	public boolean isOpen() {
		return open;
	}

	public void open() {
		if (open) {
			return;
		}
		open = true;
		view = View.MENU;
		panel.hot.clearHover();
		shade.redraw();
		panel.redraw();
		guiNode.attachChild(root);
		pointer.add(this);
	}

	/** סוגר בלי להפעיל פעולה. */
	public void close() {
		if (!open) {
			return;
		}
		open = false;
		root.removeFromParent();
		pointer.remove(this);
	}

	private void choose(Runnable action) {
		close();
		action.run();
	}

	private void show(View v) {
		view = v;
		panel.hot.clearHover();
		panel.redraw();
	}

	// ---------------------------------------------------------------- קלט

	@Override
	public void moved(float x, float y) {
		boolean changed = panel.contains(x, y) ? panel.hot.hover(panel.localX(x), panel.localY(y))
				: panel.hot.clearHover();
		if (changed) {
			panel.redraw();
		}
	}

	@Override
	public boolean clicked(float x, float y) {
		if (panel.contains(x, y)) {
			panel.hot.click(panel.localX(x), panel.localY(y));
		}
		return true;
	}

	/** בלי זה אותה לחיצת Esc גם תסגור את התפריט וגם תפתח אותו מחדש. */
	@Override
	public boolean consumes(int keyCode) {
		return open && keyCode == KeyInput.KEY_ESCAPE;
	}

	@Override
	public void key(int keyCode) {
		if (!open || keyCode != KeyInput.KEY_ESCAPE) {
			return;
		}
		if (view == View.MENU) {
			choose(actions::resume);
		} else {
			show(View.MENU);
		}
	}

	// ---------------------------------------------------------------- ציור

	private final class Shade extends CanvasSprite {
		Shade(AssetManager a) {
			super(a, "PauseShade", PauseMenu.this.w, PauseMenu.this.h);
		}

		@Override
		protected void paint(Graphics2D g) {
			g.setColor(new Color(10, 13, 9, 190));
			g.fillRect(0, 0, width(), height());
		}
	}

	private final class Panel extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Panel(AssetManager a) {
			super(a, "PausePanel", Math.round(400 * s),
					Math.round((PAD + 76 + ROW * 4 + GAP * 2 + 25 + PAD) * s));
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			float r = width() - PAD * s, l = PAD * s;
			boolean menu = view == View.MENU;
			// לוח האישור נמוך יותר, וממורכז באותו מקום
			float ph = menu ? height() : (PAD + 80 + ROW * 2 + GAP + PAD) * s, top = (height() - ph) / 2f;
			Paint.round(g, 0, top, width(), ph, 22 * s, PANEL);
			Paint.roundStroke(g, 0, top, width(), ph, 22 * s, Theme.HAIRLINE, 1f);
			Paint.text(g, I18n.t(switch (view) {
			case MENU -> "pause.title";
			case CONFIRM_MENU -> "pause.menu.confirm";
			case CONFIRM_QUIT -> "pause.quit.confirm";
			}), Theme.font(Weight.SEMIBOLD, 24 * s), Theme.TEXT, l, r, top + (PAD + 22) * s, -1);
			float y = Paint.paragraph(g, I18n.t(menu ? "pause.text" : "pause.lost"), Theme.font(15 * s), Theme.TEXT_2, l, r,
					top + (PAD + 34) * s, 22 * s);
			if (!menu) {
				y += 24 * s;
				boolean quit = view == View.CONFIRM_QUIT;
				button(g, "yes", I18n.t(quit ? "pause.quit" : "pause.menu"), l, r, y, true,
						() -> choose(quit ? actions::quit : actions::mainMenu));
				button(g, "no", I18n.t("pause.cancel"), l, r, y + (ROW + GAP) * s, false, () -> show(View.MENU));
				return;
			}
			y = (PAD + 76) * s;
			button(g, "resume", I18n.t("pause.resume"), l, r, y, true, () -> choose(actions::resume));
			y += (ROW + GAP) * s;
			button(g, "end", I18n.t("pause.end"), l, r, y, false, () -> choose(actions::endExercise));
			// קו מפריד: מכאן התרגיל לא נשמר
			y += (ROW + 12) * s;
			g.setColor(Theme.HAIRLINE);
			g.fill(new java.awt.geom.Rectangle2D.Float(l, y, r - l, 1));
			y += 13 * s;
			button(g, "menu", I18n.t("pause.menu"), l, r, y, false, () -> show(View.CONFIRM_MENU));
			y += (ROW + GAP) * s;
			button(g, "quit", I18n.t("pause.quit"), l, r, y, false, () -> show(View.CONFIRM_QUIT));
		}

		private void button(Graphics2D g, String id, String label, float l, float r, float y, boolean primary,
				Runnable action) {
			boolean hov = hot.isHover(id);
			Color fill = primary ? (hov ? Theme.PRIMARY_HOVER : Theme.PRIMARY) : hov ? Theme.FILL_HOVER : Theme.FILL;
			Paint.round(g, l, y, r - l, ROW * s, 13 * s, fill);
			Paint.text(g, label, Theme.font(primary ? Weight.SEMIBOLD : Weight.MEDIUM, 16 * s),
					primary ? Color.WHITE : Theme.TEXT, l, r, y + (ROW / 2 + 5.5f) * s, 0);
			hot.add(id, l, y, r - l, ROW * s, action);
		}
	}
}
