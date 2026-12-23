package game;

import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import com.jme3.app.SimpleApplication;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.system.AppSettings;

import game.ui.DeployScreen;
import game.ui.PauseMenu;
import i18n.I18n;
import i18n.Settings;
import knowledge.KnowledgePack;
import model.AiTreatmentOutcome;
import model.MedicalInventory;
import model.Patient;
import network.AiError;
import network.AiTreatmentService;
import ui.DebriefInfo;
import ui.DebriefWindow;
import ui.InventoryWindow;
import ui.StartupWindow;

/**
 * נקודת הכניסה והמחבר בין הרכיבים. מחזיק את מהלך התרגיל: תפריט, בניית הזירה מאחורי
 * מסך הטעינה, תרגיל רץ (עם השהיה), תחקיר, וחזרה לתפריט. הרכיבים עצמם:
 * SceneEnvironment (סצנה), PatientRegistry (פצועים), SimHud (תצוגה),
 * SimInputController (קלט) ו-SimulationLog (יומן).
 *
 * הכול רץ על ה-thread של המנוע, מלבד חלונות Swing ותשובות ה-AI שחוזרות דרך enqueue.
 */
public class MedicalSim3D extends SimpleApplication {

	/** האם ה-AI זמין, לפי מסך הפתיחה. */
	private boolean aiEnabled = true;
	/** חבילת הידע שנטענה במסך הפתיחה (ריקה אם אין). */
	private KnowledgePack knowledgePack = KnowledgePack.empty("not loaded");

	private SceneEnvironment sceneEnvironment;
	private DeployScreen deployScreen;
	private MainMenuScreen mainMenuScreen;
	private PauseMenu pauseMenu;
	/** חלון התיק הפתוח, אם יש. נגיש רק מה-thread של Swing. */
	private InventoryWindow invWindow;

	// ---------------------------------------------------------------- התרגיל הנוכחי (מתאפס ב-resetToMenu)

	/** מספר התרגיל. תשובת AI שמגיעה אחרי "תרגיל חדש" שייכת לתרגיל קודם ונזרקת. */
	private int runId;
	private int exercisePatients;
	private Arena.Preset exerciseArena;
	private KnowledgePack.Scenario scenario;
	/** הסצנה לפני בניית הזירה; כל מה שנוסף מאז נמחק בחזרה לתפריט. */
	private SceneSnapshot beforeArena;
	/** שלבי הבנייה שנשארו; כל פריים מריץ אחד. null כשלא בונים. */
	private ArrayDeque<Runnable> pendingBuild;

	private PatientRegistry patientRegistry;
	private SimHud hud;
	private SimInputController inputController;
	private MedicalInventory inventory = new MedicalInventory();
	private SimulationLog simulationLog = new SimulationLog();
	private final Set<String> loggedDeaths = new HashSet<>();
	private Patient currentViewedPatient;

	private int totalSecondsElapsed;
	private float timeTimer;
	/** מסך הטיפול פתוח: שעון התרגיל וההידרדרות של הפצועים עוצרים. */
	private boolean clockPaused;
	/** תפריט ההשהיה (Esc) פתוח. נפרד מ-clockPaused, שמסך הטיפול מדליק ומכבה. */
	private boolean paused;
	/** התרגיל הסתיים: הזירה קפואה מאחורי חלון התחקיר עד "תרגיל חדש". */
	private boolean finished;

