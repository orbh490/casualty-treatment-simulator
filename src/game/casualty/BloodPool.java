package game.casualty;

import java.nio.ByteBuffer;

import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial.CullHint;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;

import game.Noise;

/**
 * שלולית דם שמתפשטת בהדרגה מתחת לפצוע. במקום להגדיל ריבוע אדום, הצורה כולה כבר
 * קיימת בטקסטורה כ"מפת התפשטות" (מרכז = 1, שוליים = 0, עם אונות לא סדירות), והחומר
 * חושף רק את מה שמעל סף שיורד עם הזמן - כך השוליים באמת זוחלים החוצה בצורה אורגנית.
 * צבע בורדו כהה עם ברק רך.
 */
public class BloodPool {

	/** גודל הריבוע על הקרקע (מטרים) - השלולית המקסימלית. */
	private static final float SIZE = 3.2f;
	/** כמה "נפח" נוסף בכל שנייה של דימום. שטח ~ נפח, אז הרדיוס גדל מהר בהתחלה ואז מאט. */
	private static final float FLOW_PER_SECOND = 1f / 150f;
	private static final float MAX_VOLUME = 1f;

	private static final float DISCARD = 0.5f;

	private static Texture2D sharedTexture;

	private final Geometry geometry;
	private final Material material;
	private float volume;
	private float shownSpread = 0f;

	public BloodPool(AssetManager assetManager, Node parent, String id, float x, float z, boolean bleedingAtStart) {
		Quad quad = new Quad(SIZE, SIZE);
		geometry = new Geometry(id + "_Blood", quad);
		// גבולות עם עובי: ריבוע שטוח לגמרי נכשל בבדיקת "האם הפנס מאיר אותו" של jME
		// (חרוט מול תיבה בעובי אפס) - ואז בלילה השלולית נשארה שחורה
		quad.setBound(new BoundingBox(new Vector3f(SIZE / 2f, SIZE / 2f, 0f), SIZE / 2f,
				SIZE / 2f, 0.1f));
		geometry.setModelBound(quad.getBound());
		material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		material.setTexture("BaseColorMap", texture());
		material.setFloat("Metallic", 0f);
		// חספוס גבוה יחסית: ברק חזק החזיר את השמיים הבהירים וצבע את הדם בוורוד-לבן
		material.setFloat("Roughness", 0.85f);
		// הסף קבוע! ב-jME ערך הסף הוא חלק מזהות ה-shader, ושינוי שלו בכל frame קימפל
		// shader חדש בכל frame לכל פצוע - זה מה שתקע את המשחק. במקום זה משנים את
		// האלפא של BaseColor (uniform רגיל): אלפא סופית = c * field, ונחשף רק מה שמעל 0.5
		material.setFloat("AlphaDiscardThreshold", DISCARD);
		material.setColor("BaseColor", new ColorRGBA(1f, 1f, 1f, 0f));
		// בלי polygon offset: הוא גרם לשלולית להיצבע שחור. 1.2 ס"מ מעל הקרקע השטוחה מספיקים
		geometry.setMaterial(material);
		geometry.rotate(-FastMath.HALF_PI, 0, 0);
		geometry.setLocalTranslation(x - SIZE / 2f, 0.012f, z + SIZE / 2f);
		geometry.setShadowMode(ShadowMode.Receive);
		parent.attachChild(geometry);
		volume = bleedingAtStart ? 0.01f : 0f;
	}

	/** נקרא כל שנייה: אם הפצוע מדמם - עוד דם נשפך. */
	public void tick(boolean bleeding) {
		if (bleeding) {
			volume = Math.min(MAX_VOLUME, volume + FLOW_PER_SECOND);
		}
	}

	/** נקרא כל frame: התפשטות חלקה לעבר הנפח הנוכחי. */
	public void update(float tpf) {
		float target = FastMath.sqrt(volume); // רדיוס ~ שורש השטח
		shownSpread += (target - shownSpread) * Math.min(1f, tpf * 0.8f);
		// ערכי הטקסטורה בין 0 (שוליים) ל-1 (מרכז); חושפים כל מה שמעל 1 - spread:
		// c * field >= DISCARD  <=>  field >= DISCARD / c
		float edge = Math.max(0.02f, 1f - shownSpread * 0.98f);
		material.setColor("BaseColor", new ColorRGBA(1f, 1f, 1f, DISCARD / edge));
		geometry.setCullHint(shownSpread < 0.01f ? CullHint.Always
				: CullHint.Inherit);
	}

	public void remove() {
		geometry.removeFromParent();
	}

	/** טקסטורה אחת משותפת: צבע דם (כהה במרכז העבה) ובערוץ האלפא - מפת ההתפשטות. */
	private static Texture2D texture() {
		if (sharedTexture != null) {
			return sharedTexture;
		}
		int n = 256;
		ByteBuffer buf = BufferUtils.createByteBuffer(n * n * 4);
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float u = (x + 0.5f) / n - 0.5f, v = (y + 0.5f) / n - 0.5f;
				float d = FastMath.sqrt(u * u + v * v) * 2f; // 0 במרכז, 1 בקצה הריבוע
				float a = FastMath.atan2(v, u);
				// אונות: רעש לפי זווית (מחזורי) + קצת רעש מקומי לשוליים משוננים
				float lobes = Noise.fbm(FastMath.cos(a) * 1.4f + 3f, FastMath.sin(a) * 1.4f + 3f, 3, 77);
				float edge = Noise.fbm(u * 14f + 9f, v * 14f + 9f, 3, 91);
				float reach = 0.45f + 0.55f * lobes + (edge - 0.5f) * 0.12f;
				float field = FastMath.clamp(1f - d / reach, 0f, 1f);
				// הדם עבה וכהה במרכז, דק ומעט בהיר יותר בשוליים
				float thick = FastMath.clamp(field * 3f, 0f, 1f);
				// (sRGB) דם מחזיר הרבה אדום ומעט מאוד ירוק/כחול - אדום עמוק, לא חום
				float r = FastMath.interpolateLinear(thick, 0.40f, 0.26f);
				float g = FastMath.interpolateLinear(thick, 0.02f, 0.008f);
				float b = FastMath.interpolateLinear(thick, 0.02f, 0.01f);
				buf.put((byte) (int) (r * 255)).put((byte) (int) (g * 255)).put((byte) (int) (b * 255))
						.put((byte) (int) (field * 255));
			}
		}
		buf.flip();
		sharedTexture = new Texture2D(new Image(Image.Format.RGBA8, n, n, buf, ColorSpace.sRGB));
		sharedTexture.setMinFilter(Texture.MinFilter.Trilinear);
		sharedTexture.setMagFilter(Texture.MagFilter.Bilinear);
		return sharedTexture;
	}
}
