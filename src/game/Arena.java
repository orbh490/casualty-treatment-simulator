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
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Sphere;
import com.jme3.shadow.DirectionalLightShadowFilter;
import com.jme3.shadow.EdgeFilteringMode;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.jme3.util.SkyFactory;
import com.jme3.util.mikktspace.MikktspaceTangentGenerator;

/**
 * זירת השטח: שמיים, קרקע, סלעים, גבעות באופק, תאורה, צללים וערפל. הכל נוצר בקוד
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

	private final AssetManager assetManager;
	private final Node rootNode;
	private final ViewPort viewPort;
	private final RenderManager renderManager;
	private final Preset preset;
	private final Random random = new Random(7); // זרע קבוע - אותה זירה בכל הרצה

	private SpotLight headlamp;
	/** טווח הפנס בלילה (מטרים): מעבר לזה הכל חשוך. */
	private static final float HEADLAMP_RANGE = 6.5f;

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
		buildGround();
		buildHills();
		buildRocks();
		buildLights();
		buildShadows();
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

	// ------------------------------------------------------------------ ground

	private Material groundMaterial(float tint) {
		int n = 512;
		ByteBuffer albedo = BufferUtils.createByteBuffer(n * n * 4);
		ByteBuffer normal = BufferUtils.createByteBuffer(n * n * 4);
		float[] height = new float[n * n];
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float u = (float) x / n, v = (float) y / n;
				float base = fbm(u * 6, v * 6, 5, 11, 6); // כתמי אדמה גדולים
				float grit = fbm(u * 48, v * 48, 3, 23, 48); // גרגירי חול
				float pebbles = Math.max(0f, fbm(u * 40, v * 40, 2, 37, 40) - 0.66f) * 3f; // חלוקי אבן קטנים
				height[y * n + x] = base * 0.4f + grit * 0.35f + pebbles * 0.9f;
				// חול בהיר מול אדמה כהה יותר, עם רעש עדין
				ColorRGBA sand = rgb(0.74f, 0.65f, 0.48f), dirt = rgb(0.52f, 0.43f, 0.32f);
				ColorRGBA c = sand.interpolateLocal(dirt, FastMath.clamp((base - 0.4f) * 1.6f, 0f, 0.8f));
				c.multLocal(0.88f + grit * 0.22f);
				if (pebbles > 0.05f)
					c.interpolateLocal(rgb(0.58f, 0.53f, 0.46f), Math.min(0.8f, pebbles * 2.5f));
				c.multLocal(tint);
				putRGBA(albedo, c);
			}
		}
		// מפת normal מהגבהים (שיפוע מקומי, עם חזרה בקצוות כי הטקסטורה חוזרת)
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float dx = height[y * n + (x + 1) % n] - height[y * n + (x + n - 1) % n];
				float dy = height[((y + 1) % n) * n + x] - height[((y + n - 1) % n) * n + x];
				Vector3f nn = new Vector3f(-dx * 2.5f, -dy * 2.5f, 1f).normalizeLocal();
				normal.put((byte) (int) ((nn.x * 0.5f + 0.5f) * 255)).put((byte) (int) ((nn.y * 0.5f + 0.5f) * 255))
						.put((byte) (int) ((nn.z * 0.5f + 0.5f) * 255)).put((byte) 255);
			}
		}
		albedo.flip();
		normal.flip();
		Texture2D albedoTex = new Texture2D(new Image(Image.Format.RGBA8, n, n, albedo, ColorSpace.sRGB));
		Texture2D normalTex = new Texture2D(new Image(Image.Format.RGBA8, n, n, normal, ColorSpace.Linear));
		for (Texture2D t : new Texture2D[] { albedoTex, normalTex }) {
			t.setWrap(Texture.WrapMode.Repeat);
			t.setMinFilter(Texture.MinFilter.Trilinear);
			t.setAnisotropicFilter(8);
		}
		Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		m.setTexture("BaseColorMap", albedoTex);
		m.setTexture("NormalMap", normalTex);
		m.setFloat("NormalType", 1.0f);
		m.setFloat("Metallic", 0f);
		m.setFloat("Roughness", 0.95f);
		return m;
	}

	/**
	 * קרקע 400x400 מ' כרשת של משבצות 4 מ'. רשת ולא מלבן אחד, כי ה-ערפל של jME מחושב
	 * לפי מרחק בכל קודקוד - מלבן ענק עם פינות רחוקות היה מקבל ערפל מלא בכל מקום.
	 */
	private void buildGround() {
		int cells = 100;
		float size = 400f, cell = size / cells;
		int vpr = cells + 1;
		float[] pos = new float[vpr * vpr * 3], nrm = new float[vpr * vpr * 3], uv = new float[vpr * vpr * 2];
		int[] idx = new int[cells * cells * 6];
		for (int z = 0; z <= cells; z++) {
			for (int x = 0; x <= cells; x++) {
				int v = z * vpr + x;
				pos[v * 3] = -size / 2 + x * cell;
				pos[v * 3 + 2] = -size / 2 + z * cell;
				nrm[v * 3 + 1] = 1f;
				uv[v * 2] = x * 0.5f; // אריח טקסטורה = 8 מ'
				uv[v * 2 + 1] = z * 0.5f;
			}
		}
		int k = 0;
		for (int z = 0; z < cells; z++) {
			for (int x = 0; x < cells; x++) {
				int v = z * vpr + x;
				idx[k++] = v;
				idx[k++] = v + vpr;
				idx[k++] = v + 1;
				idx[k++] = v + 1;
				idx[k++] = v + vpr;
				idx[k++] = v + vpr + 1;
			}
		}
		Mesh mesh = new Mesh();
		mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
		mesh.setBuffer(VertexBuffer.Type.Normal, 3, nrm);
		mesh.setBuffer(VertexBuffer.Type.TexCoord, 2, uv);
		mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
		mesh.updateBound();
		Geometry ground = new Geometry("OpenField", mesh);
		ground.setMaterial(groundMaterial(1f));
		MikktspaceTangentGenerator.generate(ground);
		ground.setShadowMode(ShadowMode.Receive);
		rootNode.attachChild(ground);
	}

	/** טבעת גבעות באופק (רדיוס ~150 מ'), שהערפל מרכך - נותן עומק לזירה. */
	private void buildHills() {
		int seg = 160;
		float[] pos = new float[(seg + 1) * 2 * 3];
		float[] uv = new float[(seg + 1) * 2 * 2];
		int[] idx = new int[seg * 6];
		for (int i = 0; i <= seg; i++) {
			float a = (float) i / seg * FastMath.TWO_PI;
			float r = 150f + 25f * fbm(i * 0.05f, 3.3f, 3, 51);
			float hgt = 3f + 20f * FastMath.pow(fbm(i * 0.06f, 7.7f, 4, 61), 1.6f);
			float cx = FastMath.cos(a), cz = FastMath.sin(a);
			int b = i * 6;
			pos[b] = cx * (r + 20f);
			pos[b + 1] = -0.5f;
			pos[b + 2] = cz * (r + 20f);
			pos[b + 3] = cx * r;
			pos[b + 4] = hgt;
			pos[b + 5] = cz * r;
			uv[i * 4] = i * 0.6f;
			uv[i * 4 + 1] = 0f;
			uv[i * 4 + 2] = i * 0.6f;
			uv[i * 4 + 3] = hgt * 0.15f;
			if (i < seg) {
				int k = i * 6, p = i * 2;
				idx[k] = p;
				idx[k + 1] = p + 1;
				idx[k + 2] = p + 2;
				idx[k + 3] = p + 1;
				idx[k + 4] = p + 3;
				idx[k + 5] = p + 2;
			}
		}
		Mesh mesh = new Mesh();
		mesh.setBuffer(VertexBuffer.Type.Position, 3, pos);
		mesh.setBuffer(VertexBuffer.Type.TexCoord, 2, uv);
		mesh.setBuffer(VertexBuffer.Type.Index, 3, idx);
		computeNormals(mesh);
		mesh.updateBound();
		Geometry hills = new Geometry("Hills", mesh);
		Material m = groundMaterial(0.8f);
		m.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
		hills.setMaterial(m);
		MikktspaceTangentGenerator.generate(hills);
		hills.setShadowMode(ShadowMode.Off);
		rootNode.attachChild(hills);
	}

	/** סלעים מפוזרים מסביב (לא באזור הפצועים) - כדורים מעוותים ברעש. */
	private void buildRocks() {
		Node rocks = new Node("Rocks");
		for (int i = 0; i < 70; i++) {
			float x, z;
			do {
				x = (random.nextFloat() - 0.5f) * 90f;
				z = (random.nextFloat() - 0.5f) * 90f + 8f;
			} while (Math.abs(x) < 9f && z > -3f && z < 22f); // משאירים את זירת הפצועים פנויה
			float size = 0.15f + FastMath.pow(random.nextFloat(), 3f) * 1.4f;
			Sphere s = new Sphere(9, 12, 1f);
			FloatBufferHelper.displace(s, random.nextInt(1000));
			computeNormals(s);
			Geometry rock = new Geometry("Rock" + i, s);
			Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
			float g = 0.13f + random.nextFloat() * 0.09f; // BaseColor לינארי - ערכים נמוכים = אבן כהה
			m.setColor("BaseColor", rgb(g * 1.15f, g, g * 0.8f));
			m.setFloat("Metallic", 0f);
			m.setFloat("Roughness", 0.9f);
			rock.setMaterial(m);
			rock.setLocalScale(size * (0.8f + random.nextFloat() * 0.6f), size * (0.45f + random.nextFloat() * 0.3f),
					size * (0.8f + random.nextFloat() * 0.6f));
			rock.setLocalTranslation(x, size * 0.12f, z);
			rock.rotate(0, random.nextFloat() * FastMath.TWO_PI, 0);
			rocks.attachChild(rock);
		}
		rootNode.attachChild(rocks);
	}

	// ------------------------------------------------------------------ light

	private void buildLights() {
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
	}

	private void buildShadows() {
		DirectionalLight sun = null;
		for (var l : rootNode.getLocalLightList()) {
			if (l instanceof DirectionalLight d && "Sun".equals(d.getName()))
				sun = d;
		}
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

	private static void putRGBA(ByteBuffer buf, ColorRGBA c) {
		buf.put((byte) (int) (FastMath.clamp(c.r, 0, 1) * 255)).put((byte) (int) (FastMath.clamp(c.g, 0, 1) * 255))
				.put((byte) (int) (FastMath.clamp(c.b, 0, 1) * 255)).put((byte) 255);
	}

	/** רעש ערכים חלק (0..1), מחזורי על הריבוע [0,period) כדי שהטקסטורה תחזור בלי תפרים. */
	static float fbm(float x, float y, int octaves, int seed) {
		return fbm(x, y, octaves, seed, 0);
	}

	/** period>0: הרעש חוזר כל period יחידות (בתדר הבסיס) - לטקסטורות שחוזרות בלי תפר. */
	static float fbm(float x, float y, int octaves, int seed, int period) {
		float sum = 0, amp = 0.5f, norm = 0;
		for (int o = 0; o < octaves; o++) {
			sum += amp * valueNoise(x, y, seed + o * 101, period << o);
			norm += amp;
			x *= 2f;
			y *= 2f;
			amp *= 0.5f;
		}
		return sum / norm;
	}

	private static float valueNoise(float x, float y, int seed, int period) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
		float xf = x - xi, yf = y - yi;
		float u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
		int x1 = xi + 1, y1 = yi + 1;
		if (period > 0) {
			xi = Math.floorMod(xi, period);
			yi = Math.floorMod(yi, period);
			x1 = Math.floorMod(x1, period);
			y1 = Math.floorMod(y1, period);
		}
		float a = hash(xi, yi, seed), b = hash(x1, yi, seed), c = hash(xi, y1, seed), d = hash(x1, y1, seed);
		return FastMath.interpolateLinear(v, FastMath.interpolateLinear(u, a, b), FastMath.interpolateLinear(u, c, d));
	}

	private static float hash(int x, int y, int seed) {
		int h = x * 374761393 + y * 668265263 + seed * 2147483647;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xffffff) / (float) 0xffffff;
	}

	/** נורמלים חלקים מחדש מתוך המשולשים (אחרי עיוות הגיאומטריה). */
	static void computeNormals(Mesh mesh) {
		var pb = mesh.getFloatBuffer(VertexBuffer.Type.Position);
		int vc = pb.limit() / 3;
		float[] p = new float[vc * 3];
		pb.rewind();
		pb.get(p);
		float[] nrm = new float[vc * 3];
		var ib = mesh.getIndexBuffer();
		Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
		for (int t = 0; t < ib.size(); t += 3) {
			int i0 = ib.get(t), i1 = ib.get(t + 1), i2 = ib.get(t + 2);
			a.set(p[i0 * 3], p[i0 * 3 + 1], p[i0 * 3 + 2]);
			b.set(p[i1 * 3], p[i1 * 3 + 1], p[i1 * 3 + 2]).subtractLocal(a);
			c.set(p[i2 * 3], p[i2 * 3 + 1], p[i2 * 3 + 2]).subtractLocal(a);
			Vector3f fn = b.cross(c);
			for (int i : new int[] { i0, i1, i2 }) {
				nrm[i * 3] += fn.x;
				nrm[i * 3 + 1] += fn.y;
				nrm[i * 3 + 2] += fn.z;
			}
		}
		for (int i = 0; i < vc; i++) {
			Vector3f n = new Vector3f(nrm[i * 3], nrm[i * 3 + 1], nrm[i * 3 + 2]).normalizeLocal();
			nrm[i * 3] = n.x;
			nrm[i * 3 + 1] = n.y;
			nrm[i * 3 + 2] = n.z;
		}
		mesh.setBuffer(VertexBuffer.Type.Normal, 3, nrm);
	}

	/** עיוות כדור לצורת סלע: דחיפת כל קודקוד לאורך הכיוון שלו לפי רעש. */
	private static final class FloatBufferHelper {
		static void displace(Mesh mesh, int seed) {
			var pb = mesh.getFloatBuffer(VertexBuffer.Type.Position);
			pb.rewind();
			for (int i = 0; i < pb.limit(); i += 3) {
				float x = pb.get(i), y = pb.get(i + 1), z = pb.get(i + 2);
				float n = fbm(x * 1.7f + 5f, (y + z) * 1.7f + 5f, 3, seed);
				float k = 0.7f + n * 0.6f;
				pb.put(i, x * k).put(i + 1, y * k).put(i + 2, z * k);
			}
			mesh.getBuffer(VertexBuffer.Type.Position).setUpdateNeeded();
			mesh.updateBound();
		}
	}
}
