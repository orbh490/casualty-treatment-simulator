package game;

import java.util.function.BiConsumer;

import com.jme3.asset.AssetManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.math.FastMath;
import com.jme3.scene.Node;

import game.ui.GuiPointer;
import game.ui.LearnScreen;
import game.ui.menu.KeysCard;
import game.ui.menu.LearnCard;
import game.ui.menu.MenuPanel;
import game.ui.menu.MenuShade;
import i18n.I18n;
import i18n.Lang;
import network.AiTreatmentService;

/**
 * התפריט הראשי: הלוח בצד ההתחלה (ימין בעברית), כרטיסי הלמידה והמקשים בצד השני,
 * ומאחוריהם צילום של הזירה הנבחרת בתנועת זום איטית ובמעבר הדרגתי. מסך הלמידה מחליף
 * את הלוחות על אותו רקע.
 */
public class MainMenuScreen implements GuiPointer.Target, MenuPanel.Actions {

	private static final float FADE_SECONDS = 0.6f;
	private static final int MARGIN = 24;

	private final AssetManager assetManager;
	private final Node guiNode;
	private final GuiPointer pointer;
	private final int screenWidth, screenHeight;
	private final BiConsumer<Integer, Arena.Preset> onStart;

	private final Node root = new Node("MainMenu");
	private final MenuShade shade;
	private final MenuPanel panel;
	private final KeysCard keys;
	private final LearnCard learnCard;
	private final LearnScreen learn;
	private boolean shown;

	private BackgroundFlipbook background, fadingIn;
	private float fadeTime;

	public MainMenuScreen(AssetManager assetManager, Node guiNode, InputManager input, int screenWidth,
			int screenHeight, boolean aiEnabled, BiConsumer<Integer, Arena.Preset> onStart) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.pointer = new GuiPointer(input);
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		this.onStart = onStart;
		shade = new MenuShade(assetManager, screenWidth, screenHeight);
		panel = new MenuPanel(assetManager, screenHeight - MARGIN * 2, aiEnabled, this);
		keys = new KeysCard(assetManager);
		learnCard = new LearnCard(assetManager, this::openLearn);
		learn = new LearnScreen(assetManager, guiNode, screenWidth, screenHeight, () -> guiNode.attachChild(root));
	}

	public void show() {
		background = newBackground(panel.arena(), 0f);
		background.attachTo(guiNode);
		shade.attachTo(root);
		panel.attachTo(root);
		keys.attachTo(root);
		learnCard.attachTo(root);
		layout();
		guiNode.attachChild(root);
		pointer.add(this);
		shown = true;
	}

	/** מיקום לפי השפה, וציור מחדש. */
	private void layout() {
		boolean rtl = I18n.rtl();
		float panelX = rtl ? screenWidth - MARGIN - panel.width() : MARGIN;
		panel.setTopLeft(panelX, screenHeight - MARGIN, 3f);
		float keysX = rtl ? MARGIN + 4 : screenWidth - MARGIN - 4 - keys.width();
		keys.setPosition(keysX, MARGIN + 4, 3f);
		learnCard.setPosition(keysX, MARGIN + 4 + keys.height() + 14, 3f);
		shade.setPosition(0, 0, 2f);
		shade.redraw();
		panel.redraw();
		keys.redraw();
		learnCard.redraw();
	}

	private BackgroundFlipbook newBackground(Arena.Preset arena, float depth) {
		BackgroundFlipbook b = new BackgroundFlipbook(assetManager, arena.photo(), screenWidth, screenHeight);
		b.setDepth(depth);
		return b;
	}

	// ---------------------------------------------------------------- הבחירות בלוח

	/** הרקע החדש נכנס מעל הישן בהדרגה, וממשיך את אותה תנועת מצלמה. */
	@Override
	public void arenaChanged(Arena.Preset arena) {
		if (fadingIn != null) {
			background.detachFrom(guiNode);
			background = fadingIn;
		}
		fadingIn = newBackground(arena, 1f);
		fadingIn.setTime(background.getTime());
		fadingIn.setAlpha(0f);
		fadingIn.attachTo(guiNode);
		fadeTime = 0f;
	}

	@Override
	public void languageChanged(Lang lang) {
		I18n.setLang(lang);
		AiTreatmentService.setLanguage(lang);
		layout();
	}

	@Override
	public void start(int patientCount, Arena.Preset arena) {
		onStart.accept(patientCount, arena);
	}

	/** מסך הלמידה מחליף את לוחות התפריט; סגירה מחזירה אותם. */
	private void openLearn(LearnScreen.Tab tab) {
		root.removeFromParent();
		if (learnCard.clearHover()) {
			learnCard.redraw();
		}
		learn.open(tab);
	}

	// ---------------------------------------------------------------- קלט (GuiPointer קורא רק כשהתפריט מוצג)

	@Override
	public void moved(float x, float y) {
		if (learn.isOpen()) {
			learn.moved(x, y);
			return;
		}
		panel.moved(x, y);
		learnCard.moved(x, y);
	}

	@Override
	public void pressed(float x, float y) {
		if (learn.isOpen()) {
			learn.pressed(x, y);
		}
	}

	@Override
	public void scrolled(float x, float y, float notches) {
		if (learn.isOpen()) {
			learn.scrolled(x, y, notches);
		}
	}

	@Override
	public boolean consumes(int keyCode) {
		return learn.consumes(keyCode);
	}

	@Override
	public boolean clicked(float x, float y) {
		if (learn.isOpen()) {
			return learn.clicked(x, y);
		}
		return learnCard.clicked(x, y) || panel.clicked(x, y);
	}

	@Override
	public void key(int keyCode) {
		if (learn.isOpen()) {
			learn.key(keyCode);
		} else if (keyCode == KeyInput.KEY_RETURN || keyCode == KeyInput.KEY_NUMPADENTER) {
			panel.start();
		}
	}

	// ---------------------------------------------------------------- מחזור חיים

	public void update(float tpf) {
		learn.update(tpf);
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
		shown = false;
		learn.close();
		pointer.remove(this);
		guiNode.detachChild(root);
		background.detachFrom(guiNode);
		if (fadingIn != null) {
			fadingIn.detachFrom(guiNode);
			fadingIn = null;
		}
	}
}
