package game;

import com.jme3.app.SimpleApplication;
import com.jme3.font.BitmapFont;
import com.jme3.system.AppSettings;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.style.BaseStyles;

import model.MedicalInventory;
import model.Patient;
import network.AiTreatmentService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

import knowledge.KnowledgePack;
import ui.DebriefInfo;
import ui.DebriefWindow;
import ui.StartupWindow;
import ui.InventoryWindow;
import javax.swing.SwingUtilities;

/**
 * מנוע המשחק התלת-ממדי של הסימולטור. מציג זירה תלת-ממדית עם פצועים ומצלמת בגובה
 * עיניים של חובש. משמש כ-orchestrator דק שמחבר בין הרכיבים: SceneEnvironment
 * (סצנה), PatientRegistry (פצועים), SimHud (ממשק), ו-SimInputController (קלט).
 **/
public class MedicalSim3D extends SimpleApplication {

	private int totalSecondsElapsed = 0;
	private float timeTimer = 0;

	private PatientRegistry patientRegistry;
	private SceneEnvironment sceneEnvironment;
	private MainMenuScreen mainMenuScreen;
	private SimHud hud;
	private BitmapFont guiFont;
	private MedicalInventory inventory = new MedicalInventory();
	private SimulationLog simulationLog = new SimulationLog();
	private SimInputController inputController;
	private game.ui.DeployScreen deployScreen;
	/** מסך הפתיחה: האם ה-AI זמין (משפיע על מה שהתפריט מציג). */
	private boolean aiEnabled = true;
	/** התרגיל הנוכחי, לתחקיר. */
	private int exercisePatients;
	private Arena.Preset exerciseArena;
	/** true אחרי סיום התרגיל: הזירה קפואה מאחורי חלון התחקיר עד "תרגיל חדש". */
	private boolean finished;
	/** חלון התיק הפתוח, אם יש. נגיש רק מה-thread של Swing. */
	private InventoryWindow invWindow;
	/** true כשמסך הטיפול פתוח: שעון התרגיל וההידרדרות של הפצועים עוצרים. */
	private boolean clockPaused;
	/** true כשתפריט ההשהיה (Esc) פתוח. נפרד מ-clockPaused, שמסך הטיפול מדליק ומכבה. */
	private boolean paused;
	private game.ui.PauseMenu pauseMenu;

	/** B7: מספר התרגיל הנוכחי. תשובת AI שמגיעה אחרי "תרגיל חדש" שייכת לתרגיל קודם ונזרקת. */
	private int runId = 0;
	/** B7: מה שהיה בסצנה לפני בניית הזירה - הכול מעבר לזה נמחק בחזרה לתפריט. */
	private SceneSnapshot beforeArena;

	private record SceneSnapshot(Set<com.jme3.scene.Spatial> root, Set<com.jme3.scene.Spatial> gui,
			Set<com.jme3.light.Light> lights, List<com.jme3.post.SceneProcessor> processors,
			com.jme3.math.ColorRGBA background, com.jme3.renderer.queue.RenderQueue.ShadowMode shadowMode) {
	}

	private Patient currentViewedPatient;

	/** חבילת הידע שנטענה במסך הפתיחה (ריקה אם אין). בשימוש בקריאות ה-AI. */
	private KnowledgePack knowledgePack = KnowledgePack.empty("not loaded");
	private KnowledgePack.Scenario scenario;
	private final Set<String> loggedDeaths = new HashSet<>();

	/** B8: מקבל כל שלב בנייה רגע לפני שהוא רץ (ו-READY בסוף). ברירת מחדל: כלום. */
	private java.util.function.Consumer<DeployStage> onDeployProgress = stage -> {
	};
	/** שלבי הבנייה שנשארו; כל פריים מריץ אחד. null כשלא בונים. */
	private java.util.ArrayDeque<Runnable> pendingBuild;

