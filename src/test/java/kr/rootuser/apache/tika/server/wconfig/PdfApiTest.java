package kr.rootuser.apache.tika.server.wconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import kr.rootuser.apache.tika.server.wconfig.logic.PdfParser;
import kr.rootuser.apache.tika.server.wconfig.service.ParserService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PdfApiTest {

	@Value("${local.server.port}")
	int port;

	@Autowired
	ApplicationContext context;

	@Autowired
	PdfParser parser;

	@TempDir
	Path directory;

	@Test
	void contextAndLogLevels() {
		assertEquals(1, context.getBeanNamesForType(PdfParser.class).length);
		assertEquals(1, context.getBeanNamesForType(ParserService.class).length);
		Logger root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
		assertTrue(root.isInfoEnabled());
		assertFalse(root.isDebugEnabled());
		for (String name : new String[] { "kr.rootuser", "kr.rootuser.apache", ParserService.class.getName() }) {
			Logger application = LoggerFactory.getLogger(name);
			assertTrue(application.isDebugEnabled(), name);
			assertFalse(application.isTraceEnabled(), name);
		}
	}

	@Test
	void extractsKoreanTextAsUtf8RegardlessOfLanguage() throws Exception {
		String file = PdfFixtures.textPdf(directory.resolve("ko.pdf"), List.of("Hello Tika", "한글 추출 검증")).toString();
		String direct = parser.parse(file, "eng+kor");
		assertTrue(direct.contains("Hello Tika") && direct.contains("한글 추출 검증"), direct);

		for (String lang : new String[] { null, "../bad lang" }) {
			HttpResponse<byte[]> response = HttpSupport.get(port, "/tika/pdf", file, lang);
			assertEquals(200, response.statusCode());
			String type = response.headers().firstValue("Content-Type").orElseThrow().toLowerCase(Locale.ROOT);
			assertTrue(type.contains("charset=utf-8"), type);
			String body = HttpSupport.utf8(response);
			assertTrue(body.contains("Hello Tika") && body.contains("한글 추출 검증"), body);
			assertFalse(body.contains("\uFFFD"));
		}
	}

	@Test
	void extractsLongDocumentToTheEnd() throws Exception {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < 3000; i++) {
			lines.add("abcdefghij abcdefghij abcdefghij abcdefghij");
		}
		lines.add("END-OF-DOCUMENT");
		String file = PdfFixtures.textPdf(directory.resolve("long.pdf"), lines).toString();
		String text = parser.parse(file, "eng");
		assertTrue(text.length() > 100_000);
		assertTrue(text.contains("END-OF-DOCUMENT"));
	}

	@Test
	void fileErrorsReturnBadRequest() throws Exception {
		String missing = directory.resolve("missing.pdf").toString();
		for (String path : new String[] { "/tika/pdf", "/tika/scanpdf" }) {
			assertEquals(400, HttpSupport.get(port, path, missing, null).statusCode());
			assertEquals(400, HttpSupport.get(port, path, missing, "bad lang").statusCode());
			assertEquals(400, HttpSupport.get(port, path, null, null).statusCode());
		}
	}

	@Test
	void brokenPdfReturnsNoContent() throws Exception {
		Path broken = Files.writeString(directory.resolve("broken.pdf"), "%PDF-1.7\nbroken");
		HttpResponse<byte[]> response = HttpSupport.get(port, "/tika/pdf", broken.toString(), null);
		assertEquals(204, response.statusCode());
		assertEquals(0, response.body().length);
	}
}
