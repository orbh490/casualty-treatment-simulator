package game;

import com.jme3.asset.AssetManager;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.scene.Node;
import com.jme3.ui.Picture;

/**
 * רקע למסך הפתיחה: פריים יחיד באיכות גבוהה מהסרטון, עם אפקט זום/פאן איטי
 * ("Ken Burns"). בכוונה בלי שום עדכון תוכן טקסטורה בזמן ריצה - ניסינו כמה
 * גישות של החלפת/עדכון טקסטורה בכל frame (240 טקסטורות נפרדות, טקסטורה אחת
 * מתעדכנת, כיבוי mipmaps) וכולן גרמו לגמגום שלא הצלחנו לאבחן. הגישה כאן
 * משתמשת אך ורק בשינויי מיקום/גודל של Picture - בדיוק כמו שכפתורים ותוויות
 * זזים במסך, מנגנון שכבר הוכח כחלק לגמרי.
 */
public class BackgroundFlipbook {

	private final Picture picture;
	private final int screenWidth;
	private final int screenHeight;

	private float time = 0;

	public BackgroundFlipbook(AssetManager assetManager, String path, int screenWidth, int screenHeight) {
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;

		picture = new Picture("MenuBackgroundImage");
		picture.setImage(assetManager, path, false);
		applyTransform(1.0f, 0f, 0f);
	}

	public void attachTo(Node guiNode) {
		guiNode.attachChild(picture);
	}

	public void detachFrom(Node guiNode) {
		guiNode.detachChild(picture);
	}

	/** שקיפות (0..1) - למעבר הדרגתי בין רקעים. */
	public void setAlpha(float alpha) {
		picture.getMaterial().getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
		picture.getMaterial().setColor("Color", new ColorRGBA(1f, 1f, 1f, alpha));
	}

	/** ממשיך את תנועת הזום/פאן מאותה נקודה כמו רקע קודם, כדי שלא תהיה קפיצה. */
	public void setTime(float time) {
		this.time = time;
	}

	public float getTime() {
		return time;
	}

	/** סדר ציור בשכבת ה-GUI (z גבוה = מעל). */
	public void setDepth(float z) {
		picture.setLocalTranslation(picture.getLocalTranslation().x, picture.getLocalTranslation().y, z);
	}

	public void update(float tpf) {
		time += tpf;
		float zoom = 1.06f + 0.06f * FastMath.sin(time * 0.12f);
		float panX = 0.03f * FastMath.sin(time * 0.08f);
		float panY = 0.02f * FastMath.cos(time * 0.1f);
		applyTransform(zoom, panX, panY);
	}

	private void applyTransform(float zoom, float panX, float panY) {
		float width = screenWidth * zoom;
		float height = screenHeight * zoom;
		float x = -(width - screenWidth) / 2f + panX * screenWidth;
		float y = -(height - screenHeight) / 2f + panY * screenHeight;
		picture.setWidth(width);
		picture.setHeight(height);
		picture.setLocalTranslation(x, y, picture.getLocalTranslation().z);
	}
}