	public static void main(String[] args) {
		// מסך פתיחה: טוען ובודק את חבילת הידע ואת החיבור ל-Gemini לפני שחלון המשחק עולה
		StartupWindow.Result startup = StartupWindow.run();
		AiTreatmentService.setAiEnabled(startup.aiEnabled());
		// שפת תשובות ה-AI לפי הבחירה השמורה (התפריט מעדכן אותה כשמחליפים שפה)
		AiTreatmentService.setLanguage(i18n.Settings.language());

		MedicalSim3D app = new MedicalSim3D();
		app.knowledgePack = startup.pack();
		app.aiEnabled = startup.aiEnabled();

		// יצירת הגדרות למנוע וביטול מערכת השמע כדי למנוע קריסה
		AppSettings settings = new AppSettings(true);
		settings.setAudioRenderer(null); // מכבה את הסאונד לחלוטין
		app.setSettings(settings);
		settings.setResolution(1280, 720);
		app.setShowSettings(false);
		app.start();
	}

	@Override
	public void simpleInitApp() {
		settings.setTitle("סימולטור רפואה דחופה - זירת תלת-ממד");
		// Esc לא סוגר את המשחק (ברירת המחדל של SimpleApplication). יוצאים בסגירת החלון;
		// מסך הלמידה וחלונות Swing מטפלים ב-Esc בעצמם.
		if (inputManager.hasMapping(INPUT_MAPPING_EXIT)) {
			inputManager.deleteMapping(INPUT_MAPPING_EXIT);
		}

		// חייב לרוץ ראשון - רושם את locator הנכסים (Models/) שממנו כל מודל/טקסטורה נטענים
		sceneEnvironment = new SceneEnvironment(assetManager, rootNode, cam, renderManager, viewPort, flyCam,
				inputManager);
		sceneEnvironment.init();

		GuiGlobals.initialize(this);
		BaseStyles.loadGlassStyle();
		GuiGlobals.getInstance().getStyles().setDefaultStyle(BaseStyles.GLASS);

		setDisplayFps(false);
		setDisplayStatView(false);

		// פונט אחד (תומך עברית) לכל טקסט Lemur - גם התפריט וגם ה-HUD
		guiFont = assetManager.loadFont("Interface/Fonts/Default.fnt");

		// מציגים מסך בחירת תרחיש לפני שהסימולציה בפועל מתחילה - העכבר נשאר חופשי
		// ללחיצה על כפתורים, ותנועת המצלמה כבויה כדי שלא תסתובב בזמן לחיצה
		flyCam.setEnabled(false);
		showMainMenu();
	}

	/**
	 * B8: מסך הטעינה נרשם כאן. הוא מקבל כל DeployStage רגע לפני שהשלב רץ, ואת READY
	 * כשהזירה מוכנה (אז מסתירים אותו). נקרא על התהליך של המנוע.
	 */
	public void setDeployProgress(java.util.function.Consumer<DeployStage> onProgress) {
		this.onDeployProgress = onProgress == null ? stage -> {
		} : onProgress;
	}

	/**
	 * נקרא בלחיצה על "התחל סימולציה". הבנייה מתפצלת לשלבים, אחד בכל פריים, כדי
	 * שמסך הטעינה יוצג ויתעדכן בינתיים. הסדר זהה לסדר המקורי.
	 */
	private void startSimulation(int patientCount, Arena.Preset arena) {
		mainMenuScreen.hide();
		exercisePatients = patientCount;
		exerciseArena = arena;
		finished = false;
		beforeArena = new SceneSnapshot(new HashSet<>(rootNode.getChildren()), new HashSet<>(guiNode.getChildren()),
				lightsOf(rootNode),
				new ArrayList<>(viewPort.getProcessors()), viewPort.getBackgroundColor().clone(),
				rootNode.getShadowMode());
		pendingBuild = new java.util.ArrayDeque<>();
		step(DeployStage.ARENA, () -> sceneEnvironment.buildArena(arena));
		step(DeployStage.CASUALTIES, () -> {
			PatientRegistry registry = new PatientRegistry(assetManager, rootNode);
			registry.spawnRandomPatients(patientCount);
			patientRegistry = registry;
		});
		step(DeployStage.KNOWLEDGE, this::applyKnowledgeForScenario);
		step(DeployStage.ATMOSPHERE, sceneEnvironment::applyAtmosphere);
		step(DeployStage.HUD, () -> {
			hud = new SimHud(assetManager, guiNode, guiFont, settings.getWidth(), settings.getHeight());
			hud.init();
		});
		// הקלט נבנה כאן אבל נרשם רק ב-beginExercise, כשמסך הטעינה נעלם
		step(DeployStage.CONTROLS,
				() -> inputController = new SimInputController(inputManager, cam, rootNode, patientRegistry, this));
		// הפריים הנוכחי רק מציג את מסך הטעינה עם השלב הראשון; הבנייה מתחילה בפריים הבא.
		// כל שלב מכריז על השלב שאחריו בסופו, כך שהפריים שמצויר ביניהם כבר מראה אותו.
		onDeployProgress.accept(DeployStage.ARENA);
	}

