package game.ui;

import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;

/** רכיב מצויר עם אזורים לחיצים: draw מצייר ורושם אותם ב-hot, והעכבר נבדק מולם. */
public abstract class ClickSprite extends CanvasSprite {

	protected final Hotspots hot = new Hotspots();

	protected ClickSprite(AssetManager assetManager, String name, int width, int height) {
		super(assetManager, name, width, height);
	}

	@Override
	protected final void paint(Graphics2D g) {
		hot.clear();
		draw(g);
	}

	protected abstract void draw(Graphics2D g);

	/** תנועת עכבר (קואורדינטות GUI). מצייר מחדש רק אם הריחוף השתנה. */
	public void moved(float x, float y) {
		if (contains(x, y) ? hot.hover(localX(x), localY(y)) : hot.clearHover()) {
			redraw();
		}
	}

	/** לחיצה (קואורדינטות GUI). true אם היא על הרכיב, גם כשאין שם כפתור. */
	public boolean clicked(float x, float y) {
		if (!contains(x, y)) {
			return false;
		}
		hot.click(localX(x), localY(y));
		return true;
	}

	/** מבטל ריחוף בלי לצייר. true אם היה כזה. */
	public boolean clearHover() {
		return hot.clearHover();
	}
}
