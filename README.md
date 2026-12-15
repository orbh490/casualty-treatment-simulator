# Casualty Treatment Simulator

A 3D simulator for training combat medics to treat casualties in the field, including mass-casualty incidents (MCI). The medic moves through the scene in first person, approaches casualties, checks vital signs, assigns a triage category and reports in free text what they are doing. An AI model (Google Gemini) interprets the report, decides how the treatment affected the casualty and deducts equipment from the medic's kit. At the end of the exercise, the AI writes a professional debrief (in Hebrew).

![Casualties in the day arena, first-person view with the medic's gloved hands](docs/screenshots/casualty-scene.png)

## Screenshots

| Main menu: scenario and arena | Bleeding casualty with a spreading blood pool |
|---|---|
| ![Main menu](docs/screenshots/main-menu.png) | ![Blood pool](docs/screenshots/blood-pool.png) |

| Dusk arena | Night arena: red headlamp only |
|---|---|
| ![Dusk arena](docs/screenshots/arena-dusk.png) | ![Night arena](docs/screenshots/arena-night.png) |

| Treatment and triage report | AI debrief at the end of the exercise |
|---|---|
| ![Treatment report dialog](docs/screenshots/treatment-report.png) | ![AI debrief window](docs/screenshots/ai-debrief.png) |

## How an exercise works

1. **Main menu** – choose a scenario (MCI with 3 casualties, single casualty, or a custom count of 1–12) and an arena (day, dusk or night). The menu background previews the selected arena, and Start is enabled only after a scenario is chosen.
2. **The arena** – an open desert generated entirely in code: procedural sky, textured ground, rocks and hills on the horizon, sun shadows and distance fog. Each arena has its own lighting:
   - **Day** – midday sun over open desert.
   - **Dusk** – low orange sun and long shadows.
   - **Night** – near-total darkness. The only light is a short-range red headlamp worn by the medic, so casualties are visible only up close.
3. **The medic** – first-person camera at eye level with rigged 3D hands in medical gloves that reach toward the casualty during treatment.
4. **Casualties** – a rigged, animated soldier model (breathing, pain, death). Each casualty gets a code name (Alpha, Bravo...), a random injury (gunshot wound to the abdomen, amputation, burns, etc.) and vital signs that match its severity. A bleeding casualty deteriorates in real time: every 5 seconds systolic blood pressure drops by 3 and heart rate rises by 4. Below 85 systolic they lose consciousness; below 50 systolic or above 160 bpm they die. A bleeding casualty leaves a blood pool that spreads gradually on the ground and stops growing once the bleeding is controlled.
5. **Treatment** – the medic assigns a triage category (red/yellow/green) and describes the treatment. The triage tag above the casualty appears only after the medic has classified them. The text is sent to Gemini, which returns structured JSON: whether the bleeding stopped, whether the casualty is stabilized, whether they were evacuated, which item was used, and how long the treatment "takes" (shown as an on-screen progress bar).
6. **Inventory** – a medic's kit with about 25 kinds of equipment (tourniquets, bandages, IV cannulas, Actiq...). If the AI detects use of an item that is not in the kit, the treatment is not administered.
7. **End and debrief** – once every casualty has been evacuated or has died (or when F is pressed), the action log is sent to the AI, which writes a debrief: what went well, what to improve, and whether the triage and evacuation order was correct.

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
    MainMenuScreen      Scenario and arena selection screen
    BackgroundFlipbook  Slow zoom/pan background for the main menu
    UiFont              Builds an in-game bitmap font from a system font at runtime
    SceneEnvironment    Camera, the medic's hands and their animations, arena setup
    Arena               Procedural arenas (day/dusk/night): sky, ground, rocks, lights, shadows, fog, headlamp
    PatientRegistry     Casualty spawning, animations, triage tags, blood pools
    BloodPool           Spreading blood pool under a bleeding casualty
    SimHud              On-screen UI: vitals, timer, AI messages, progress bar
    SimInputController  Input: look-at casualty detection, opening windows
    SimulationLog       Compact event log (treatments, triage, deaths) used for the debrief
  model/     Medical logic
    Patient             Vitals, deterioration, death, triage
    MedicalInventory    Contents of the medic's kit
    AiTreatmentOutcome  Structured result returned from the AI
  network/   AI communication
    GeminiClient        HTTP call to the Gemini API (system instruction, JSON schema, retry on 429/503)
    AiTreatmentService  Prompts for treatment and debrief, judged by the scenario's knowledge modules
    TokenMeter          Logs token usage of every Gemini call
  knowledge/ Treatment knowledge pack
    KnowledgePack       Loads Protocols/knowledge (local only) and picks the modules for a scenario
  ui/        Swing windows
    StartupWindow       Startup screen: loads the knowledge pack and checks the Gemini connection
    LoadingPanel        ECG loading animation shared by the startup screen and the debrief
    TreatmentDialog, InventoryWindow, DebriefWindow
test/                    JUnit tests: deterioration and triage logic, knowledge pack loading
Models/                  Rigged glTF models of the casualty and the medic's hands, textures, arena previews
lib/                     Libraries (jME 3.9, LWJGL 3.4, Lemur, Gson)
```

## Tech stack

Java 25, jMonkeyEngine 3.9 with LWJGL 3 (PBR lighting, GPU skinning, shadow and fog filters), Lemur for in-game UI, Swing for the report windows, Gson, and the Google Gemini API (model gemini-3.5-flash-lite). The 3D characters were rigged and animated in Blender.

## Running

Requirements: Java 25, Windows (the native libraries in `lib/` are Windows-only), and a Gemini API key.

1. Set the `GEMINI_API_KEY` environment variable to your key.
2. Build: `.\build-jar.ps1`
3. Run from the project folder: `java -Xmx512m -jar MedicalSim3D.jar`
4. (Optional) Create a desktop shortcut: `.\make-desktop-shortcut.ps1`

You can also import the project into Eclipse (`.project` and `.classpath` are included).

## Notes

- Performance: on an integrated GPU (Intel Iris Xe) the simulator runs at about 100 FPS with 12 casualties and about 190 FPS with 3.
- Text in the 3D view is in English because the engine's font does not support Hebrew. The Swing windows and the debrief are in Hebrew.
- This is a learning tool, not a substitute for certified medical training.
- The medical protocol reference files and the treatment knowledge pack (`Protocols/knowledge/`) are kept out of this repository on purpose. Without them the simulator still runs, and the AI judges treatments by general knowledge instead of the protocol modules.
- The AI uses the Gemini free tier, which limits requests per minute and per day. Token usage of every call is printed to the console (`[TOKENS]`).

## License

MIT – Or Ben Hamo

### Third-party assets

The casualty characters are built with [MPFB](https://static.makehumancommunity.org/mpfb.html) (MakeHuman). These clothing assets from the MakeHuman community are used under CC-BY:

- Tactical vest (`mindfront_tactical_vest_male`) by Mindfront – http://www.makehumancommunity.org/node/848
- KZ45 helmet (`mindfront_helmet_kz45`) by Mindfront – http://www.makehumancommunity.org/node/1310
- Untucked shirt (`elvs_male_shirt_untucked_bd1`) by Elvaerwyn – http://www.makehumancommunity.org/node/1800

The base body, skin, cargo pants (Cortu) and ankle boots (MargaretToigo) are CC0. The vest, helmet and shirt are recoloured to olive green.
