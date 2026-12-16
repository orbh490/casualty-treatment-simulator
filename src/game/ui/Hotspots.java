package game.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * אזורים לחיצים בתוך CanvasSprite, נאספים בזמן הציור (כך שהם תמיד תואמים למה
 * שצויר) ונבדקים מול העכבר. מחזיק גם את האזור שהעכבר מעליו כרגע.
 */
public final class Hotspots {

	private record Spot(String id, float x, float y, float w, float h, Runnable action) {
		boolean hit(float px, float py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private final List<Spot> spots = new ArrayList<>();
	private String hover;

	/** לקרוא בתחילת paint. */
	public void clear() {
		spots.clear();
	}

	public void add(String id, float x, float y, float w, float h, Runnable action) {
		spots.add(new Spot(id, x, y, w, h, action));
	}

	public boolean isHover(String id) {
		return id.equals(hover);
	}

	/** מעדכן ריחוף לפי נקודה בקואורדינטות התמונה. מחזיר true אם השתנה (צריך לצייר מחדש). */
	public boolean hover(float x, float y) {
		String h = null;
		for (int i = spots.size() - 1; i >= 0; i--) {
			if (spots.get(i).hit(x, y)) {
				h = spots.get(i).id;
				break;
			}
		}
		boolean changed = h == null ? hover != null : !h.equals(hover);
		hover = h;
		return changed;
	}

	public boolean clearHover() {
		boolean changed = hover != null;
		hover = null;
		return changed;
	}

	/** מפעיל את האזור שבנקודה. מחזיר true אם היה כזה. */
	public boolean click(float x, float y) {
		for (int i = spots.size() - 1; i >= 0; i--) {
			Spot s = spots.get(i);
			if (s.hit(x, y)) {
				if (s.action != null) {
					s.action.run();
				}
				return true;
			}
		}
		return false;
	}
}
