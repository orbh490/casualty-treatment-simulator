package game;

import com.jme3.collision.CollisionResult;
import com.jme3.collision.CollisionResults;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.math.Ray;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

import model.Patient;
import javax.swing.SwingUtilities;

import ui.TreatmentDialog;

/** קלט השחקן: זיהוי פצוע במבט (ray-cast), פתיחת מלאי, דיווח טיפול, וסיום. */
public class SimInputController implements ActionListener {

	private final InputManager inputManager;
	private final Camera cam;
	private final Node rootNode;
	private final PatientRegistry patientRegistry;
	private final MedicalSim3D sim;
	private boolean dialogOpen = false;

	public SimInputController(InputManager inputManager, Camera cam, Node rootNode, PatientRegistry patientRegistry,
			MedicalSim3D sim) {
		this.inputManager = inputManager;
		this.cam = cam;
		this.rootNode = rootNode;
		this.patientRegistry = patientRegistry;
		this.sim = sim;
	}

	public void registerMappings() {
		inputManager.addMapping("Interact", new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
		inputManager.addMapping("Treat", new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
		inputManager.addListener(this, "Interact", "Treat");

		inputManager.addMapping("OpenInventory", new KeyTrigger(KeyInput.KEY_I));
		inputManager.addListener(this, "OpenInventory");

		inputManager.addMapping("EndSim", new KeyTrigger(KeyInput.KEY_F));
		inputManager.addListener(this, "EndSim");
	}

	@Override
	public void onAction(String name, boolean isPressed, float tpf) {
		if (!isPressed) {
			return;
		}

		if (name.equals("OpenInventory")) {
			sim.openInventoryWindow();
			return;
		}

		if (name.equals("EndSim")) {
			sim.endSimulation();
			return;
		}

		Ray ray = new Ray(cam.getLocation(), cam.getDirection());
		CollisionResults results = new CollisionResults();
		rootNode.collideWith(ray, results);

		if (results.size() == 0) {
			return;
		}

		CollisionResult closest = results.getClosestCollision();
		Spatial hitSpatial = closest.getGeometry();
		String patientId = patientRegistry.resolvePatientId(hitSpatial);

		if (patientId == null || !patientRegistry.contains(patientId)) {
			sim.clearPatientDisplay();
			return;
		}

		Patient patient = patientRegistry.get(patientId);
		sim.setCurrentViewedPatient(patient);

		if (name.equals("Interact")) {
			sim.showPatientStatus(patient);
		} else if (name.equals("Treat")) {
			if (dialogOpen) {
				return; // כבר פתוח דיאלוג טיפול
			}
			dialogOpen = true;
			// הדיאלוג רץ ב-thread של Swing ולא חוסם את המשחק: אם היה נפתח מתוך ה-thread של
			// jME, המשחק היה מפסיק לצייר עד הסגירה - ואם הדיאלוג נפתח מאחורי החלון, זה
			// נראה כמו קיפאון מוחלט. התוצאה חוזרת ל-thread של המשחק דרך enqueue.
			SwingUtilities.invokeLater(() -> {
				TreatmentDialog dialog = new TreatmentDialog(patient);
				dialog.setAlwaysOnTop(true);
				boolean confirmed = dialog.showDialog();
				int triage = dialog.getSelectedTriage();
				String treatment = dialog.getTreatmentText();
				dialog.dispose();
				sim.enqueue(() -> {
					dialogOpen = false;
					if (!confirmed) {
						return;
					}
					if (triage != 0) {
						patient.setManualTriage(triage);
					}
					sim.showPatientStatus(patient);
					if (!treatment.isEmpty()) {
						System.out.println("נשלח למערכת בינה מלאכותית: " + treatment);
						sim.sendTreatmentToAI(patientId, treatment);
					}
				});
			});
		}
	}
}