	/**
	 * נקרא כשמסך הטעינה נעלם (אחרי לפחות 7 שניות, או בסוף בנייה ארוכה יותר): רק מכאן
	 * התרגיל רץ - השעון מתחיל מ-00:00, ותנועה וקלט נדלקים.
	 */
	private void beginExercise() {
		if (patientRegistry == null || inputController == null) {
			return; // חזרה לתפריט באמצע, או שהבנייה לא הושלמה
		}
		totalSecondsElapsed = 0;
		timeTimer = 0;
		hud.updateTimer(0);
		flyCam.setEnabled(true);
		// ה-HUD כאן הוא תצוגה בלבד (בלי כפתורים לחיצים) - מכבים את ניהול העכבר של
		// Lemur כדי שהוא לא ידרוס בכל frame את נעילת הסמן למבט FPS
		GuiGlobals.getInstance().setCursorEventsEnabled(false);
		inputManager.setCursorVisible(false);
		inputController.registerMappings();
	}

	/** true מתחילת הבנייה ועד שמסך הטעינה נעלם: התרגיל עוד לא רץ. */
	private boolean deployScreenUp() {
		return deployScreen != null && deployScreen.isShowing();
	}

	private void step(DeployStage stage, Runnable work) {
		DeployStage next = DeployStage.values()[stage.ordinal() + 1];
		pendingBuild.add(() -> {
			work.run();
			onDeployProgress.accept(next);
		});
	}

	/** true בזמן שהזירה נבנית (בין "התחל" לבין READY). */
	public boolean isDeploying() {
		return pendingBuild != null;
	}

	/**
	 * בוחר מחבילת הידע רק את המודולים של הפציעות שבזירה, ושם אותם בהקשר הקבוע של
	 * קריאות הטיפול. מקומי ומיידי - לא צריך מסך טעינה.
	 */
	private void applyKnowledgeForScenario() {
		List<String> injuries = new ArrayList<>();
		patientRegistry.all().forEach(p -> injuries.add(p.getInjuryDescription()));
		scenario = knowledgePack.forInjuries(injuries);
		AiTreatmentService.setScenarioKnowledge(scenario.text(), knowledgePack.fullText(scenario.modules()));
		System.out.println("[KNOWLEDGE] scenario modules " + scenario.modules() + " ~" + scenario.estimatedTokens()
				+ " tokens" + (scenario.debriefTrimmed() ? " (debrief lines trimmed)" : "")
				+ (scenario.unmappedInjuries().isEmpty() ? "" : " unmapped " + scenario.unmappedInjuries()));
	}

	@Override
	public void simpleUpdate(float tpf) {
		if (pendingBuild != null) {
			// שלב בנייה אחד בכל פריים, כדי שמסך הטעינה יתעדכן בין השלבים
			Runnable next = pendingBuild.poll();
			if (next != null) {
				next.run();
			}
			if (pendingBuild.isEmpty()) {
				pendingBuild = null;
			}
			return;
		}
		if (patientRegistry == null) {
			// עדיין במסך הבחירה - הסימולציה לא התחילה
			mainMenuScreen.update(tpf);
			return;
		}
		if (deployScreenUp()) {
			return; // מסך הטעינה עוד מוצג: התרגיל (שעון, הידרדרות, HUD) עוד לא התחיל
		}
		if (finished) {
			return; // התחקיר פתוח: השעון והפצועים עוצרים
		}
		if (paused) {
			// הכול קפוא, כולל ההודעות ב-HUD (כך שתשובת AI שהגיעה בינתיים תיראה אחרי "המשך").
			// הסמן נבדק בכל פריים, למקרה שהוסתר אחרי מעבר חלון
			if (!inputManager.isCursorVisible()) {
				inputManager.setCursorVisible(true);
			}
			return;
		}

		patientRegistry.updateBreathing(tpf);
		sceneEnvironment.updatePlayerRig(tpf);
		sceneEnvironment.setHandsTreating(hud.isTreatmentActive());
		hud.update(tpf);
		// על מי מכוון המבט (תצוגה בלבד; הבחירה עצמה נשארת בלחיצה)
		String aimed = patientRegistry.pick(new com.jme3.math.Ray(cam.getLocation(), cam.getDirection()));
		hud.setAim(aimed == null ? null : patientRegistry.get(aimed));

		if (!clockPaused) {
			timeTimer += tpf;
		}
		if (timeTimer >= 1.0f) {
			timeTimer = 0;

			totalSecondsElapsed++;
			hud.updateTimer(totalSecondsElapsed);
			hud.updateTally(patientRegistry.all());

			patientRegistry.tick();
			for (Patient p : patientRegistry.all()) {
				if (p.isDead() && loggedDeaths.add(p.getId())) {
					simulationLog.death(totalSecondsElapsed, p.getId());
				}
			}

			if (currentViewedPatient != null) {
				hud.showPatient(currentViewedPatient);
			}
		}
	}

