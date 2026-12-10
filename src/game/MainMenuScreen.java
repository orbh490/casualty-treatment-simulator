package game;

import java.util.function.BiConsumer;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.Axis;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.FillMode;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.VAlignment;
import com.simsilica.lemur.component.IconComponent;
import com.simsilica.lemur.component.QuadBackgroundComponent;
import com.simsilica.lemur.component.SpringGridLayout;
import com.simsilica.lemur.event.DefaultMouseListener;
import com.simsilica.lemur.event.MouseEventControl;

/**
 * מסך הפתיחה: לוח צד בצבעי זית עם בחירת תרחיש (MCI, פצוע בודד, כמות מותאמת) ובחירת
 * זירה (יום/דמדומים/לילה). הרקע הוא צילום אמיתי של הזירה הנבחרת מתוך המנוע,
 * ומתחלף (עם מעבר הדרגתי) ברגע שבוחרים זירה. כפתור ההתחלה פעיל רק אחרי שנבחר
 * תרחיש. הטקסט באנגלית כמו ה-HUD; הפונט (Bahnschrift) נוצר בזמן ריצה ב-UiFont.
 */
public class MainMenuScreen {

	private static final int MIN_CUSTOM_COUNT = 1;
	private static final int MAX_CUSTOM_COUNT = 12;

	// --- פלטה: זית שדה, חול, לבן-עצם, ואדום מד"א יחיד לסימון ולהתחלה ---
	private static final ColorRGBA PANEL = srgb(0x1C2117, 0.93f);
	private static final ColorRGBA ROW = srgb(0x262C20, 1f);
	private static final ColorRGBA ROW_HOVER = srgb(0x2E3527, 1f);
	private static final ColorRGBA ROW_SELECTED = srgb(0x384130, 1f);
	private static final ColorRGBA LINE = srgb(0x4A5240, 1f);
	private static final ColorRGBA SAND = srgb(0xCBB990, 1f);
	private static final ColorRGBA BONE = srgb(0xEFEAE0, 1f);
	private static final ColorRGBA RED = srgb(0xC62F28, 1f);
	private static final ColorRGBA RED_HOVER = srgb(0xD8403A, 1f);
	private static final ColorRGBA CLEAR = new ColorRGBA(0, 0, 0, 0);

	private static final float PANEL_WIDTH = 470f;
	private static final float PAD = 40f;
	private static final float FADE_SECONDS = 0.45f;

	private static final String STYLE = "medsim"; // סגנון ריק: בלי עיצוב ה-Glass של Lemur

	private final AssetManager assetManager;
	private final Node guiNode;
	private final int screenWidth;
	private final int screenHeight;
	private final BiConsumer<Integer, Arena.Preset> onStart;

	private final BitmapFont titleFont, bodyFont, smallFont;

	private int customCount = 5;
	private int selectedPatientCount = 0; // 0 = עדיין לא נבחר תרחיש
	private Container selectedRow;
	private Arena.Preset selectedArena = Arena.Preset.DAY;

	private final Node root = new Node("MainMenu");
	private Container mcRow, singleRow, customRow;
	private Label customCountLabel;
	private final Container[] arenaTiles = new Container[Arena.Preset.values().length];
	private Label arenaDescription;
	private Container startButton;
	private Label startLabel;
	private boolean startHover;

	private BackgroundFlipbook background, fadingIn;
	private float fadeTime;

