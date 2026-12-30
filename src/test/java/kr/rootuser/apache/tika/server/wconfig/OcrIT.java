package kr.rootuser.apache.tika.server.wconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Real Tesseract OCR. Requires tesseract, eng/kor data (-Dtest.tessdata=...)
 * and a Korean font. Missing prerequisites fail the tests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OcrIT {

	/** Copy of the installed data, so the overridden path is what gets used. */
	@TempDir
	static Path tessdata;

	@TempDir
	Path directory;

	@Value("${local.server.port}")
	int port;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("parse.config.tessdata", () -> {
			Path source = Path.of(System.getProperty("test.tessdata", "/usr/share/tesseract-ocr/tessdata"));
			try {
				for (String name : new String[] { "eng.traineddata", "kor.traineddata" }) {
					Files.copy(source.resolve(name), tessdata.resolve(name), StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			return tessdata.toString();
		});
	}

	@Test
	void recognizesExplicitLanguage() throws Exception {
		assertRecognized("HELLO OCR WORLD", "eng", "HELLO");
		assertRecognized("안녕하세요 대한민국", "kor", "대한민국");
	}

	@Test
	void recognizesMixedLanguages() throws Exception {
		for (String lang : new String[] { null, "", "eng+kor" }) {
			assertRecognized("HELLO 대한민국", lang, "HELLO", "대한민국");
		}
	}

	@Test
	void missingOrCorruptDataReturnsNoContent() throws Exception {
		String file = pdf("HELLO OCR WORLD");
		Path english = tessdata.resolve("eng.traineddata");
		Path backup = directory.resolve("backup");
		Files.move(english, backup);
		try {
			assertNoContent(file, "eng");
			assertNoContent(file, "eng+kor");
			Files.writeString(english, "corrupt");
			assertNoContent(file, "eng");
		} finally {
			Files.move(backup, english, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private void assertNoContent(String file, String lang) throws Exception {
		HttpResponse<byte[]> response = HttpSupport.get(port, "/tika/scanpdf", file, lang);
		assertEquals(204, response.statusCode());
		assertEquals(0, response.body().length);
	}

	private void assertRecognized(String text, String lang, String... expected) throws Exception {
		HttpResponse<byte[]> response = HttpSupport.get(port, "/tika/scanpdf", pdf(text), lang);
		assertEquals(200, response.statusCode());
		assertTrue(response.headers().firstValue("Content-Type").orElseThrow().toLowerCase(Locale.ROOT)
				.contains("charset=utf-8"));
		String body = HttpSupport.utf8(response).replaceAll("\\s+", "");
		for (String word : expected) {
			assertTrue(body.contains(word), body);
		}
	}

	private String pdf(String text) throws IOException {
		return PdfFixtures.imagePdf(directory.resolve("scan.pdf"), text, PdfFixtures.koreanFont()).toString();
	}
}
