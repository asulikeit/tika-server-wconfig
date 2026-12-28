package kr.rootuser.apache.tika.server.wconfig.logic.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OcrComponentsTest {

	@TempDir
	Path directory;

	@Test
	void unreadableOrInvalidTessdataIsRejected() throws Exception {
		Files.writeString(directory.resolve("eng.traineddata"), "test");
		TessdataValidator unreadable = new TessdataValidator() {
			@Override
			protected boolean isReadable(Path path) {
				return !path.toString().endsWith(".traineddata");
			}
		};
		assertThrows(TikaServerException.class, () -> unreadable.validate(directory.toString(), "eng"));
		TessdataValidator validator = new TessdataValidator();
		assertEquals(directory, validator.validate(directory.toString(), "eng"));
		assertThrows(TikaServerException.class, () -> validator.validate("", "eng"));
		assertThrows(TikaServerException.class,
				() -> validator.validate(directory.resolve("none").toString(), "eng"));
	}

	@Test
	void nullLanguageIsConfigurationFailure() {
		TikaServerException e = assertThrows(TikaServerException.class,
				() -> new TessdataValidator().validate(directory.toString(), null));
		assertEquals(TikaServerException.ErrorType.OCR_CONFIGURATION, e.getType());
	}

	@Test
	void passesSettingsToOcrConfig() throws Exception {
		TesseractOCRConfig config = mock(TesseractOCRConfig.class);
		Parser parser = mock(Parser.class);
		assertSame(parser, factory(config, parser).create("eng+kor", directory));
		verify(config).setLanguage("eng+kor");
		verify(config).setTessdataPath(directory.toString());
	}

	@Test
	void rejectedSettingKeepsCause() {
		TesseractOCRConfig config = mock(TesseractOCRConfig.class);
		IllegalArgumentException cause = new IllegalArgumentException("rejected");
		doThrow(cause).when(config).setLanguage("eng");
		TikaServerException e = assertThrows(TikaServerException.class,
				() -> factory(config, mock(Parser.class)).create("eng", directory));
		assertEquals(TikaServerException.ErrorType.OCR_CONFIGURATION, e.getType());
		assertSame(cause, e.getCause());
	}

	@Test
	void closesInputOnSuccessAndFailure() throws Exception {
		for (String content : new String[] { "plain text", "%PDF-1.7\nbroken" }) {
			AtomicBoolean closed = new AtomicBoolean();
			TikaPdfParser parser = new TikaPdfParser(null, null, null) {
				@Override
				protected InputStream openFile(String filePath) {
					return new ByteArrayInputStream(content.getBytes(StandardCharsets.US_ASCII)) {
						@Override
						public void close() throws IOException {
							closed.set(true);
							super.close();
						}
					};
				}
			};
			try {
				parser.parse("test", "eng");
			} catch (TikaServerException e) {
				assertEquals(TikaServerException.ErrorType.PDF_PARSE, e.getType());
			}
			assertTrue(closed.get());
		}
	}

	private static OcrParserFactory factory(TesseractOCRConfig config, Parser parser) {
		return new OcrParserFactory() {
			@Override
			protected TesseractOCRConfig newConfig() {
				return config;
			}

			@Override
			protected Parser newParser(TesseractOCRConfig ignored) {
				return parser;
			}
		};
	}
}
