package game;

import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Random;

import com.jme3.asset.AssetManager;
import com.jme3.environment.FastLightProbeFactory;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.light.LightProbe;
import com.jme3.light.SpotLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.post.FilterPostProcessor;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.shadow.DirectionalLightShadowFilter;
import com.jme3.shadow.EdgeFilteringMode;
import com.jme3.texture.Image;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.jme3.util.SkyFactory;

/**
 * זירת השטח: שמיים, קרקע (Terrain), תאורה, צללים וערפל. הכל נוצר בקוד
 * (בלי קבצי נכסים), ולכל זירה יש "מראה" (Preset) משלה - יום, דמדומים או לילה.
 * כדי להוסיף זירה חדשה מוסיפים ערך ל-{@link Preset} עם צבעים, כיוון שמש וערפל.
 */
public class Arena {

	/** מראה הזירה. כל הפרמטרים של אור, שמיים וערפל מרוכזים כאן. */
	public enum Preset {
		/** צהריים בהירים: שמש גבוהה, צללים חדים, אובך קל באופק. */
		DAY(rgb(0.23f, 0.47f, 0.82f), rgb(0.80f, 0.86f, 0.90f), new Vector3f(-0.5f, 0.75f, -0.45f),
				rgb(1.0f, 0.96f, 0.88f), 1.8f, rgb(0.55f, 0.6f, 0.68f), 0.15f, 0.0060f, 0.7f, false, false),
		/** שקיעה: שמש נמוכה וכתומה, צללים ארוכים, שמיים חמים. */
		DUSK(rgb(0.20f, 0.25f, 0.48f), rgb(0.98f, 0.62f, 0.38f), new Vector3f(-0.85f, 0.16f, -0.5f),
				rgb(1.0f, 0.62f, 0.36f), 1.7f, rgb(0.55f, 0.45f, 0.5f), 0.14f, 0.0070f, 0.65f, false, false),
		/** לילה: חושך כמעט מוחלט, כוכבים חלשים, ורק פנס אדום קצר-טווח של החובש מאיר. */
		NIGHT(rgb(0.002f, 0.002f, 0.005f), rgb(0.006f, 0.006f, 0.01f), new Vector3f(0.3f, 0.55f, -0.6f),
				rgb(0.5f, 0.55f, 0.7f), 0.015f, rgb(0.3f, 0.3f, 0.4f), 0.008f, 0.0300f, 0f, true, true);

		final ColorRGBA zenith, horizon, sunColor, ambient;
		final Vector3f toSun;
		final float sunIntensity, ambientIntensity, fogDensity, shadowIntensity;
		final boolean stars, headlamp;

		Preset(ColorRGBA zenith, ColorRGBA horizon, Vector3f toSun, ColorRGBA sunColor, float sunIntensity,
				ColorRGBA ambient, float ambientIntensity, float fogDensity, float shadowIntensity, boolean stars,
				boolean headlamp) {
			this.zenith = zenith;
			this.horizon = horizon;
			this.toSun = toSun.normalize();
			this.sunColor = sunColor;
			this.sunIntensity = sunIntensity;
			this.ambient = ambient;
			this.ambientIntensity = ambientIntensity;
			this.fogDensity = fogDensity;
			this.shadowIntensity = shadowIntensity;
			this.stars = stars;
			this.headlamp = headlamp;
		}

		/** צילום הזירה (בתוך Models): רקע התפריט ומסך הטעינה, והתמונה הממוזערת. */
		public String photo() {
			return "MenuBackground/arena_" + name().toLowerCase(Locale.ROOT) + ".jpg";
		}
	}

	/** טווח הפנס בלילה (מטרים): מעבר לזה הכל חשוך. */
	private static final float HEADLAMP_RANGE = 6.5f;

	private final AssetManager assetManager;
	private final Node rootNode;
	private final ViewPort viewPort;
	private final RenderManager renderManager;
	private final Preset preset;
	private final Random random = new Random(7); // זרע קבוע - אותה זירה בכל הרצה

	private SpotLight headlamp;

	public Arena(AssetManager assetManager, Node rootNode, ViewPort viewPort, RenderManager renderManager,
			Preset preset) {
		this.assetManager = assetManager;
		this.rootNode = rootNode;
		this.viewPort = viewPort;
		this.renderManager = renderManager;
		this.preset = preset;
	}

	public void build() {
		rootNode.setShadowMode(ShadowMode.CastAndReceive);
		buildSky();
		new Terrain(assetManager, rootNode, random).build();
		buildShadows(buildLights());
		// אור הסביבה (light probe) מצולם מהשמיים והקרקע - חייב לבוא אחרי שהם קיימים.
		// בלילה מוותרים עליו: הוא מבהיר את כל הזירה, ובלילה רק הפנס אמור להאיר
		if (preset.headlamp)
			return;
		LightProbe probe = FastLightProbeFactory.makeProbe(renderManager, assetManager, 128, new Vector3f(0, 2f, 6f),
				1f, 1000f, rootNode);
		probe.getArea().setRadius(1000f);
		rootNode.addLight(probe);
	}

	/** ערפל לפי מרחק לכל חומר PBR בעץ (פצועים, ידיים, קרקע, סלעים). */
	public void applyAtmosphere(Spatial root) {
		// צבע השמיים נשמר כ-sRGB, והערפל מחושב במרחב לינארי - ממירים כדי שהאופק יתמזג בשמיים
		ColorRGBA h = preset.horizon;
		ColorRGBA fog = new ColorRGBA().setAsSrgb(h.r, h.g, h.b, 1f);
		root.depthFirstTraversal(sp -> {
			if (sp instanceof Geometry g && g.getMaterial() != null
					&& g.getMaterial().getMaterialDef().getAssetName().endsWith("PBRLighting.j3md")) {
				Material m = g.getMaterial();
				m.setBoolean("UseFog", true);
				m.setColor("FogColor", fog);
				m.setFloat("ExpSqFog", preset.fogDensity);
			}
		});
	}