	public static void main(String[] args) {
		// מסך פתיחה: טוען ובודק את חבילת הידע ואת החיבור ל-Gemini לפני שחלון המשחק עולה
		StartupWindow.Result startup = StartupWindow.run();
		AiTreatmentService.setAiEnabled(startup.aiEnabled());
		// שפת תשובות ה-AI לפי הבחירה השמורה (התפריט מעדכן אותה כשמחליפים שפה)
		AiTreatmentService.setLanguage(Settings.language());

		MedicalSim3D app = new MedicalSim3D();
		app.knowledgePack = startup.pack();
		app.aiEnabled = startup.aiEnabled();

		AppSettings settings = new AppSettings(true);
		settings.setAudioRenderer(null); // אין צלילים, ומערכת השמע יכולה להקריס את העלייה
		settings.setResolution(1280, 720);
		app.setSettings(settings);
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

		// חייב לרוץ ראשון - רושם את תיקיית הנכסים (Models/) שממנה הכול נטען
		sceneEnvironment = new SceneEnvironment(assetManager, rootNode, cam, renderManager, viewPort, flyCam,
				inputManager);
		sceneEnvironment.init();

		setDisplayFps(false);
		setDisplayStatView(false);

		deployScreen = new DeployScreen(assetManager, guiNode, inputManager, settings.getWidth(),
				settings.getHeight());
		deployScreen.setOnFinished(this::beginExercise);

		freeMouse();
		showMainMenu();
	}

	// ---------------------------------------------------------------- תפריט ובנייה

	/** מחוץ לתרגיל רץ: הסמן חופשי ללחיצות, והמצלמה לא זזה איתו. */
	private void freeMouse() {
		flyCam.setEnabled(false);
		inputManager.setCursorVisible(true);
	}

	/** תפריט ראשי חדש; "התחל" מכין את מסך הטעינה ומתחיל לבנות. */
	private void showMainMenu() {
		mainMenuScreen = new MainMenuScreen(assetManager, guiNode, inputManager, settings.getWidth(),
				settings.getHeight(), aiEnabled, (n, arena) -> {
					deployScreen.prepare(n, arena);
					startSimulation(n, arena);
				});
		mainMenuScreen.show();
	}

	/**
	 * הבנייה מתפצלת לשלבים, אחד בכל פריים, כדי שמסך הטעינה יתעדכן בינתיים.
	 */
	private void startSimulation(int patientCount, Arena.Preset arena) {
		mainMenuScreen.hide();
		exercisePatients = patientCount;
		exerciseArena = arena;
		finished = false;
		beforeArena = new SceneSnapshot(rootNode, guiNode, viewPort);
		pendingBuild = new ArrayDeque<>();
		step(DeployStage.ARENA, () -> sceneEnvironment.buildArena(arena));
		step(DeployStage.CASUALTIES, () -> {
			PatientRegistry registry = new PatientRegistry(assetManager, rootNode);
			registry.spawnRandomPatients(patientCount);
			patientRegistry = registry;
		});
		step(DeployStage.KNOWLEDGE, this::applyKnowledgeForScenario);
		step(DeployStage.ATMOSPHERE, sceneEnvironment::applyAtmosphere);
		step(DeployStage.HUD, () -> {
			hud = new SimHud(assetManager, guiNode, settings.getWidth(), settings.getHeight());
			hud.init();
		});
		// הקלט נבנה כאן אבל נרשם רק ב-beginExercise, כשמסך הטעינה נעלם
		step(DeployStage.CONTROLS,
				() -> inputController = new SimInputController(inputManager, cam, patientRegistry, this));
		// הפריים הנוכחי רק מציג את מסך הטעינה עם השלב הראשון; הבנייה מתחילה בפריים הבא.
		// כל שלב מכריז על השלב שאחריו בסופו, כך שהפריים שמצויר ביניהם כבר מראה אותו.
		deployScreen.onStage(DeployStage.ARENA);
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
		inputManager.setCursorVisible(false);
		inputController.registerMappings();
	}