	/**
	 * נבנה ומוצג על ה-thread של Swing: אם נבנה על ה-thread של jME הוא לא מקבל פוקוס
	 * פנימי ו-Esc לא סוגר אותו. לחיצה נוספת על I מביאה לחזית את החלון הפתוח.
	 */
	void openInventoryWindow() {
		MedicalInventory inv = inventory;
		SwingUtilities.invokeLater(() -> {
			if (invWindow != null && invWindow.isDisplayable()) {
				invWindow.toFront();
				invWindow.requestFocus();
				return;
			}
			InventoryWindow w = new InventoryWindow(inv);
			w.setLocationRelativeTo(null);
			w.setVisible(true);
			w.toFront();
			w.requestFocus();
			invWindow = w;
		});
	}

	/** סוגר את חלון התיק אם פתוח (חזרה לתפריט). */
	private void closeInventoryWindow() {
		SwingUtilities.invokeLater(() -> {
			if (invWindow != null) {
				invWindow.dispose();
				invWindow = null;
			}
		});
	}

	/**
	 * סגירת חלון המשחק: גם חלונות Swing שנשארו פתוחים (תיק, טיפול, תחקיר) נסגרים,
	 * אחרת הם משאירים את התהליך חי ברקע.
	 */
	@Override
	public void destroy() {
		SwingUtilities.invokeLater(() -> {
			for (java.awt.Window w : java.awt.Window.getWindows()) {
				w.dispose();
			}
		});
		super.destroy();
	}

	/** עוצר/ממשיך את שעון התרגיל (והידרדרות הפצועים, שנגזרת ממנו). נקרא על התהליך של המנוע. */
	void setClockPaused(boolean paused) {
		clockPaused = paused;
	}

	boolean isClockPaused() {
		return clockPaused;
	}

	boolean isPaused() {
		return paused;
	}

	/** Esc בתרגיל רץ: עוצר הכול, משחרר את העכבר ומציג את תפריט ההשהיה. */
	void openPauseMenu() {
		if (paused || finished || patientRegistry == null || isDeploying() || deployScreenUp()) {
			return;
		}
		if (pauseMenu == null) {
			pauseMenu = new game.ui.PauseMenu(assetManager, guiNode, inputManager, settings.getWidth(),
					settings.getHeight(), new game.ui.PauseMenu.Actions() {
						@Override
						public void resume() {
							resumeExercise();
						}

						@Override
						public void endExercise() {
							endSimulation();
						}

						@Override
						public void mainMenu() {
							backToMenu();
						}

						@Override
						public void quit() {
							stop();
						}
					});
		}
		paused = true;
		flyCam.setEnabled(false);
		inputManager.setCursorVisible(true);
		pauseMenu.open();
	}

	private void resumeExercise() {
		if (!paused) {
			return;
		}
		closePauseMenu();
		inputManager.setCursorVisible(false);
		flyCam.setEnabled(true);
	}

	/** סוגר את התפריט ומבטל את ההשהיה, בלי להחזיר את השליטה למצלמה. */
	private void closePauseMenu() {
		paused = false;
		if (pauseMenu != null) {
			pauseMenu.close();
		}
	}

	void logTriage(String patientId, int priority) {
		simulationLog.triage(totalSecondsElapsed, patientId, priority);
	}

