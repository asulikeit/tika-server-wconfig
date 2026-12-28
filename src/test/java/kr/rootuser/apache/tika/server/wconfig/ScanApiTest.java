package kr.rootuser.apache.tika.server.wconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Font;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.sax.XHTMLContentHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import kr.rootuser.apache.tika.server.wconfig.logic.impl.OcrParserFactory;

/** REST contract of the OCR endpoint with the Tesseract boundary replaced. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ScanApiTest {

	@TempDir
	static Path tessdata;

	@TempDir
	Path directory;

	@Value("${local.server.port}")
	int port;

	@MockitoBean
	OcrParserFactory factory;

	String file;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("parse.config.tessdata", () -> tessdata.toString());
	}

	@BeforeEach
	void setUp() throws Exception {
		for (String language : new String[] { "eng", "kor" }) {
			Files.writeString(tessdata.resolve(language + ".traineddata"), "test");
		}
		file = PdfFixtures.imagePdf(directory.resolve("scan.pdf"), "scan", new Font(Font.DIALOG, Font.PLAIN, 12))
				.toString();
		when(factory.isAvailable()).thenReturn(true);
		when(factory.create(any(), any())).thenAnswer(call -> new StubParser(call.getArgument(0), false));
	}

	@Test
	void bindsLanguageAndTessdata() throws Exception {
		String[][] cases = { { null, "eng+kor" }, { "", "eng+kor" }, { "kor", "kor" }, { "eng+kor", "eng+kor" } };
		for (String[] item : cases) {
			HttpResponse<byte[]> response = scan(item[0]);
			assertEquals(200, response.statusCode());
			assertTrue(HttpSupport.utf8(response).contains("[" + item[1] + "]"));
		}
		verify(factory).create("kor", tessdata);
	}

	@Test
	void invalidLanguageOrMissingDataSkipsOcr() throws Exception {
		Files.createDirectory(directory.resolve("unused"));
		for (String lang : new String[] { "eng kor", " ", "+eng", "eng+", "eng++kor", "../eng", "eng/kor", "eng$",
				"fra", "eng+fra" }) {
			assertNoContent(scan(lang));
		}
		Files.createDirectories(tessdata.resolve("dir.traineddata"));
		assertNoContent(scan("eng+dir"));
		verify(factory, never()).create(any(), any());
	}

	@Test
	void unavailableTesseractReturnsNoContent() throws Exception {
		when(factory.isAvailable()).thenReturn(false);
		assertNoContent(scan("eng"));
	}

	@Test
	void failedOcrReturnsNoContent() throws Exception {
		when(factory.create(any(), any())).thenReturn(new StubParser("eng", true));
		assertNoContent(scan("eng"));
	}

	@Test
	void concurrentRequestsKeepTheirLanguage() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
			List<Callable<String>> tasks = new ArrayList<>();
			for (int i = 0; i < 12; i++) {
				String lang = i % 2 == 0 ? "eng" : "kor";
				tasks.add(() -> {
					String body = HttpSupport.utf8(scan(lang));
					assertTrue(body.contains("[" + lang + "]"), body);
					return body;
				});
			}
			for (Future<String> result : executor.invokeAll(tasks)) {
				result.get();
			}
		}
	}

	private HttpResponse<byte[]> scan(String lang) throws IOException, InterruptedException {
		return HttpSupport.get(port, "/tika/scanpdf", file, lang);
	}

	private static void assertNoContent(HttpResponse<byte[]> response) {
		assertEquals(204, response.statusCode());
		assertEquals(0, response.body().length);
	}

	private static final class StubParser implements Parser {

		private static final long serialVersionUID = 1L;

		private final String language;
		private final boolean fail;

		private StubParser(String language, boolean fail) {
			this.language = language;
			this.fail = fail;
		}

		@Override
		public Set<MediaType> getSupportedTypes(ParseContext context) {
			return Set.of(MediaType.image("ocr-png"), MediaType.image("ocr-jpeg"), MediaType.image("ocr-tiff"),
					MediaType.image("png"), MediaType.image("jpeg"), MediaType.image("tiff"));
		}

		@Override
		public void parse(TikaInputStream stream, ContentHandler handler, Metadata metadata, ParseContext context)
				throws IOException, SAXException, TikaException {
			if (fail) {
				throw new TikaException("OCR failed");
			}
			// Like TesseractOCRParser, emit a whole XHTML document: only its body is kept.
			XHTMLContentHandler xhtml = new XHTMLContentHandler(handler, metadata, context);
			xhtml.startDocument();
			xhtml.characters("[" + language + "]");
			xhtml.endDocument();
		}
	}
}
