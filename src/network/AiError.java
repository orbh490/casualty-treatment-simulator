package network;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * סוג תקלה מול ה-AI, כקוד יציב שה-UI מתרגם (במקום מחרוזות שגיאה).
 * NO_KEY - אין מפתח API או שהשרת דחה אותו.
 * NETWORK - אין חיבור (DNS, חיבור, timeout).
 * RATE_LIMIT - מכסת ה-free tier נוצלה (429 גם אחרי ניסיון חוזר).
 * BUSY - עומס זמני: השרת עמוס (5xx גם אחרי הניסיונות החוזרים), או שטיפול קודם
 *        לאותו פצוע עוד בבדיקה. בשני המקרים "נסה שוב עוד רגע".
 * DISABLED - השחקן בחר "המשך בלי AI" במסך הפתיחה.
 * OTHER - כל השאר (תשובה לא תקינה וכו').
 */
public enum AiError {
	NO_KEY, NETWORK, RATE_LIMIT, BUSY, DISABLED, OTHER;

	/** ממפה חריגה מ-GeminiClient לקוד. */
	public static AiError from(Throwable t) {
		for (Throwable c = t; c != null; c = c.getCause()) {
			if (c instanceof AiException e) {
				return e.error();
			}
			if (c instanceof IllegalStateException && String.valueOf(c.getMessage()).contains("GEMINI_API_KEY")) {
				return NO_KEY;
			}
			if (c instanceof UnknownHostException || c instanceof ConnectException
					|| c instanceof SocketTimeoutException || c instanceof NoRouteToHostException) {
				return NETWORK;
			}
		}
		return OTHER;
	}
}