	void setCurrentViewedPatient(Patient patient) {
		currentViewedPatient = patient;
	}

	void showPatientStatus(Patient patient) {
		hud.showPatient(patient);
	}

	void clearPatientDisplay() {
		hud.showPatient(null);
	}

	void sendTreatmentToAI(String patientId, String treatment) {
		Patient currentPatient = patientRegistry.get(patientId);
		int run = runId;
		hud.startTreatmentProgress();

		AiTreatmentService.processTreatment(currentPatient, treatment, inventory,
				(durationSeconds) -> enqueue(() -> {
					if (run == runId) { // אחרי חזרה לתפריט אין HUD
						hud.setTreatmentTargetDuration(durationSeconds);
					}
				}),
				(outcome) -> {
					// החלק הזה מתבצע רק אחרי שה-AI ענה, וחייב לרוץ על התהליך של המנוע הגרפי
					enqueue(() -> {
						if (run != runId) {
							return; // התשובה הגיעה אחרי "תרגיל חדש" - שייכת לתרגיל שכבר נמחק
						}
						hud.hideTreatmentProgress();
						currentPatient.applyAiOutcome(outcome);
						Integer left = "none".equals(outcome.itemUsed()) ? null
								: inventory.getAllItems().get(outcome.itemUsed());
						hud.showTreatmentResult(currentPatient, outcome, left == null ? -1 : left);

						if (outcome.evacuated()) {
							patientRegistry.evacuate(patientId);
						}

						// אם הפצוע שאנחנו מסתכלים עליו הוא אותו אחד שקיבל טיפול, נרענן את המסך
						if (currentViewedPatient != null && currentViewedPatient.getId().equals(patientId)) {
							hud.showPatient(currentPatient);
						}

						// תיעוד הפעולה לטובת התחקיר
						simulationLog.treatment(totalSecondsElapsed, patientId, treatment, outcome);

						// אם כל הפצועים מפונים/מתים - אין יותר מה לעשות בזירה, מסיימים אוטומטית
						if (patientRegistry.allResolved()) {
							endSimulation();
						}
					});
				});
	}

