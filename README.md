# Casualty Treatment Simulator

A 3D simulator for training combat medics to treat casualties in the field, including mass-casualty incidents (MCI). The medic moves through the scene in first person, approaches casualties, checks vital signs, assigns a triage category and reports in free text what they are doing. An AI model (Google Gemini) interprets the report, decides how the treatment affected the casualty and deducts equipment from the medic's kit. At the end of the exercise, the AI writes a professional debrief.

The whole interface is available in **Hebrew or English**, chosen by the user in the main menu, and never mixes the two: the language choice also sets the language of the AI's responses and the debrief.

![Casualties in the day arena, first-person view with the medic's gloved hands](docs/screenshots/casualty-scene.png)

## Screenshots

| Main menu: scenario, arena and language | Loading into the arena |
|---|---|
| ![Main menu](docs/screenshots/main-menu.png) | ![Deploy screen](docs/screenshots/deploy-screen.png) |

| Casualty card in the arena (live vitals, ECG, bleeding) | Treatment and triage report, with the last AI response |
|---|---|
| ![Patient card](docs/screenshots/patient-card.png) | ![Treatment report dialog](docs/screenshots/treatment-report.png) |

| The medic's kit | AI debrief at the end of the exercise |
|---|---|
| ![Medic kit](docs/screenshots/medic-kit.png) | ![AI debrief window](docs/screenshots/ai-debrief.png) |

| Dusk arena | Night arena: red headlamp only |
|---|---|
| ![Dusk arena](docs/screenshots/arena-dusk.png) | ![Night arena](docs/screenshots/arena-night.png) |

| Startup checks | Bleeding casualty with a spreading blood pool |
|---|---|
| ![Startup window](docs/screenshots/startup.png) | ![Blood pool](docs/screenshots/blood-pool.png) |

## How an exercise works

1. **Startup** – a startup window loads the treatment knowledge pack and checks the Gemini connection, step by step. If there is no key or no connection it explains why and lets you continue without AI.
2. **Main menu** – choose a scenario (MCI with 3 casualties, single casualty, or a custom count of 1–12), an arena (day, dusk or night) and the language. The menu background previews the selected arena, and Start is enabled only after a scenario is chosen. Two **Learn** buttons open study screens: the treatment scheme stage by stage, and protocols for common trauma injuries (signs, steps, what never to do).
3. **Loading into the arena** – a full-screen briefing: the arena photo with a slow zoom, the scenario title and brief, a card for every casualty, a tip (with a "Next tip" button) and the build stage with a progress bar. It stays up for at least 7 seconds so it can be read, and never longer than the build itself; the exercise clock starts only when it closes.
4. **The arena** – an open desert generated entirely in code: procedural sky, textured ground, rocks and hills on the horizon, sun shadows and distance fog. Each arena has its own lighting:
   - **Day** – midday sun over open desert.
   - **Dusk** – low orange sun and long shadows.
   - **Night** – near-total darkness. The only light is a short-range red headlamp worn by the medic, so casualties are visible only up close.
5. **The medic** – first-person camera at eye level with rigged 3D hands in medical gloves that reach toward the casualty during treatment.
6. **Casualties** – a rigged, animated soldier model (breathing, pain, death). Each casualty gets a code name (Alpha, Bravo...), a random injury (gunshot wound to the abdomen, amputation, burns, etc.) and vital signs that match its severity. A bleeding casualty deteriorates in real time: every 5 seconds systolic blood pressure drops by 3 and heart rate rises by 4. Below 85 systolic they lose consciousness; below 50 systolic or above 160 bpm they die. A bleeding casualty leaves a blood pool that spreads gradually on the ground and stops growing once the bleeding is controlled.
7. **The HUD** – the exercise clock and a tally of casualties on scene, evacuated and dead; a casualty card with large heart-rate and blood-pressure readings, a live ECG trace, a trend word for each (rising, falling, steady), consciousness and a pulsing bleeding bar; the casualty's name under the crosshair; and a toast with the result of each treatment.
8. **Treatment** – the medic assigns a triage category (red/yellow/green) and describes the treatment. The dialog shows the current vitals and the AI's last response for that casualty, so a follow-up treatment starts from what was said before. The triage tag above the casualty appears only after the medic has classified them. The text is sent to Gemini, which returns structured JSON: whether the bleeding stopped, whether the casualty is stabilized, whether they were evacuated, which item was used, and how long the treatment "takes" (shown as an on-screen progress bar). The exercise clock pauses while the dialog is open.
9. **Inventory** – a medic's kit with about 25 kinds of equipment (tourniquets, bandages, IV cannulas, Actiq...), grouped by category with a stock level for every item. If the AI detects use of an item that is not in the kit, the treatment is not administered.
10. **End and debrief** – once every casualty has been evacuated or has died (or when F is pressed), the action log is sent to the AI, which writes a debrief: what went well, what to improve, whether the triage and evacuation order was correct, and critical deviations from protocol. The debrief can be copied, and "New exercise" returns to the main menu.

## Controls

| Key | Action |
|---|---|
| Mouse + W/A/S/D | Look and move |
| Left-click a casualty | Show vital signs |
| Right-click a casualty | Open the treatment and triage report dialog |
| I | Open the medic's kit |
| F | End the exercise and get the debrief |
| Esc | Pause menu during an exercise: continue, end and debrief, back to the main menu, exit. Also closes an open window |

## Interface design

- **One visual language** across the in-game screens and the Swing windows: a dark, warm palette, rounded panels with a thin outline that separates them from bright backgrounds, and a single typeface, [IBM Plex Sans Hebrew](https://github.com/IBM/plex) (SIL Open Font License, in `fonts/`), which covers both Hebrew and English.
- **In-game UI is drawn with Java2D** into textures (`game/ui/CanvasSprite`), so Hebrew text renders correctly in the 3D view, with real right-to-left layout. Sprites are redrawn only when something changes, and animations are throttled.
- **Hebrew or English, never mixed** – all text lives in `i18n/Strings`, a test checks that every key exists in both languages and that the Hebrew strings contain no Latin letters, and the whole layout mirrors for right-to-left.
- The Swing windows are frameless rounded windows with a shadow (`ui/kit/WindowShell`), can be dragged by their header and closed with Esc.

## Code structure

```
src/
  game/      Game engine (jMonkeyEngine)
    MedicalSim3D        Entry point and the course of an exercise: menu, build, run, pause, debrief
    MainMenuScreen      The main menu: panel, key card, study buttons and the moving background
    BackgroundFlipbook  Slow zoom/pan background for the main menu
    SceneEnvironment    Camera, the medic's hands and their animations, arena setup
    SceneSnapshot       Remembers the scene before an exercise and restores it afterwards
    Arena, Terrain      Procedural arenas (day/dusk/night): sky, lights, shadows, fog, headlamp; ground, hills, rocks
    Noise               Smooth noise shared by the ground, the blood pools and the wounds
    PatientRegistry     Casualty spawning, animations, triage tags, picking
    SimHud              Places the on-screen parts and passes them what the engine updates
    SimInputController  Input: look-at casualty detection, opening windows
    SimulationLog       Compact event log (treatments, triage, deaths) used for the debrief
    casualty/           How a casualty looks
      CasualtyAppearance  Wounds, skin tone, build and pose for each injury
      Body, BodyLayer     The model's joints, meshes and textures; paints wounds by 3D position
      Wound, Spot         What each injury shows, and how one stain is shaded
      Amputation, Flesh   Removing a forearm and building the stump
      BloodPool           Spreading blood pool under a bleeding casualty
    ui/                 In-game interface
      CanvasSprite, ClickSprite  A Java2D canvas shown as a texture; the clickable kind
      GuiPointer, Hotspots       Mouse and keyboard input; clickable areas, rebuilt at paint time
      DeployScreen        The loading screen between the menu and the arena
      PauseMenu           The Esc menu during an exercise
      LearnScreen, LearnPage, TopicPainter  Study screens: the treatment scheme and common trauma injuries
      hud/                Clock and tally, casualty card, crosshair, treatment progress, result toast, key hints
      menu/               Main panel, key card, study card, icons
  i18n/      Hebrew and English text
    I18n, Strings, Lang, Settings (remembers the chosen language)
  model/     Medical logic
    Patient             Vitals, deterioration, death, triage
    MedicalInventory    Contents of the medic's kit
    AiTreatmentOutcome  Structured result returned from the AI
  network/   AI communication
    GeminiClient        HTTP call to the Gemini API (system instruction, JSON schema, retry on 429/503)
    AiTreatmentService  Judges treatments and writes the debrief, using the scenario's knowledge modules
    Prompts             The instructions sent to the AI
    AiError             Stable error codes, shown to the user in their language
    TokenMeter          Logs token usage of every Gemini call
  knowledge/ Treatment knowledge pack
    KnowledgePack       Loads Protocols/knowledge (local only) and picks the modules for a scenario
    LearnPack           Loads the study screens' text from Protocols/learn (local only)
  ui/        Swing windows
    Theme               Colors, radii and fonts shared by the whole interface
    kit/                Painting helpers, rounded panels, buttons, window shell, layout helpers
    StartupWindow       Startup screen: loads the knowledge pack and checks the Gemini connection
    LoadingPanel        ECG loading animation shared by the startup screen and the debrief
    TreatmentDialog, InventoryWindow
    DebriefWindow, DebriefDoc, CasualtyStrip  The debrief: window, report or timeline, result per casualty
test/                    JUnit tests: deterioration and triage logic, knowledge pack loading, AI errors, translations
fonts/                   IBM Plex Sans Hebrew and its license
Models/                  Rigged glTF models of the casualty and the medic's hands, textures, arena previews
lib/                     Libraries (jME 3.9, LWJGL 3.4, Gson)
```

## Tech stack

Java 25, jMonkeyEngine 3.9 with LWJGL 3 (PBR lighting, GPU skinning, shadow and fog filters), Java2D for the in-game interface, Swing for the report windows, Gson, and the Google Gemini API (model gemini-3.5-flash-lite). The 3D characters were rigged and animated in Blender.

## Running

Requirements: Java 25, Windows (the native libraries in `lib/` are Windows-only), and a Gemini API key.

1. Set the `GEMINI_API_KEY` environment variable to your key.
2. Build: `.\build-jar.ps1`
3. Run from the project folder: `java -Xmx512m -jar MedicalSim3D.jar`
4. (Optional) Create a desktop shortcut: `.\make-desktop-shortcut.ps1`

You can also import the project into Eclipse (`.project` and `.classpath` are included).

## Notes

- Performance: on an integrated GPU (Intel Iris Xe) the simulator runs at about 100 FPS with 12 casualties and about 190 FPS with 3.
- This is a learning tool, not a substitute for certified medical training.
- The medical protocol reference files the treatment knowledge pack (`Protocols/knowledge/`) and the study text (`Protocols/learn/`) are kept out of this repository on purpose. Without them the simulator still runs, and the AI judges treatments by general knowledge instead of the protocol modules, and the study screens say that their material is missing.
- The AI uses the Gemini free tier, which limits requests per minute and per day. Token usage of every call is printed to the console (`[TOKENS]`).

## License

MIT – Or Ben Hamo

### Third-party assets

The casualty characters are built with [MPFB](https://static.makehumancommunity.org/mpfb.html) (MakeHuman). These clothing assets from the MakeHuman community are used under CC-BY:

- Tactical vest (`mindfront_tactical_vest_male`) by Mindfront – http://www.makehumancommunity.org/node/848
- KZ45 helmet (`mindfront_helmet_kz45`) by Mindfront – http://www.makehumancommunity.org/node/1310
- Untucked shirt (`elvs_male_shirt_untucked_bd1`) by Elvaerwyn – http://www.makehumancommunity.org/node/1800

The base body, skin, cargo pants (Cortu) and ankle boots (MargaretToigo) are CC0. The vest, helmet and shirt are recoloured to olive green.

The interface font is IBM Plex Sans Hebrew by IBM, used under the SIL Open Font License 1.1 (see `fonts/`).
