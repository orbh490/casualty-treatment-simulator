package game.ui.menu;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.function.Consumer;

import com.jme3.asset.AssetManager;

import game.ui.ClickSprite;
import game.ui.LearnScreen;
import i18n.I18n;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/** כרטיס הלמידה, מעל כרטיס המקשים: הסכמה והפציעות הנפוצות. */
public final class LearnCard extends ClickSprite {

	private final Consumer<LearnScreen.Tab> onOpen;

	public LearnCard(AssetManager assets, Consumer<LearnScreen.Tab> onOpen) {
		super(assets, "MenuLearn", KeysCard.WIDTH, 190);
		this.onOpen = onOpen;
	}

	@Override
	protected void draw(Graphics2D g) {
		int w = width(), h = height();
		Paint.panel(g, 0, 0, w, h, 16, Theme.MENU_PANEL);
		Paint.text(g, I18n.t("menu.learn"), Theme.font(13f), Theme.TEXT_2, 18, w - 18, 30, -1);
		row(g, LearnScreen.Tab.SCHEME, "menu.learn.scheme", 44);
		row(g, LearnScreen.Tab.PROTOCOLS, "menu.learn.protocols", 44 + 62 + 8);
	}

	private void row(Graphics2D g, LearnScreen.Tab tab, String key, float y) {
		boolean rtl = I18n.rtl(), hov = hot.isHover(tab.name());
		float l = 12, r = width() - 12, rh = 62;
		Paint.round(g, l, y, r - l, rh, 12, hov ? Theme.FILL_HOVER : new Color(255, 255, 255, 6));
		Paint.roundStroke(g, l, y, r - l, rh, 12, Theme.OUTLINE, 1f);
		float ix = rtl ? r - 14 - 34 : l + 14;
		Paint.round(g, ix, y + 14, 34, 34, 10, Theme.FILL);
		if (tab == LearnScreen.Tab.SCHEME) {
			MenuIcons.steps(g, ix + 17, y + 31);
		} else {
			MenuIcons.bandage(g, ix + 17, y + 31);
		}
		float tl = rtl ? l + 30 : ix + 46, tr = rtl ? ix - 12 : r - 30;
		Paint.text(g, I18n.t(key), Theme.font(Weight.MEDIUM, 16f), Theme.TEXT, tl, tr, y + 28, -1);
		Paint.text(g, I18n.t(key + ".desc"), Theme.font(13f), Theme.TEXT_SOFT, tl, tr, y + 47, -1);
		// חץ בצד הסוף: הכפתור פותח מסך
		Paint.chevron(g, rtl ? l + 16 : r - 16, y + 31, rtl ? -1 : 1, 1f, hov ? Theme.TEXT : Theme.TEXT_MUTED);
		hot.add(tab.name(), l, y, r - l, rh, () -> onOpen.accept(tab));
	}
}
