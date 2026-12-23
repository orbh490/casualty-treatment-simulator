package game.ui;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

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

import ui.kit.Paint;

/**
 * רכיב UI בתוך המשחק שמצויר ב-Java2D לטקסטורה ומוצג כ-Picture בשכבת ה-GUI.
 * כך הטקסט בעברית ובאנגלית, הפינות העגולות והקצוות המוחלקים נראים בדיוק כמו
 * בחלונות ה-Swing. הציור קורה רק כשקוראים ל-redraw() (כשמשהו השתנה), לא בכל פריים.
 * הקואורדינטות של paint הן של התמונה: (0,0) בפינה השמאלית-העליונה.
 */
public abstract class CanvasSprite {

	private final int width, height;
	private final BufferedImage canvas;
	/** הפיקסלים של canvas עצמו, בלי עותק. */
	private final int[] argb;
	private final ByteBuffer pixels;
	private final IntBuffer rgba;
	private final Image image;
	private final Picture picture;

	protected CanvasSprite(AssetManager assetManager, String name, int width, int height) {
		this.width = width;
		this.height = height;
		canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		argb = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
		pixels = BufferUtils.createByteBuffer(width * height * 4);
		rgba = pixels.duplicate().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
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
		picture.getMaterial().setColor("Color", new ColorRGBA(1, 1, 1, a));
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
		g.setComposite(AlphaComposite.Clear);
		g.fillRect(0, 0, width, height);
		g.setComposite(AlphaComposite.SrcOver);
		Paint.smooth(g);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		paint(g);
		g.dispose();
		upload();
	}

	protected abstract void paint(Graphics2D g);

	/** מעתיק את התמונה לטקסטורה שורה-שורה: שורה 0 של jME היא השורה התחתונה. */
	private void upload() {
		int[] line = new int[width];
		rgba.clear();
		for (int row = height - 1; row >= 0; row--) {
			int from = row * width;
			for (int col = 0; col < width; col++) {
				int p = argb[from + col];
				// ARGB של Java2D לסדר הבתים R,G,B,A (המספר נכתב מהבית הנמוך)
				line[col] = p & 0xFF00FF00 | (p & 0xFF) << 16 | (p >> 16) & 0xFF;
			}
			rgba.put(line);
		}
		image.setData(0, pixels);
		image.setUpdateNeeded();
	}
}
