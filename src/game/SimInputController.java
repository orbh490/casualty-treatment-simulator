package game;

import java.util.List;

import javax.swing.SwingUtilities;

import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.input.controls.Trigger;
import com.jme3.math.Ray;
import com.jme3.renderer.Camera;

import model.Patient;
import ui.TreatmentDialog;

/** קלט השחקן: זיהוי פצוע במבט (ray-cast), פתיחת מלאי, דיווח טיפול, וסיום. */
public class SimInputController implements ActionListener {

	private static final String INTERACT = "Interact", TREAT = "Treat", INVENTORY = "OpenInventory", END = "EndSim",
			PAUSE = "Pause";

	private final InputManager inputManager;
	private final Camera cam;
	private final PatientRegistry patientRegistry;
	private final MedicalSim3D sim;
	private boolean dialogOpen = false;

	public SimInputController(InputManager inputManager, Camera cam, PatientRegistry patientRegistry,
			MedicalSim3D sim) {
		this.inputManager = inputManager;
		this.cam = cam;
		this.patientRegistry = patientRegistry;
		this.sim = sim;
	}

	public void registerMappings() {
		map(INTERACT, new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
		map(TREAT, new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
		map(INVENTORY, new KeyTrigger(KeyInput.KEY_I));
		map(END, new KeyTrigger(KeyInput.KEY_F));
		map(PAUSE, new KeyTrigger(KeyInput.KEY_ESCAPE));
	}

	private void map(String name, Trigger trigger) {
		inputManager.addMapping(name, trigger);
		inputManager.addListener(this, name);
	}

	/** בטוח גם אם המקשים עוד לא נרשמו (חזרה לתפריט באמצע הבנייה). */
	public void removeMappings() {
		for (String name : List.of(INTERACT, TREAT, INVENTORY, END, PAUSE)) {
			if (inputManager.hasMapping(name)) {
				inputManager.deleteMapping(name);
			}
		}
		inputManager.removeListener(this);
	}

	@Override
	public void onAction(String name, boolean isPressed, float tpf) {
		if (!isPressed || sim.isPaused()) {
			return; // תפריט ההשהיה מטפל בקלט (כולל Esc) בעצמו
		}
		switch (name) {
		case PAUSE -> {
			if (!dialogOpen) {
				sim.openPauseMenu();
			}
		}
		case INVENTORY -> sim.openInventoryWindow();
		case END -> sim.endSimulation();
		case INTERACT, TREAT -> selectPatient(name.equals(TREAT));
		default -> {
		}
		}
	}

	/** הפצוע שבמבט: הצגת מדדים, או פתיחת מסך הטיפול. */
	private void selectPatient(boolean treat) {
		String patientId = patientRegistry.pick(new Ray(cam.getLocation(), cam.getDirection()));
		if (patientId == null) {
			sim.clearPatientDisplay();
			return;
		}
		Patient patient = patientRegistry.get(patientId);
		sim.setCurrentViewedPatient(patient);
		if (!treat) {
			sim.showPatientStatus(patient);
		} else if (!dialogOpen) {
			openTreatmentDialog(patient);
		}
	}

	/**
	 * הדיאלוג רץ ב-thread של Swing ולא חוסם את המשחק: אם היה נפתח מתוך ה-thread של jME,
	 * המשחק היה מפסיק לצייר עד הסגירה - ואם הדיאלוג נפתח מאחורי החלון, זה נראה כמו
	 * קיפאון מוחלט. התוצאה חוזרת ל-thread של המשחק דרך enqueue.
	 */
	private void openTreatmentDialog(Patient patient) {
		dialogOpen = true;
		sim.setClockPaused(true); // השעון וההידרדרות עוצרים כל עוד מסך הטיפול פתוח
		SwingUtilities.invokeLater(() -> {
			TreatmentDialog dialog = new TreatmentDialog(patient);
			dialog.setAlwaysOnTop(true);
			boolean confirmed = dialog.showDialog();
			int triage = dialog.getSelectedTriage();
			String treatment = dialog.getTreatmentText();
			dialog.dispose();
			sim.enqueue(() -> {
				dialogOpen = false;
				sim.setClockPaused(false);
				if (confirmed) {
					report(patient, triage, treatment);
				}
			});
		});
	}

	/** מה שהחובש דיווח: סיווג (0 אם לא בחר) וטיפול (אולי ריק). */
	private void report(Patient patient, int triage, String treatment) {
		if (triage != 0) {
			patient.setManualTriage(triage);
			sim.logTriage(patient.getId(), triage);
		}
		sim.showPatientStatus(patient);
		if (!treatment.isEmpty()) {
			sim.sendTreatmentToAI(patient.getId(), treatment);
		}
	}
}