	/** פנס הראש (בלילה) עוקב אחרי המבט של החובש. */
	public void update(Camera cam) {
		if (headlamp != null) {
			headlamp.setPosition(cam.getLocation().add(cam.getUp().mult(0.15f)));
			headlamp.setDirection(cam.getDirection());
		}
	}

	// ------------------------------------------------------------------ sky

	private void buildSky() {
		int w = 1024, h = 512;
		ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
		Vector3f sun = preset.toSun;
		Vector3f dir = new Vector3f();
		for (int j = 0; j < h; j++) {
			// כמו Optics_LonLatCoords של jME: שורה 0 = השיא, u = atan2(z, x)
			float lat = (j + 0.5f) / h * FastMath.PI;
			for (int i = 0; i < w; i++) {
				float lon = (i + 0.5f) / w * FastMath.TWO_PI - FastMath.PI;
				dir.set(FastMath.cos(lon) * FastMath.sin(lat), FastMath.cos(lat), FastMath.sin(lon) * FastMath.sin(lat));
				float up = dir.y;
				ColorRGBA c;
				if (up >= 0) {
					float t = FastMath.pow(1f - up, 3.5f); // רוב השמיים בצבע השיא, מעבר מהיר לאופק
					c = preset.zenith.clone().interpolateLocal(preset.horizon, t);
				} else {
					c = preset.horizon.clone(); // מתחת לאופק - ממשיך את הערפל (מוסתר ע"י הקרקע)
				}
				float cosSun = dir.dot(sun);
				if (!preset.stars) {
					// הילה סביב השמש + דיסקה
					float glow = FastMath.pow(Math.max(0f, cosSun), 64f) * 0.6f
							+ FastMath.pow(Math.max(0f, cosSun), 8f) * 0.18f;
					c.addLocal(preset.sunColor.mult(glow));
					if (cosSun > 0.9995f)
						c.set(1f, 0.98f, 0.92f, 1f);
				} else {
					// בלי ירח - רק כוכבים חלשים, כדי שהמסך יישאר חשוך
					if (up > 0.05f && random.nextFloat() < 0.0012f) {
						float b = 0.08f + random.nextFloat() * 0.22f;
						c.set(b, b, b * 1.05f, 1f); // כוכב
					}
				}
				putRGBA(buf, c);
			}
		}
		buf.flip();
		Image img = new Image(Image.Format.RGBA8, w, h, buf, ColorSpace.sRGB);
		Texture2D tex = new Texture2D(img);
		Spatial sky = SkyFactory.createSky(assetManager, tex, SkyFactory.EnvMapType.EquirectMap);
		sky.setShadowMode(ShadowMode.Off);
		rootNode.attachChild(sky);
		viewPort.setBackgroundColor(preset.horizon);
	}

	// ------------------------------------------------------------------ light

	/** מחזיר את השמש, שמטילה את הצללים. */
	private DirectionalLight buildLights() {
		DirectionalLight sun = new DirectionalLight();
		sun.setName("Sun");
		sun.setDirection(preset.toSun.negate());
		sun.setColor(preset.sunColor.mult(preset.sunIntensity));
		rootNode.addLight(sun);

		AmbientLight ambient = new AmbientLight();
		ambient.setColor(preset.ambient.mult(preset.ambientIntensity));
		rootNode.addLight(ambient);

		if (preset.headlamp) {
			headlamp = new SpotLight();
			// פנס אדום (שומר על ראיית לילה) עם טווח קצר: מאיר רק מה שקרוב לחובש,
			// ומה שרחוק נשאר בחושך עד שמתקרבים אליו
			headlamp.setSpotRange(HEADLAMP_RANGE);
			headlamp.setSpotInnerAngle(12f * FastMath.DEG_TO_RAD);
			headlamp.setSpotOuterAngle(30f * FastMath.DEG_TO_RAD);
			headlamp.setColor(rgb(1f, 0.12f, 0.08f).mult(6f));
			rootNode.addLight(headlamp);
		}
		return sun;
	}

	private void buildShadows(DirectionalLight sun) {
		FilterPostProcessor fpp = new FilterPostProcessor(assetManager);
		DirectionalLightShadowFilter shadows = new DirectionalLightShadowFilter(assetManager, 2048, 3);
		shadows.setLight(sun);
		shadows.setLambda(0.6f);
		shadows.setShadowIntensity(preset.shadowIntensity);
		shadows.setEdgeFilteringMode(EdgeFilteringMode.PCFPOISSON);
		shadows.setShadowZExtend(60f);
		fpp.addFilter(shadows);
		viewPort.addProcessor(fpp);
	}

	// ------------------------------------------------------------------ helpers

	static ColorRGBA rgb(float r, float g, float b) {
		return new ColorRGBA(r, g, b, 1f);
	}

	/** כותב פיקסל RGBA אטום. */
	static void putRGBA(ByteBuffer buf, ColorRGBA c) {
		buf.put((byte) (int) (FastMath.clamp(c.r, 0, 1) * 255)).put((byte) (int) (FastMath.clamp(c.g, 0, 1) * 255))
				.put((byte) (int) (FastMath.clamp(c.b, 0, 1) * 255)).put((byte) 255);
	}
}