	public MainMenuScreen(AssetManager assetManager, Node guiNode, int screenWidth, int screenHeight,
			BiConsumer<Integer, Arena.Preset> onStart) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		this.onStart = onStart;
		titleFont = UiFont.create(assetManager, "Bahnschrift", java.awt.Font.BOLD, 40);
		bodyFont = UiFont.create(assetManager, "Bahnschrift", java.awt.Font.PLAIN, 20);
		smallFont = UiFont.create(assetManager, "Bahnschrift", java.awt.Font.PLAIN, 16);
	}

	public void show() {
		background = new BackgroundFlipbook(assetManager, backgroundFor(selectedArena), screenWidth, screenHeight);
		background.setDepth(0f);
		background.attachTo(guiNode);

		// לוח הצד: מלבן בגובה המסך, שקוף מעט כדי שהזירה תורגש מאחוריו
		Geometry panel = new Geometry("MenuPanel", new Quad(PANEL_WIDTH, screenHeight));
		Material pm = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		pm.setColor("Color", PANEL);
		pm.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
		panel.setMaterial(pm);
		panel.setLocalTranslation(0, 0, 2f);
		root.attachChild(panel);

		Container content = new Container(new SpringGridLayout(Axis.Y, Axis.X, FillMode.None, FillMode.Even), STYLE);
		content.setPreferredSize(new Vector3f(PANEL_WIDTH - PAD * 2, 0, 0));

		content.addChild(text("Casualty Treatment", titleFont, BONE));
		content.addChild(text("Simulator", titleFont, BONE));
		content.addChild(gap(6));
		content.addChild(text("Combat medic field training", smallFont, SAND));
		content.addChild(gap(34));

		content.addChild(text("Scenario", smallFont, SAND));
		content.addChild(gap(8));
		mcRow = optionRow("Mass casualty", "3 casualties", () -> selectScenario(mcRow, 3));
		content.addChild(mcRow);
		content.addChild(gap(6));
		singleRow = optionRow("Single casualty", "1 casualty", () -> selectScenario(singleRow, 1));
		content.addChild(singleRow);
		content.addChild(gap(6));
		customRow = customRow();
		content.addChild(customRow);
		content.addChild(gap(30));

		content.addChild(text("Arena", smallFont, SAND));
		content.addChild(gap(8));
		Container tiles = new Container(new SpringGridLayout(Axis.X, Axis.Y, FillMode.Even, FillMode.None), STYLE);
		for (Arena.Preset p : Arena.Preset.values()) {
			Container tile = arenaTile(p);
			arenaTiles[p.ordinal()] = tile;
			tiles.addChild(tile);
		}
		content.addChild(tiles);
		content.addChild(gap(10));
		arenaDescription = text(describe(selectedArena), smallFont, SAND);
		content.addChild(arenaDescription);

		content.setLocalTranslation(PAD, screenHeight - PAD, 3f);
		root.attachChild(content);

		startButton = new Container(new SpringGridLayout(Axis.Y, Axis.X, FillMode.Even, FillMode.Even), STYLE);
		startButton.setPreferredSize(new Vector3f(PANEL_WIDTH - PAD * 2, 58, 0));
		startLabel = text("", bodyFont, BONE);
		startLabel.setTextHAlignment(HAlignment.Center);
		startLabel.setTextVAlignment(VAlignment.Center);
		startButton.addChild(startLabel);
		onMouse(startButton, () -> {
			if (selectedPatientCount > 0) {
				onStart.accept(selectedPatientCount, selectedArena);
			}
		}, hover -> {
			startHover = hover;
			refreshStart();
		});
		startButton.setLocalTranslation(PAD, PAD + 58, 3f);
		root.attachChild(startButton);

		refreshArenaTiles();
		refreshStart();
		guiNode.attachChild(root);
	}

	// ------------------------------------------------------------ selection

	private void selectScenario(Container row, int patientCount) {
		selectedRow = row;
		selectedPatientCount = patientCount;
		for (Container r : new Container[] { mcRow, singleRow, customRow }) {
			paintRow(r, false);
		}
		refreshStart();
	}

	private void selectArena(Arena.Preset preset) {
		if (preset == selectedArena) {
			return;
		}
		selectedArena = preset;
		arenaDescription.setText(describe(preset));
		refreshArenaTiles();

		// הרקע החדש נכנס מעל הישן בהדרגה, וממשיך את אותה תנועת מצלמה
		if (fadingIn != null) {
			background.detachFrom(guiNode);
			background = fadingIn;
		}
		fadingIn = new BackgroundFlipbook(assetManager, backgroundFor(preset), screenWidth, screenHeight);
		fadingIn.setTime(background.getTime());
		fadingIn.setDepth(1f);
		fadingIn.setAlpha(0f);
		fadingIn.attachTo(guiNode);
		fadeTime = 0f;
	}

	private void adjustCustomCount(int delta) {
		customCount = Math.max(MIN_CUSTOM_COUNT, Math.min(MAX_CUSTOM_COUNT, customCount + delta));
		customCountLabel.setText(customCount + (customCount == 1 ? " casualty" : " casualties"));
		selectScenario(customRow, customCount);
	}

	private void refreshStart() {
		boolean enabled = selectedPatientCount > 0;
		startLabel.setText(enabled ? "Start simulation" : "Choose a scenario to start");
		startLabel.setColor(enabled ? BONE : SAND);
		startButton.setBackground(
				new QuadBackgroundComponent(enabled ? (startHover ? RED_HOVER : RED) : ROW));
	}

	private void refreshArenaTiles() {
		for (Arena.Preset p : Arena.Preset.values()) {
			Container tile = arenaTiles[p.ordinal()];
			boolean on = p == selectedArena;
			// מסגרת: אדומה לנבחר, קו זית לשאר
			tile.setBackground(new QuadBackgroundComponent(on ? RED : LINE));
			((Label) tile.getChild(1)).setColor(on ? BONE : SAND);
		}
	}

	// ------------------------------------------------------------ building blocks

	/** שורת אפשרות: פס סימון משמאל, שם התרחיש, ומספר הפצועים מימין. כל השורה לחיצה. */
	private Container optionRow(String name, String detail, Runnable onClick) {
		Container row = rowContainer();
		row.addChild(marker());
		Label n = text(name, bodyFont, BONE);
		n.setInsets(new Insets3f(14, 14, 14, 0));
		row.addChild(n);
		Label d = text(detail, smallFont, SAND);
		d.setTextHAlignment(HAlignment.Right);
		d.setTextVAlignment(VAlignment.Center);
		d.setInsets(new Insets3f(0, 0, 0, 16));
		row.addChild(d);
		onMouse(row, onClick, hover -> paintRow(row, hover));
		paintRow(row, false);
		return row;
	}

	/** שורת "Custom" עם מונה: לחיצה על השורה או על -/+ בוחרת את התרחיש הזה. */
	private Container customRow() {
		Container row = new Container(new SpringGridLayout(Axis.X, Axis.Y, FillMode.None, FillMode.Even), STYLE);
		row.addChild(marker());
		Label n = text("Custom", bodyFont, BONE);
		n.setInsets(new Insets3f(14, 14, 14, 0));
		n.setPreferredSize(new Vector3f(PANEL_WIDTH - PAD * 2 - 5 - 14 - (34 + 96 + 34 + 12), 0, 0));
		row.addChild(n);
		row.addChild(stepper("-", -1));
		customCountLabel = text(customCount + " casualties", smallFont, SAND);
		customCountLabel.setTextHAlignment(HAlignment.Center);
		customCountLabel.setTextVAlignment(VAlignment.Center);
		customCountLabel.setPreferredSize(new Vector3f(96, 0, 0));
		row.addChild(customCountLabel);
		row.addChild(stepper("+", 1));
		row.addChild(gap(1)).setPreferredSize(new Vector3f(12, 1, 0));
		row.setPreferredSize(new Vector3f(PANEL_WIDTH - PAD * 2, 52, 0));
		onMouse(row, () -> selectScenario(row, customCount), hover -> paintRow(row, hover));
		paintRow(row, false);
		return row;
	}

	private Container stepper(String symbol, int delta) {
		Container box = new Container(new SpringGridLayout(Axis.Y, Axis.X, FillMode.Even, FillMode.Even), STYLE);
		box.setPreferredSize(new Vector3f(34, 34, 0));
		Label l = text(symbol, bodyFont, BONE);
		l.setTextHAlignment(HAlignment.Center);
		l.setTextVAlignment(VAlignment.Center);
		box.addChild(l);
		box.setBackground(new QuadBackgroundComponent(LINE));
		onMouse(box, () -> adjustCustomCount(delta),
				hover -> box.setBackground(new QuadBackgroundComponent(hover ? SAND.mult(0.55f) : LINE)));
		return box;
	}

	private Container rowContainer() {
		// המקום הפנוי בשורה הולך לרכיב האחרון (המספר, מיושר לימין)
		return new Container(new SpringGridLayout(Axis.X, Axis.Y, FillMode.Last, FillMode.Even), STYLE);
	}

	/** פס צר בצד השורה - אדום כשהשורה נבחרה. */
	private Container marker() {
		Container m = new Container(STYLE);
		m.setPreferredSize(new Vector3f(5, 0, 0));
		return m;
	}

	private void paintRow(Container row, boolean hover) {
		boolean on = row == selectedRow;
		row.setBackground(new QuadBackgroundComponent(on ? ROW_SELECTED : hover ? ROW_HOVER : ROW));
		((Container) row.getChild(0)).setBackground(new QuadBackgroundComponent(on ? RED : CLEAR));
	}

	/** אריח זירה: תמונה מוקטנת של הזירה ושם מתחתיה, בתוך מסגרת. */
	private Container arenaTile(Arena.Preset preset) {
		Container tile = new Container(new SpringGridLayout(Axis.Y, Axis.X, FillMode.None, FillMode.Even), STYLE);
		tile.setInsets(new Insets3f(0, 4, 0, 4));
		Container image = new Container(STYLE);
		IconComponent icon = new IconComponent(backgroundFor(preset));
		icon.setIconSize(new Vector2f(118, 66));
		icon.setMargin(3, 3);
		image.setBackground(icon);
		image.setPreferredSize(new Vector3f(124, 72, 0));
		tile.addChild(image);
		Label name = text(title(preset), smallFont, SAND);
		name.setTextHAlignment(HAlignment.Center);
		name.setInsets(new Insets3f(7, 0, 7, 0));
		tile.addChild(name);
		onMouse(tile, () -> selectArena(preset), hover -> {
		});
		return tile;
	}

	private Label text(String s, BitmapFont font, ColorRGBA color) {
		Label l = new Label(s, STYLE);
		l.setFont(font);
		l.setFontSize(font.getCharSet().getRenderedSize());
		l.setColor(color);
		return l;
	}

	private Label gap(float height) {
		Label l = new Label("", STYLE);
		l.setPreferredSize(new Vector3f(1, height, 0));
		return l;
	}

	private interface Hover {
		void changed(boolean hover);
	}

	private static void onMouse(Spatial target, Runnable click, Hover hover) {
		MouseEventControl.addListenersToSpatial(target, new DefaultMouseListener() {
			@Override
			protected void click(MouseButtonEvent event, Spatial t, Spatial capture) {
				click.run();
			}

			@Override
			public void mouseEntered(MouseMotionEvent event, Spatial t, Spatial capture) {
				hover.changed(true);
			}

			@Override
			public void mouseExited(MouseMotionEvent event, Spatial t, Spatial capture) {
				hover.changed(false);
			}
		});
	}

	// ------------------------------------------------------------ arena copy

	private static String backgroundFor(Arena.Preset p) {
		return "MenuBackground/arena_" + p.name().toLowerCase() + ".jpg";
	}

	private static String title(Arena.Preset p) {
		return switch (p) {
			case DAY -> "Day";
			case DUSK -> "Dusk";
			case NIGHT -> "Night";
		};
	}

	private static String describe(Arena.Preset p) {
		return switch (p) {
			case DAY -> "Midday sun over open desert.";
			case DUSK -> "Low sun, long shadows, warm haze.";
			case NIGHT -> "Dark. Your red headlamp lights only what's close.";
		};
	}

	private static ColorRGBA srgb(int hex, float alpha) {
		return new ColorRGBA().setAsSrgb(((hex >> 16) & 255) / 255f, ((hex >> 8) & 255) / 255f, (hex & 255) / 255f,
				alpha);
	}

	// ------------------------------------------------------------ lifecycle

	public void update(float tpf) {
		background.update(tpf);
		if (fadingIn != null) {
			fadingIn.update(tpf);
			fadeTime += tpf;
			float a = FastMath.clamp(fadeTime / FADE_SECONDS, 0f, 1f);
			fadingIn.setAlpha(a * a * (3 - 2 * a));
			if (a >= 1f) {
				background.detachFrom(guiNode);
				background = fadingIn;
				background.setDepth(0f);
				fadingIn = null;
			}
		}
	}

	public void hide() {
		guiNode.detachChild(root);
		background.detachFrom(guiNode);
		if (fadingIn != null) {
			fadingIn.detachFrom(guiNode);
		}
	}
}
