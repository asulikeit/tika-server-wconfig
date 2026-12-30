package kr.rootuser.apache.tika.server.wconfig.logic.impl;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.apache.tika.exception.TikaException;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.apache.tika.parser.ocr.TesseractOCRParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Creates a Tesseract parser for a single request. */
@Component
public class OcrParserFactory {

	private static final Logger LOG = LoggerFactory.getLogger(OcrParserFactory.class);

	public boolean isAvailable() {
		try {
			Process process = new ProcessBuilder("tesseract", "--version")
					.redirectOutput(ProcessBuilder.Redirect.DISCARD)
					.redirectError(ProcessBuilder.Redirect.DISCARD)
					.start();
			if (!process.waitFor(10, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				return false;
			}
			return process.exitValue() == 0;
		} catch (IOException e) {
			LOG.error("cannot execute tesseract", e);
			return false;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	public Parser create(String language, Path tessdata) throws TikaServerException {
		return create(language, tessdata, null);
	}

	/** Treats the page as one block of text, for pages where automatic segmentation finds nothing. */
	public Parser createSingleBlock(String language, Path tessdata) throws TikaServerException {
		return create(language, tessdata, "6");
	}

	private Parser create(String language, Path tessdata, String pageSegMode) throws TikaServerException {
		try {
			TesseractOCRConfig config = newConfig();
			if (pageSegMode != null) {
				config.setPageSegMode(pageSegMode);
			}
			config.setLanguage(language);
			config.setTessdataPath(tessdata.toString());
			config.setMaxFileSizeToOcr(Integer.MAX_VALUE);
			return newParser(config);
		} catch (IllegalArgumentException | TikaException e) {
			LOG.error("OCR configuration failed", e);
			throw new TikaServerException(TikaServerException.ErrorType.OCR_CONFIGURATION,
					"OCR configuration failed", e);
		}
	}

	protected TesseractOCRConfig newConfig() {
		return new TesseractOCRConfig();
	}

	protected Parser newParser(TesseractOCRConfig config) throws TikaException {
		return new TesseractOCRParser(config);
	}
}
