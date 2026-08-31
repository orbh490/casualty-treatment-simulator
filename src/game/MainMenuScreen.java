package game;

import java.util.function.IntConsumer;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.simsilica.lemur.Axis;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.FillMode;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.component.SpringGridLayout;
import com.simsilica.lemur.component.QuadBackgroundComponent;

/**
 * מסך פתיחה בתוך מנוע ה-3D (Lemur) לבחירת תרחיש: MCI, פצוע בודד, או כמות
 * מותאמת אישית. כל האלמנטים יושבים בתוך כרטיס ("bubble") אחד עם רקע, במקום
 * טקסט צף חופשי. הבחירה מסמנת מצב מקומי בלבד - הסימולציה מתחילה רק בלחיצה על
 * "Start Simulation". הטקסט באנגלית כי פונט ה-Lemur/JME ברירת המחדל
 * (Default.fnt) לא כולל גליפים בעברית.
 */
public class MainMenuScreen {

	private static final int MIN_CUSTOM_COUNT = 1;
	private static final int MAX_CUSTOM_COUNT = 12;

	private static final String BACKGROUND_IMAGE = "MenuBackground/menu_bg_hero.jpg";

	private static final ColorRGBA CARD_BACKGROUND = new ColorRGBA(0.09f, 0.11f, 0.08f, 0.85f);
	private static final ColorRGBA ROW_BACKGROUND = new ColorRGBA(0.16f, 0.19f, 0.14f, 0.9f);
	private static final ColorRGBA TEXT_COLOR = ColorRGBA.White;
	private static final ColorRGBA ACCENT_COLOR = new ColorRGBA(0.85f, 0.75f, 0.35f, 1f);
	private static final ColorRGBA MUTED_COLOR = new ColorRGBA(0.65f, 0.68f, 0.6f, 1f);
	private static final ColorRGBA START_BG_ENABLED = new ColorRGBA(0.85f, 0.75f, 0.35f, 0.95f);
	private static final ColorRGBA START_BG_DISABLED = new ColorRGBA(0.3f, 0.3f, 0.26f, 0.6f);
	private static final ColorRGBA START_TEXT_ENABLED = new ColorRGBA(0.12f, 0.13f, 0.08f, 1f);

	private final AssetManager assetManager;
	private final Node guiNode;
	private final int screenWidth;
	private final int screenHeight;
	private final BitmapFont guiFont;
	private final IntConsumer onStart;

	private int customCount = 5;
	private int selectedPatientCount = 0; // 0 = עדיין לא נבחר תרחיש
	private String selectedScenarioName = null;

	private Container card;
	private Label customCountLabel;
	private Label selectionLabel;
	private Button startButton;
	private BackgroundFlipbook background;

	public MainMenuScreen(AssetManager assetManager, Node guiNode, int screenWidth, int screenHeight,
			BitmapFont guiFont, IntConsumer onStart) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		this.guiFont = guiFont;
		this.onStart = onStart;
	}

	public void show() {
		background = new BackgroundFlipbook(assetManager, BACKGROUND_IMAGE, screenWidth, screenHeight);
		background.attachTo(guiNode);

		card = new Container(new SpringGridLayout(Axis.Y, Axis.X, FillMode.None, FillMode.Even));
		card.setBackground(new QuadBackgroundComponent(CARD_BACKGROUND));
		card.setInsets(new Insets3f(24, 30, 24, 30));

		card.addChild(label("CASUALTY TREATMENT SIMULATOR", 26, ACCENT_COLOR));
		card.addChild(label("Choose a scenario", 16, TEXT_COLOR));
		card.addChild(spacer());

		card.addChild(sectionLabel("PRESET SCENARIOS"));
		card.addChild(button("MCI (3 casualties)", () -> selectScenario(3, "MCI (3 casualties)")));
		card.addChild(button("Single Casualty", () -> selectScenario(1, "Single Casualty")));

		card.addChild(spacer());
		card.addChild(sectionLabel("CUSTOM SCENARIO"));
		Container customRow = new Container(new SpringGridLayout(Axis.X, Axis.Y));
		customRow.setBackground(new QuadBackgroundComponent(ROW_BACKGROUND));
		customRow.setInsets(new Insets3f(6, 10, 6, 10));
		customCountLabel = label("Custom count: " + customCount, 18, TEXT_COLOR);
		customRow.addChild(customCountLabel);
		customRow.addChild(button("-", () -> adjustCustomCount(-1)));
		customRow.addChild(button("+", () -> adjustCustomCount(1)));
		card.addChild(customRow);

		card.addChild(spacer());
		selectionLabel = label("Selected: (choose a scenario above)", 18, MUTED_COLOR);
		card.addChild(selectionLabel);

		card.addChild(spacer());
		card.addChild(spacer());
		startButton = new Button("START SIMULATION");
		startButton.setFont(guiFont);
		startButton.setFontSize(24);
		startButton.setTextHAlignment(HAlignment.Center);
		startButton.setInsets(new Insets3f(14, 10, 14, 10));
		startButton.addClickCommands(source -> onStart.accept(selectedPatientCount));
		setStartButtonEnabled(false);
		card.addChild(startButton);

		guiNode.attachChild(card);

		Vector3f size = card.getPreferredSize();
		card.setLocalTranslation(screenWidth / 2f - size.x / 2f, screenHeight / 2f + size.y / 2f, 0);
	}

	private void selectScenario(int patientCount, String name) {
		selectedPatientCount = patientCount;
		selectedScenarioName = name;
		selectionLabel.setText("Selected: " + selectedScenarioName);
		selectionLabel.setColor(ACCENT_COLOR);
		setStartButtonEnabled(true);
	}

	/** כפתור ההתחלה חסום עד שהחובש בוחר תרחיש בפועל - מונע הפעלת סימולציה בלי בחירה. */
	private void setStartButtonEnabled(boolean enabled) {
		startButton.setEnabled(enabled);
		startButton.setBackground(new QuadBackgroundComponent(enabled ? START_BG_ENABLED : START_BG_DISABLED));
		startButton.setColor(enabled ? START_TEXT_ENABLED : MUTED_COLOR);
	}

	private void adjustCustomCount(int delta) {
		int newCount = customCount + delta;
		if (newCount < MIN_CUSTOM_COUNT || newCount > MAX_CUSTOM_COUNT) {
			return;
		}
		customCount = newCount;
		customCountLabel.setText("Custom count: " + customCount);
		selectScenario(customCount, "Custom (" + customCount + " casualties)");
	}

	private Label label(String text, float fontSize, ColorRGBA color) {
		Label l = new Label(text);
		l.setFont(guiFont);
		l.setFontSize(fontSize);
		l.setColor(color);
		l.setTextHAlignment(HAlignment.Center);
		return l;
	}

	private Label spacer() {
		return label(" ", 6, TEXT_COLOR);
	}

	private Label sectionLabel(String text) {
		return label(text, 12, MUTED_COLOR);
	}

	private Button button(String text, Runnable onClick) {
		return button(text, onClick, TEXT_COLOR);
	}

	private Button button(String text, Runnable onClick, ColorRGBA color) {
		Button b = new Button(text);
		b.setFont(guiFont);
		b.setFontSize(18);
		b.setColor(color);
		b.setTextHAlignment(HAlignment.Center);
		b.addClickCommands(source -> onClick.run());
		return b;
	}

	public void update(float tpf) {
		if (background != null) {
			background.update(tpf);
		}
	}

	public void hide() {
		guiNode.detachChild(card);
		if (background != null) {
			background.detachFrom(guiNode);
		}
	}
}
