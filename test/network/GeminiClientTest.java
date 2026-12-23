package network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/** אבטחת החיבור: המפתח לא דולף להודעות, ותשובת השרת מוגבלת. בלי רשת. */
class GeminiClientTest {

	@Test
	void badKeyIsRejectedWithoutShowingIt() {
		for (String key : new String[] { "secret key", "secret\nkey", "secret-מפתח" }) {
			IllegalStateException e = assertThrows(IllegalStateException.class, () -> new GeminiClient(key));
			assertFalse(e.getMessage().contains("secret"), e.getMessage());
			assertEquals(AiError.NO_KEY, AiError.from(e));
		}
		assertEquals(AiError.NO_KEY, AiError.from(assertThrows(IllegalStateException.class, () -> new GeminiClient(" "))));
		new GeminiClient(" padded-key\n"); // רווחים בקצוות (העתקה והדבקה) לא מפריעים
	}

	@Test
	void hugeResponseIsRefused() throws IOException {
		byte[] data = "שלום".getBytes(StandardCharsets.UTF_8);
		assertEquals("שלום", GeminiClient.readLimited(new ByteArrayInputStream(data), data.length));
		assertThrows(IOException.class, () -> GeminiClient.readLimited(new ByteArrayInputStream(data), data.length - 1));
	}

	@Test
	void errorMessageKeepsOnlyTheStatusName() {
		assertEquals(" INVALID_ARGUMENT", GeminiClient.errorStatus("{\"error\":{\"message\":\"x\",\"status\": \"INVALID_ARGUMENT\"}}"));
		assertEquals("", GeminiClient.errorStatus("<html>"));
	}
}
