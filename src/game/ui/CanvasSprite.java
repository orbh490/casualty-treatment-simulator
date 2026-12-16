package game.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;

import com.jme3.asset.AssetManager;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.ui.Picture;
import com.jme3.util.BufferUtils;

/**
 * רכיב UI בתוך המשחק שמצויר ב-Java2D לטקסטורה ומוצג כ-Picture בשכבת ה-GUI.
 * כך הטקסט בעברית ובאנגלית, הפינות העגולות והקצוות המוחלקים נראים בדיוק כמו
 * בחלונות ה-Swing. הציור קורה רק כשקוראים ל-redraw() (כשמשהו השתנה), לא בכל פריים.
 * הקואורדינטות של paint הן של התמונה: (0,0) בפינה השמאלית-העליונה.
 */
public abstract class CanvasSprite {

	private final int width, height;
	private final BufferedImage canvas;
	private final int[] argb;
	private final ByteBuffer pixels;
	private final Image image;
	private final Picture picture;
	private float alpha = 1f;

	protected CanvasSprite(AssetManager assetManager, String name, int width, int height) {
		this.width = width;
		this.height = height;
		canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		argb = new int[width * height];
		pixels = BufferUtils.createByteBuffer(width * height * 4);
		image = new Image(Image.Format.RGBA8, width, height, pixels, ColorSpace.sRGB);
		Texture2D tex = new Texture2D(image);
		tex.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
		tex.setMagFilter(Texture.MagFilter.Bilinear);
		picture = new Picture(name);
		picture.setTexture(assetManager, tex, true);
		picture.getMaterial().getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
		picture.setWidth(width);
		picture.setHeight(height);
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** מיקום הפינה השמאלית-התחתונה במסך (קואורדינטות GUI של jME), ועומק ציור. */
	public void setPosition(float x, float y, float z) {
		picture.setLocalTranslation(x, y, z);
	}

	/** מיקום לפי הפינה השמאלית-העליונה, נוח לפריסה מלמעלה. */
	public void setTopLeft(float x, float topY, float z) {
		setPosition(x, topY - height, z);
	}

	public float x() {
		return picture.getLocalTranslation().x;
	}

	public float y() {
		return picture.getLocalTranslation().y;
	}

	/** ה-Spatial עצמו (למשל כדי לחבר אליו מאזין עכבר של Lemur). */
	public com.jme3.scene.Spatial spatial() {
		return picture;
	}

	public void attachTo(Node gui) {
		if (picture.getParent() != gui) {
			gui.attachChild(picture);
		}
	}

	public void detach() {
		picture.removeFromParent();
	}

	public boolean isAttached() {
		return picture.getParent() != null;
	}

	/** שקיפות כללית (0..1), למעברים. לא דורש ציור מחדש. */
	public void setAlpha(float a) {
		alpha = a;
		picture.getMaterial().setColor("Color", new ColorRGBA(1, 1, 1, a));
	}

	public float alpha() {
		return alpha;
	}

	/** האם נקודת עכבר (קואורדינטות GUI) נמצאת על הרכיב. */
	public boolean contains(float gx, float gy) {
		float x = x(), y = y();
		return isAttached() && gx >= x && gx < x + width && gy >= y && gy < y + height;
	}

	/** ממיר נקודת עכבר לקואורדינטות התמונה (y כלפי מטה). */
	public float localX(float gx) {
		return gx - x();
	}

	public float localY(float gy) {
		return height - (gy - y());
	}

	/** מצייר מחדש ומעלה את הטקסטורה. לקרוא רק כשמשהו השתנה. */
	public final void redraw() {
		Graphics2D g = canvas.createGraphics();
		g.setComposite(java.awt.AlphaComposite.Clear);
		g.fillRect(0, 0, width, height);
		g.setComposite(java.awt.AlphaComposite.SrcOver);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		paint(g);
		g.dispose();
		upload();
	}

	protected abstract void paint(Graphics2D g);

	private void upload() {
		canvas.getRGB(0, 0, width, height, argb, 0, width);
		pixels.clear();
		// jME קורא את שורה 0 של הטקסטורה כשורה התחתונה
		for (int row = height - 1; row >= 0; row--) {
			int base = row * width;
			for (int col = 0; col < width; col++) {
				int p = argb[base + col];
				pixels.put((byte) (p >> 16)).put((byte) (p >> 8)).put((byte) p).put((byte) (p >>> 24));
			}
		}
		pixels.flip();
		image.setData(0, pixels);
		image.setUpdateNeeded();
	}
}
