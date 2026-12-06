# Casualty Treatment Simulator

A 3D simulator for training combat medics to treat casualties in the field, including mass-casualty incidents (MCI). The medic moves through the scene in first person, approaches casualties, checks vital signs, assigns a triage category and reports in free text what they are doing. An AI model (Google Gemini) interprets the report, decides how the treatment affected the casualty and deducts equipment from the medic's kit. At the end of the exercise, the AI writes a professional debrief (in Hebrew).

![Casualty in the 3D scene, first-person view with the drone mini-map](docs/screenshots/casualty-scene.png)

## Screenshots

| Scenario selection | Treatment and triage report |
|---|---|
| ![Main menu](docs/screenshots/main-menu.png) | ![Treatment report dialog](docs/screenshots/treatment-report.png) |

| AI debrief at the end of the exercise |
|---|
| ![AI debrief window](docs/screenshots/ai-debrief.png) |

## How an exercise works

1. **Main menu** – choose a scenario: MCI (3 casualties), single casualty, or a custom count (1–12).
2. **The scene** – an open field, a camera at a medic's eye level, 3D hands, and a "drone" mini-map in the corner of the screen.
3. **Casualties** – each casualty gets a code name (Alpha, Bravo...), a random injury (gunshot wound to the abdomen, amputation, burns, etc.) and vital signs that match its severity. A bleeding casualty deteriorates in real time: every 5 seconds systolic blood pressure drops by 3 and heart rate rises by 4. Below 85 systolic they lose consciousness; below 50 systolic or above 160 bpm they die. The blood pool next to them grows, and the model "breathes" at the pace of its heart rate.
4. **Treatment** – the medic assigns a triage category (red/yellow/green) and describes the treatment. The text is sent to Gemini, which returns structured JSON: whether the bleeding stopped, whether the casualty is stabilized, whether they were evacuated, which item was used, and how long the treatment "takes" (shown as an on-screen progress bar).
5. **Inventory** – a medic's kit with about 25 kinds of equipment (tourniquets, bandages, IV cannulas, Actiq...). If the AI detects use of an item that is not in the kit, the treatment is not administered.
6. **End and debrief** – once every casualty has been evacuated or has died (or when F is pressed), the action log is sent to the AI, which writes a debrief: what went well, what to improve, and whether the triage and evacuation order was correct.

## Controls

| Key | Action |
|---|---|
| Mouse + W/A/S/D | Look and move |
| Left-click a casualty | Show vital signs |
| Right-click a casualty | Open the treatment and triage report dialog |
| I | Open the medic's kit |
| F | End the exercise and get the debrief |

## Code structure

```
src/
  game/      Game engine (jMonkeyEngine)
    MedicalSim3D        Entry point; wires all components together
    MainMenuScreen      Scenario selection screen
    BackgroundFlipbook  Slow zoom/pan background for the main menu
    SceneEnvironment    Ground, lighting, hands, drone camera
    PatientRegistry     Casualty spawning, triage tags, blood pools, breathing animation
    SimHud              On-screen UI: vitals, timer, AI messages, progress bar
    SimInputController  Input: look-at casualty detection, opening windows
    SimulationLog       Action log used for the debrief
  model/     Medical logic
    Patient             Vitals, deterioration, death, triage
    MedicalInventory    Contents of the medic's kit
    AiTreatmentOutcome  Structured result returned from the AI
  network/   AI communication
    GeminiClient        HTTP call to the Gemini API
    AiTreatmentService  Prompts for treatment and debrief
  ui/        Swing windows
    TreatmentDialog, InventoryWindow, DebriefWindow
test/model/PatientTest   14 JUnit tests for deterioration and triage logic
Models/                  3D models and textures (casualty, hands, menu background)
lib/                     Libraries (jME 3.9, LWJGL 3.4, Lemur, Gson)
```

## Tech stack

Java 25, jMonkeyEngine 3.9 with LWJGL 3, Lemur for in-game UI, Swing for the report windows, Gson, and the Google Gemini API (model gemini-3.5-flash-lite).

## Running

Requirements: Java 25, Windows (the native libraries in `lib/` are Windows-only), and a Gemini API key.

1. Set the `GEMINI_API_KEY` environment variable to your key.
2. Build: `.\build-jar.ps1`
3. Run from the project folder: `java -Xmx512m -jar MedicalSim3D.jar`
4. (Optional) Create a desktop shortcut: `.\make-desktop-shortcut.ps1`

You can also import the project into Eclipse (`.project` and `.classpath` are included).

The large files in `Models/` are stored with Git LFS, so run `git lfs install` before cloning.

## Notes

- Text in the 3D view is in English because the engine's font does not support Hebrew. The Swing windows and the debrief are in Hebrew.
- This is a learning tool, not a substitute for certified medical training.
- The medical protocol reference files used during development are kept out of this repository on purpose. The simulator runs without them.

## License

MIT – Or Ben Hamo
