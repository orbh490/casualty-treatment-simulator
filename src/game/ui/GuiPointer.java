package game.ui;

import java.util.ArrayList;
import java.util.List;

import com.jme3.input.InputManager;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;

/**
 * עכבר ומקלדת לרכיבי ה-UI שמצוירים ב-Java2D (CanvasSprite). כל מסך נרשם כ-Target
 * ומקבל תנועה, לחיצה ומקשים כל עוד הוא פעיל. הקואורדינטות הן של שכבת ה-GUI.
 */
public final class GuiPointer implements RawInputListener {

	public interface Target {
		/** תנועת עכבר. */
		default void moved(float x, float y) {
		}

		/** לחיצה שמאלית (בשחרור). מחזיר true אם נלכדה. */
		default boolean clicked(float x, float y) {
			return false;
		}

		/** מקש נלחץ (קוד של KeyInput). */
		default void key(int keyCode) {
		}
	}

	private final InputManager input;
	private final List<Target> targets = new ArrayList<>();
	private boolean registered;

	public GuiPointer(InputManager input) {
		this.input = input;
	}

	public void add(Target t) {
		if (!registered) {
			input.addRawInputListener(this);
			registered = true;
		}
		if (!targets.contains(t)) {
			targets.add(t);
		}
	}

	public void remove(Target t) {
		targets.remove(t);
	}

	@Override
	public void onMouseMotionEvent(MouseMotionEvent e) {
		for (Target t : new ArrayList<>(targets)) {
			t.moved(e.getX(), e.getY());
		}
	}

	@Override
	public void onMouseButtonEvent(MouseButtonEvent e) {
		if (e.getButtonIndex() != MouseInput.BUTTON_LEFT || e.isPressed()) {
			return;
		}
		for (Target t : new ArrayList<>(targets)) {
			if (t.clicked(e.getX(), e.getY())) {
				e.setConsumed();
				return;
			}
		}
	}

	@Override
	public void onKeyEvent(KeyInputEvent e) {
		if (!e.isPressed() || e.isRepeating()) {
			return;
		}
		for (Target t : new ArrayList<>(targets)) {
			t.key(e.getKeyCode());
		}
	}

	@Override
	public void beginInput() {
	}

	@Override
	public void endInput() {
	}

	@Override
	public void onJoyAxisEvent(JoyAxisEvent e) {
	}

	@Override
	public void onJoyButtonEvent(JoyButtonEvent e) {
	}

	@Override
	public void onTouchEvent(TouchEvent e) {
	}
}
