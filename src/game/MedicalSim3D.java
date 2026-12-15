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
import ui.DebriefWindow;
import ui.LoadingPanel;
import ui.StartupWindow;
import ui.InventoryWindow;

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
	private final MedicalInventory inventory = new MedicalInventory();
	private final SimulationLog simulationLog = new SimulationLog();

	private Patient currentViewedPatient;

	/** חבילת הידע שנטענה במסך הפתיחה (ריקה אם אין). בשימוש בקריאות ה-AI. */
	private KnowledgePack knowledgePack = KnowledgePack.empty("not loaded");
	private KnowledgePack.Scenario scenario;
	private final Set<String> loggedDeaths = new HashSet<>();

	public static void main(String[] args) {
		// מסך פתיחה: טוען ובודק את חבילת הידע ואת החיבור ל-Gemini לפני שחלון המשחק עולה
		StartupWindow.Result startup = StartupWindow.run();
		AiTreatmentService.setAiEnabled(startup.aiEnabled());

		MedicalSim3D app = new MedicalSim3D();
		app.knowledgePack = startup.pack();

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
		mainMenuScreen = new MainMenuScreen(assetManager, guiNode, settings.getWidth(), settings.getHeight(),
				this::startSimulation);
		mainMenuScreen.show();
	}

	/** נקרא בלחיצה על "התחל סימולציה" - בונה את הסימולציה בפועל עם מספר הפצועים שנבחר. */
	private void startSimulation(int patientCount, Arena.Preset arena) {
		mainMenuScreen.hide();
		sceneEnvironment.buildArena(arena);
		flyCam.setEnabled(true);

		// ה-HUD כאן הוא תצוגה בלבד (בלי כפתורים לחיצים) - מכבים את ניהול העכבר של
		// Lemur כדי שהוא לא ידרוס בכל frame את נעילת הסמן למבט FPS
		GuiGlobals.getInstance().setCursorEventsEnabled(false);
		inputManager.setCursorVisible(false);

		patientRegistry = new PatientRegistry(assetManager, rootNode);
		patientRegistry.spawnRandomPatients(patientCount);
		applyKnowledgeForScenario();
		sceneEnvironment.applyAtmosphere();

		hud = new SimHud(assetManager, guiNode, guiFont, settings.getWidth(), settings.getHeight());
		hud.init();

		SimInputController inputController = new SimInputController(inputManager, cam, rootNode, patientRegistry,
				this);
		inputController.registerMappings();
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
		if (patientRegistry == null) {
			// עדיין במסך הבחירה - הסימולציה לא התחילה
			mainMenuScreen.update(tpf);
			return;
		}

		patientRegistry.updateBreathing(tpf);
		sceneEnvironment.updatePlayerRig(tpf);
		sceneEnvironment.setHandsTreating(hud.isTreatmentActive());
		hud.update(tpf);

		timeTimer += tpf;
		if (timeTimer >= 1.0f) {
			timeTimer = 0;

			totalSecondsElapsed++;
			hud.updateTimer(totalSecondsElapsed);

			patientRegistry.tick();
			for (Patient p : patientRegistry.all()) {
				if (p.isDead() && loggedDeaths.add(p.getId())) {
					simulationLog.death(totalSecondsElapsed, p.getId());
				}
			}

			if (currentViewedPatient != null) {
				hud.showPatientText(currentViewedPatient.getVitalsText());
				hud.showAiMessage(currentViewedPatient.getAiMessage());
			}
		}
	}

	void openInventoryWindow() {
		InventoryWindow invWindow = new InventoryWindow(inventory);
		invWindow.setLocationRelativeTo(null);
		invWindow.setVisible(true);
	}

	void logTriage(String patientId, int priority) {
		simulationLog.triage(totalSecondsElapsed, patientId, priority);
	}

	void setCurrentViewedPatient(Patient patient) {
		currentViewedPatient = patient;
	}

	void showPatientStatus(Patient patient) {
		hud.showPatientText(patient.getVitalsText());
		hud.showAiMessage(patient.getAiMessage());
	}

	void clearPatientDisplay() {
		hud.showPatientText("");
		hud.showAiMessage(null);
	}

	void sendTreatmentToAI(String patientId, String treatment) {
		Patient currentPatient = patientRegistry.get(patientId);
		hud.startTreatmentProgress();

		AiTreatmentService.processTreatment(currentPatient, treatment, inventory,
				(durationSeconds) -> enqueue(() -> hud.setTreatmentTargetDuration(durationSeconds)),
				(outcome) -> {
					// החלק הזה מתבצע רק אחרי שה-AI ענה, וחייב לרוץ על התהליך של המנוע הגרפי
					enqueue(() -> {
						hud.hideTreatmentProgress();
						currentPatient.applyAiOutcome(outcome);

						if (outcome.evacuated()) {
							patientRegistry.evacuate(patientId);
						}

						// אם הפצוע שאנחנו מסתכלים עליו הוא אותו אחד שקיבל טיפול, נרענן את המסך
						if (currentViewedPatient != null && currentViewedPatient.getId().equals(patientId)) {
							hud.showPatientText(currentPatient.getVitalsText());
							hud.showAiMessage(currentPatient.getAiMessage());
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
		String simData = simulationLog.buildDebriefInput(patientRegistry.all());

		// חלון התחקיר הגרפי, עם אנימציית ההמתנה של מסך הפתיחה
		DebriefWindow debriefWindow = new DebriefWindow();
		debriefWindow.setLocationRelativeTo(null);
		debriefWindow.setVisible(true);
		runDebrief(debriefWindow, simData, simulationLog.size(), scenario == null ? 0 : scenario.modules().size());

		// סוגרים את חלון הסימולטור כדי שלא יישאר תקוע מאחורי חלון התחקיר
		stop();
	}

	/** קריאת תחקיר אחת; גם "נסה שוב" מגיע לכאן (אחרי שהמשחק כבר נסגר). */
	public static void runDebrief(DebriefWindow window, String simData, int events, int modules) {
		window.showLoading();
		LoadingPanel steps = window.loading();
		steps.ok(0, events + " אירועים");
		steps.ok(1, modules > 0 ? modules + " מודולים" : "בלי חבילת ידע");
		steps.start(2);
		AiTreatmentService.generateDebrief(simData, new AiTreatmentService.AiDebriefCallback() {
			@Override
			public void onReport(String report) {
				window.showReport(report);
			}

			@Override
			public void onError(String message) {
				window.showError(message, simData, () -> runDebrief(window, simData, events, modules));
			}
		});
	}
}
