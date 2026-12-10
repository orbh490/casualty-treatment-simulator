package game;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Arrays;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapCharacter;
import com.jme3.font.BitmapCharacterSet;
import com.jme3.font.BitmapFont;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;

/**
 * יוצר BitmapFont של jME בזמן ריצה מתוך פונט מערכת (AWT), כי הפונט המובנה של jME
 * (Default.fnt) קטן וחסר אופי. מצייר את התווים של ASCII לטקסטורה אחת. אם הפונט
 * המבוקש לא מותקן במחשב - חוזרים לפונט המובנה.
 */
public final class UiFont {

	private static final int PAD = 2;

	private UiFont() {
	}

	/** @param family שם משפחת הפונט (למשל Bahnschrift); style הוא Font.PLAIN או Font.BOLD */
	public static BitmapFont create(AssetManager assetManager, String family, int style, int size) {
		boolean installed = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames())
				.contains(family);
		if (!installed) {
			return assetManager.loadFont("Interface/Fonts/Default.fnt");
		}
		Font font = new Font(family, style, size);
		BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		Graphics2D pg = probe.createGraphics();
		pg.setFont(font);
		FontMetrics fm = pg.getFontMetrics();
		pg.dispose();

		int ascent = fm.getAscent(), lineHeight = fm.getAscent() + fm.getDescent();
		int cellH = lineHeight + PAD * 2;
		// גודל טקסטורה: שורות של תאים ברוחב 512/1024
		int texW = size > 40 ? 1024 : 512;
		int x = 0, y = 0;
		for (char c = 32; c < 127; c++) {
			int w = fm.charWidth(c) + PAD * 2;
			if (x + w > texW) {
				x = 0;
				y += cellH;
			}
			x += w;
		}
		int texH = Integer.highestOneBit(y + cellH) << 1;

		BufferedImage img = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setFont(font);
		g.setColor(java.awt.Color.WHITE);

		BitmapCharacterSet cs = new BitmapCharacterSet();
		cs.setRenderedSize(size);
		cs.setLineHeight(lineHeight);
		cs.setBase(ascent);
		cs.setWidth(texW);
		cs.setHeight(texH);
		x = 0;
		y = 0;
		for (char c = 32; c < 127; c++) {
			int adv = fm.charWidth(c);
			int w = adv + PAD * 2;
			if (x + w > texW) {
				x = 0;
				y += cellH;
			}
			g.drawString(String.valueOf(c), x + PAD, y + PAD + ascent);
			BitmapCharacter ch = new BitmapCharacter();
			ch.setX(x);
			ch.setY(y);
			ch.setWidth(w);
			ch.setHeight(cellH);
			ch.setXOffset(-PAD);
			ch.setYOffset(-PAD);
			ch.setXAdvance(adv);
			ch.setPage(0);
			cs.addCharacter(c, ch);
			x += w;
		}
		g.dispose();

		// jME קורא טקסטורות פונט הפוכות (שורה 0 = למטה), כמו TextureKey עם flipY
		ByteBuffer buf = BufferUtils.createByteBuffer(texW * texH * 4);
		for (int row = texH - 1; row >= 0; row--) {
			for (int col = 0; col < texW; col++) {
				int argb = img.getRGB(col, row);
				buf.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) (argb >>> 24));
			}
		}
		buf.flip();
		Texture2D tex = new Texture2D(new Image(Image.Format.RGBA8, texW, texH, buf, ColorSpace.Linear));
		tex.setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
		tex.setMagFilter(Texture.MagFilter.Bilinear);

		Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		mat.setTexture("ColorMap", tex);
		mat.setBoolean("VertexColor", true);
		mat.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);

		BitmapFont bf = new BitmapFont();
		bf.setCharSet(cs);
		bf.setPages(new Material[] { mat });
		return bf;
	}
}
