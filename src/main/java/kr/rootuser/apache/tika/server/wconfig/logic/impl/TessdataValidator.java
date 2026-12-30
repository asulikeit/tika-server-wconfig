package kr.rootuser.apache.tika.server.wconfig.logic.impl;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Validates the OCR language value and its traineddata files before OCR runs. */
@Component
public class TessdataValidator {

	private static final Logger LOG = LoggerFactory.getLogger(TessdataValidator.class);
	private static final Pattern LANGUAGE = Pattern.compile("[A-Za-z0-9_]+");

	public Path validate(String tessdata, String language) throws TikaServerException {
		if (language == null) {
			throw invalid("invalid OCR language", null);
		}
		String[] languages = language.split("\\+", -1);
		for (String item : languages) {
			if (!LANGUAGE.matcher(item).matches()) {
				throw invalid("invalid OCR language", null);
			}
		}
		if (tessdata == null || tessdata.isBlank()) {
			throw invalid("tessdata path is empty", null);
		}
		Path directory;
		try {
			directory = Path.of(tessdata);
		} catch (InvalidPathException e) {
			throw invalid("tessdata path is invalid", e);
		}
		if (!Files.isDirectory(directory) || !isReadable(directory)) {
			throw invalid("tessdata is not a readable directory: " + directory, null);
		}
		for (String item : languages) {
			Path data = directory.resolve(item + ".traineddata");
			if (!Files.isRegularFile(data) || !isReadable(data)) {
				throw invalid("language data is not available: " + data, null);
			}
		}
		return directory;
	}

	protected boolean isReadable(Path path) {
		return Files.isReadable(path);
	}

	private TikaServerException invalid(String reason, Exception cause) {
		LOG.error("OCR configuration failed : {}", reason, cause);
		return new TikaServerException(TikaServerException.ErrorType.OCR_CONFIGURATION, reason, cause);
	}
}