	private void step(DeployStage stage, Runnable work) {
		DeployStage next = DeployStage.values()[stage.ordinal() + 1];
		pendingBuild.add(() -> {
			work.run();
			deployScreen.onStage(next);
		});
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

	// ---------------------------------------------------------------- כל פריים

	@Override
	public void simpleUpdate(float tpf) {
		if (pendingBuild != null) {
			buildNextStage();
		} else if (patientRegistry == null) {
			mainMenuScreen.update(tpf);
		} else if (paused) {
			// הכול קפוא, כולל ההודעות ב-HUD (כך שתשובת AI שהגיעה בינתיים תיראה אחרי "המשך").
			// הסמן נבדק בכל פריים, למקרה שהוסתר אחרי מעבר חלון
			if (!inputManager.isCursorVisible()) {
				inputManager.setCursorVisible(true);
			}
		} else if (!deployScreen.isShowing() && !finished) {
			updateExercise(tpf);
		}
	}

	private void buildNextStage() {
		pendingBuild.remove().run();
		if (pendingBuild != null && pendingBuild.isEmpty()) {
			pendingBuild = null;
		}
	}

	private void updateExercise(float tpf) {
		patientRegistry.updateBreathing(tpf);
		sceneEnvironment.updatePlayerRig(tpf);
		sceneEnvironment.setHandsTreating(hud.isTreatmentActive());
		hud.update(tpf);
		// על מי מכוון המבט (תצוגה בלבד; הבחירה עצמה נשארת בלחיצה)
		String aimed = patientRegistry.pick(new Ray(cam.getLocation(), cam.getDirection()));
		hud.setAim(aimed == null ? null : patientRegistry.get(aimed));

		if (!clockPaused) {
			timeTimer += tpf;
		}
		if (timeTimer >= 1.0f) {
			timeTimer = 0;
			tickSecond();
		}
	}

	private void tickSecond() {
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

	// ---------------------------------------------------------------- חלונות והשהיה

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
			for (Window w : Window.getWindows()) {
				w.dispose();
			}
		});
		super.destroy();
	}

	/** עוצר/ממשיך את שעון התרגיל (והידרדרות הפצועים, שנגזרת ממנו). נקרא על התהליך של המנוע. */
	void setClockPaused(boolean paused) {
		clockPaused = paused;
	}

	boolean isPaused() {
		return paused;
	}

	/** Esc בתרגיל רץ: עוצר הכול, משחרר את העכבר ומציג את תפריט ההשהיה. */
	void openPauseMenu() {
		if (paused || finished || patientRegistry == null || pendingBuild != null || deployScreen.isShowing()) {
			return;
		}
		if (pauseMenu == null) {
			pauseMenu = newPauseMenu();
		}
		paused = true;
		freeMouse();
		pauseMenu.open();
	}

	private PauseMenu newPauseMenu() {
		PauseMenu.Actions actions = new PauseMenu.Actions() {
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
		};
		return new PauseMenu(assetManager, guiNode, inputManager, settings.getWidth(), settings.getHeight(), actions);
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

	// ---------------------------------------------------------------- טיפול ותחקיר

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

	/** שולח את הטיפול לשיפוט. התשובות חוזרות לתהליך של המנוע, ונזרקות אם התרגיל כבר התחלף. */
	void sendTreatmentToAI(String patientId, String treatment) {
		Patient patient = patientRegistry.get(patientId);
		int run = runId;
		hud.startTreatmentProgress();
		AiTreatmentService.processTreatment(patient, treatment, inventory, seconds -> enqueue(() -> {
			if (run == runId) {
				hud.setTreatmentTargetDuration(seconds);
			}
		}), outcome -> enqueue(() -> {
			if (run == runId) {
				applyOutcome(patient, treatment, outcome);
			}
		}));
	}

	private void applyOutcome(Patient patient, String treatment, AiTreatmentOutcome outcome) {
		hud.hideTreatmentProgress();
		patient.applyAiOutcome(outcome);
		hud.showTreatmentResult(patient, outcome, inventory.getAllItems().getOrDefault(outcome.itemUsed(), -1));
		if (outcome.evacuated()) {
			patientRegistry.evacuate(patient.getId());
		}
		if (patient == currentViewedPatient) {
			hud.showPatient(patient);
		}
		simulationLog.treatment(totalSecondsElapsed, patient.getId(), treatment, outcome);
		if (patientRegistry.allResolved()) {
			endSimulation(); // כולם פונו או מתו, אין יותר מה לעשות בזירה
		}
	}

	void endSimulation() {
		if (finished) {
			return; // כבר הסתיים (למשל F אחרי שכולם פונו)
		}
		finished = true;
		closePauseMenu(); // תשובת AI בזמן השהיה יכולה לסיים את התרגיל
		String simData = simulationLog.buildDebriefInput(patientRegistry.all());
		DebriefInfo info = new DebriefInfo(exercisePatients, exerciseArena, totalSecondsElapsed, casualtyResults(),
				List.copyOf(simulationLog.events()));

		// הזירה נשארת פתוחה וקפואה מאחורי התחקיר
		removeGameInput();
		freeMouse();

		// "תרגיל חדש" וגם סגירת החלון מחזירים לתפריט - פעם אחת בלבד
		AtomicBoolean back = new AtomicBoolean();
		Runnable toMenu = () -> {
			if (back.compareAndSet(false, true)) {
				backToMenu();
			}
		};
		DebriefWindow debriefWindow = new DebriefWindow(info, toMenu);
		debriefWindow.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				toMenu.run();
			}
		});
		debriefWindow.setLocationRelativeTo(null);
		debriefWindow.setVisible(true);
		runDebrief(debriefWindow, simData, simulationLog.size(), scenario == null ? 0 : scenario.modules().size());
	}

	private List<DebriefInfo.CasualtyResult> casualtyResults() {
		List<DebriefInfo.CasualtyResult> results = new ArrayList<>();
		for (Patient p : patientRegistry.all()) {
			results.add(new DebriefInfo.CasualtyResult(p.getId(), p.isTriageLocked() ? p.getTriagePriority() : 0,
					p.isEvacuated(), p.isDead()));
		}
		results.sort(Comparator.comparingInt(c -> PatientRegistry.natoNames().indexOf(c.id())));
		return results;
	}

	private void removeGameInput() {
		if (inputController != null) {
			inputController.removeMappings();
			inputController = null;
		}
	}

	/**
	 * "תרגיל חדש" - מוחק את הזירה, הפצועים, ה-HUD והקלט, מאפס את המלאי, היומן,
	 * השעון ומעקב המוות, ומציג תפריט ראשי חדש. בטוח לקריאה מכל תהליך (גם מחלון
	 * התחקיר ב-Swing): העבודה עצמה רצה על התהליך של המנוע.
	 */
	public void backToMenu() {
		enqueue(this::resetToMenu);
	}

	private void resetToMenu() {
		runId++;
		pendingBuild = null;
		deployScreen.hide(); // אם החזרה קרתה באמצע הבנייה
		closeInventoryWindow();
		closePauseMenu();
		removeGameInput();
		finished = false;
		clockPaused = false;
		if (beforeArena != null) {
			beforeArena.restore();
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

		cam.setLocation(new Vector3f(0, 2f, 0));
		cam.lookAt(new Vector3f(0, 0, 6f), Vector3f.UNIT_Y);
		freeMouse();

		showMainMenu();
	}

	/** קריאת תחקיר אחת; גם "נסה שוב" מגיע לכאן (גם אחרי שהמשחק נסגר). */
	private static void runDebrief(DebriefWindow window, String simData, int events, int modules) {
		window.showLoading();
		window.progress(events, modules);
		AiTreatmentService.generateDebrief(simData, I18n.lang(), new AiTreatmentService.AiDebriefCallback() {
			@Override
			public void onReport(String report) {
				window.showReport(report);
			}

			@Override
			public void onError(AiError error) {
				window.showError(error, simData, () -> runDebrief(window, simData, events, modules));
			}
		});
	}
}
