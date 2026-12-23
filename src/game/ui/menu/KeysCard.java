package game.ui.menu;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;

import game.ui.CanvasSprite;
import i18n.I18n;
import ui.Theme;
import ui.kit.Paint;
import ui.kit.Text;

/** כרטיס המקשים: מה כל מקש עושה בתרגיל. */
public final class KeysCard extends CanvasSprite {

	public static final int WIDTH = 300, HEIGHT = 224;

	public KeysCard(AssetManager assets) {
		super(assets, "MenuKeys", WIDTH, HEIGHT);
	}

	@Override
	protected void paint(Graphics2D g) {
		int w = width(), h = height();
		Paint.panel(g, 0, 0, w, h, 16, Theme.MENU_PANEL);
		float l = 18, r = w - 18;
		Paint.text(g, I18n.t("menu.keys"), Theme.font(13f), Theme.TEXT_2, l, r, 30, -1);
		String[][] rows = { { "W", "A", "S", "D", I18n.t("menu.key.move") },
				{ I18n.t("menu.key.lmb"), I18n.t("menu.key.vitals") }, { I18n.t("menu.key.rmb"), I18n.t("menu.key.treat") },
				{ "I", I18n.t("menu.key.kit") }, { "F", I18n.t("menu.key.end") },
				{ "Esc", I18n.t("menu.key.pause") } };
		boolean rtl = I18n.rtl();
		float y = 50;
		Font capF = Theme.font(11f);
		g.setFont(capF);
		float col = 0;
		for (String[] row : rows) {
			float sum = 0;
			for (int i = 0; i < row.length - 1; i++) {
				sum += Text.width(g, row[i]) + 17;
			}
			col = Math.max(col, sum + 9);
		}
		for (String[] row : rows) {
			// המקשים בצד ההתחלה, והתיאורים מיושרים לעמודה אחת אחריהם
			float cx = rtl ? r : l;
			for (int i = 0; i < row.length - 1; i++) {
				g.setFont(capF);
				float cw = Text.width(g, row[i]) + 14;
				float x0 = rtl ? cx - cw : cx;
				Paint.round(g, x0, y, cw, 20, 6, Theme.FILL_HOVER);
				Paint.roundStroke(g, x0, y, cw, 20, 6, new Color(255, 255, 255, 30), 1f);
				Paint.text(g, row[i], capF, Theme.TEXT, x0, x0 + cw, y + 14, 0);
				cx += rtl ? -(cw + 3) : cw + 3;
			}
			float tl = rtl ? l : l + col, tr = rtl ? r - col : r;
			Paint.text(g, row[row.length - 1], Theme.font(13f), Theme.TEXT_SOFT, tl, tr, y + 15, -1);
			y += 28;
		}
	}
}