	void endSimulation() {
		if (finished) {
			return; // כבר הסתיים (למשל F אחרי שכולם פונו)
		}
		finished = true;
		closePauseMenu(); // תשובת AI בזמן השהיה יכולה לסיים את התרגיל
		String simData = simulationLog.buildDebriefInput(patientRegistry.all());

		List<DebriefInfo.CasualtyResult> casualties = new ArrayList<>();
		for (Patient p : patientRegistry.all()) {
			casualties.add(new DebriefInfo.CasualtyResult(p.getId(), p.isTriageLocked() ? p.getTriagePriority() : 0,
					p.isEvacuated(), p.isDead()));
		}
		casualties.sort(java.util.Comparator.comparingInt(c -> PatientRegistry.natoNames().indexOf(c.id())));
		DebriefInfo info = new DebriefInfo(exercisePatients, exerciseArena, totalSecondsElapsed, casualties,
				List.copyOf(simulationLog.events()));

		// הזירה נשארת פתוחה וקפואה מאחורי התחקיר: בלי קלט משחק, עם סמן חופשי
		removeGameInput();
		flyCam.setEnabled(false);
		inputManager.setCursorVisible(true);

		// "תרגיל חדש" וגם סגירת החלון מחזירים לתפריט - פעם אחת בלבד
		java.util.concurrent.atomic.AtomicBoolean back = new java.util.concurrent.atomic.AtomicBoolean();
		Runnable toMenu = () -> {
			if (back.compareAndSet(false, true)) {
				backToMenu();
			}
		};
		DebriefWindow debriefWindow = new DebriefWindow(info, toMenu);
		debriefWindow.addWindowListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowClosed(java.awt.event.WindowEvent e) {
				toMenu.run();
			}
		});
		debriefWindow.setLocationRelativeTo(null);
		debriefWindow.setVisible(true);
		runDebrief(debriefWindow, simData, simulationLog.size(), scenario == null ? 0 : scenario.modules().size());
	}

	private void removeGameInput() {
		if (inputController == null) {
			return;
		}
		for (String m : new String[] { "Interact", "Treat", "OpenInventory", "EndSim", "Pause" }) {
			if (inputManager.hasMapping(m)) {
				inputManager.deleteMapping(m);
			}
		}
		inputManager.removeListener(inputController);
		inputController = null;
	}

	/**
	 * B7: "תרגיל חדש" - מוחק את הזירה, הפצועים, ה-HUD והקלט, מאפס את המלאי, היומן,
	 * השעון ומעקב המוות, ומציג תפריט ראשי חדש. בטוח לקריאה מכל תהליך (גם מחלון
	 * התחקיר ב-Swing): העבודה עצמה רצה על התהליך של המנוע.
	 */
	public void backToMenu() {
		enqueue(this::resetToMenu);
	}

	private static Set<com.jme3.light.Light> lightsOf(com.jme3.scene.Node node) {
		Set<com.jme3.light.Light> out = new HashSet<>();
		node.getLocalLightList().forEach(out::add);
		return out;
	}

	private void resetToMenu() {
		runId++;
		pendingBuild = null;
		if (deployScreen != null) {
			deployScreen.hide(); // אם החזרה קרתה באמצע הבנייה
		}
		closeInventoryWindow();
		closePauseMenu();
		removeGameInput();
		finished = false;
		clockPaused = false;
		if (beforeArena != null) {
			for (com.jme3.scene.Spatial sp : new ArrayList<>(rootNode.getChildren())) {
				if (!beforeArena.root().contains(sp)) {
					sp.removeFromParent();
				}
			}
			for (com.jme3.scene.Spatial sp : new ArrayList<>(guiNode.getChildren())) {
				if (!beforeArena.gui().contains(sp)) {
					sp.removeFromParent();
				}
			}
			for (com.jme3.light.Light l : rootNode.getLocalLightList().clone()) {
				if (!beforeArena.lights().contains(l)) {
					rootNode.removeLight(l);
				}
			}
			for (com.jme3.post.SceneProcessor sp : new ArrayList<>(viewPort.getProcessors())) {
				if (!beforeArena.processors().contains(sp)) {
					viewPort.removeProcessor(sp);
				}
			}
			viewPort.setBackgroundColor(beforeArena.background());
			rootNode.setShadowMode(beforeArena.shadowMode());
			beforeArena = null;
		}
		patientRegistry = null;
		hud = null;
		currentViewedPatient = null;
		scenario = null;
		inventory = new MedicalInventory();
		simulationLog = new SimulationLog();
		loggedDeaths.clear();
		totalSecondsElapsed = 0;
		timeTimer = 0;

		cam.setLocation(new com.jme3.math.Vector3f(0, 2f, 0));
		cam.lookAt(new com.jme3.math.Vector3f(0, 0, 6f), com.jme3.math.Vector3f.UNIT_Y);
		flyCam.setEnabled(false);
		GuiGlobals.getInstance().setCursorEventsEnabled(true);
		inputManager.setCursorVisible(true);

		showMainMenu();
	}

	/** תפריט ראשי חדש; "התחל" מכין את מסך הטעינה ומתחיל לבנות. */
	private void showMainMenu() {
		if (deployScreen == null) {
			deployScreen = new game.ui.DeployScreen(assetManager, guiNode, inputManager, settings.getWidth(),
					settings.getHeight());
			setDeployProgress(deployScreen::onStage);
			deployScreen.setOnFinished(this::beginExercise);
		}
		mainMenuScreen = new MainMenuScreen(assetManager, guiNode, inputManager, settings.getWidth(),
				settings.getHeight(), aiEnabled, (n, arena) -> {
					deployScreen.prepare(n, arena);
					startSimulation(n, arena);
				});
		mainMenuScreen.show();
	}

	/** קריאת תחקיר אחת; גם "נסה שוב" מגיע לכאן (אחרי שהמשחק כבר נסגר). */
	public static void runDebrief(DebriefWindow window, String simData, int events, int modules) {
		window.showLoading();
		window.progress(events, modules);
		AiTreatmentService.generateDebrief(simData, i18n.I18n.lang(), new AiTreatmentService.AiDebriefCallback() {
			@Override
			public void onReport(String report) {
				window.showReport(report);
			}

			@Override
			public void onError(String message) {
				window.showError(message, simData, () -> runDebrief(window, simData, events, modules));
			}

			@Override
			public void onError(network.AiError error, String message) {
				window.showError(error, simData, () -> runDebrief(window, simData, events, modules));
			}
		});
	}
}
