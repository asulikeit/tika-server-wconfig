package kr.rootuser.apache.tika.server.wconfig.logic.impl;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.apache.tika.parser.pdf.OcrConfig;
import org.apache.tika.parser.pdf.PDFParser;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.tika.sax.ContentHandlerDecorator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import kr.rootuser.apache.tika.server.wconfig.ApplicationConfig;
import kr.rootuser.apache.tika.server.wconfig.ParserConstants;
import kr.rootuser.apache.tika.server.wconfig.logic.PdfParser;

@Component
public class TikaPdfParser implements PdfParser {
	
	private static final Logger LOG = LoggerFactory.getLogger(TikaPdfParser.class);

	private final ApplicationConfig config;
	private final TessdataValidator validator;
	private final OcrParserFactory ocrFactory;
	private final Parser textParser = new AutoDetectParser();

	public TikaPdfParser(ApplicationConfig config, TessdataValidator validator, OcrParserFactory ocrFactory) {
		this.config = config;
		this.validator = validator;
		this.ocrFactory = ocrFactory;
	}

	@Override
	public String parseScan(String filePath, String language) throws TikaServerException {
		try (InputStream in = openFile(filePath)) {
			return extractOcr(in, filePath, language);
		} catch (IOException e) {
			throw failure(TikaServerException.ErrorType.PDF_PARSE, filePath, e);
		}
	}

	@Override
	public String parse(String filePath, String language) throws TikaServerException {
		try (InputStream in = openFile(filePath)) {
			return extractText(in, filePath);
		} catch (IOException e) {
			throw failure(TikaServerException.ErrorType.PDF_PARSE, filePath, e);
		}
	}

	protected InputStream openFile(String filePath) throws TikaServerException {
		try {
			return new FileInputStream(filePath);
		} catch (FileNotFoundException e) {
			LOG.error("{} : {}", ParserConstants.FILE_NOTFOUND, filePath, e);
			throw new TikaServerException(TikaServerException.ErrorType.FILE_OPEN, ParserConstants.FILE_NOTFOUND, e);
		}
	}

	private String extractText(InputStream in, String filePath) throws TikaServerException {
		BodyContentHandler handler = new BodyContentHandler(Integer.MAX_VALUE);
		PDFParserConfig pdfConfig = new PDFParserConfig();
		pdfConfig.setOcr(ocrStrategy(OcrConfig.Strategy.NO_OCR));
		pdfConfig.setExtractInlineImages(false);
		TesseractOCRConfig noOcr = new TesseractOCRConfig();
		noOcr.setSkipOcr(true);

		ParseContext context = new ParseContext();
		context.set(Parser.class, textParser);
		context.set(PDFParserConfig.class, pdfConfig);
		context.set(TesseractOCRConfig.class, noOcr);

		try (TikaInputStream stream = TikaInputStream.get(in)) {
			textParser.parse(stream, handler, new Metadata(), context);
		} catch (IOException | SAXException | TikaException e) {
			throw failure(TikaServerException.ErrorType.PDF_PARSE, filePath, e);
		}
		return handler.toString();
	}

	private String extractOcr(InputStream in, String filePath, String language) throws TikaServerException {
		Path tessdata = validator.validate(config.getTessdata(), language);
		if (!ocrFactory.isAvailable()) {
			LOG.error("Tesseract is not executable : {}", filePath);
			throw new TikaServerException(TikaServerException.ErrorType.OCR_EXECUTION, ParserConstants.FAIL_PARSE);
		}
		RecordingParser ocrParser = new RecordingParser(ocrFactory.create(language, tessdata),
				ocrFactory.createSingleBlock(language, tessdata));

		PDFParserConfig pdfConfig = new PDFParserConfig();
		pdfConfig.setOcr(ocrStrategy(OcrConfig.Strategy.OCR_ONLY));
		pdfConfig.setExtractInlineImages(false);
		pdfConfig.setCatchIntermediateIOExceptions(false);

		ParseContext context = new ParseContext();
		context.set(Parser.class, ocrParser);
		context.set(PDFParserConfig.class, pdfConfig);

		BodyContentHandler handler = new BodyContentHandler(Integer.MAX_VALUE);
		Metadata metadata = new Metadata();
		try (TikaInputStream stream = TikaInputStream.get(in)) {
			new PDFParser().parse(stream, handler, metadata, context);
		} catch (IOException | SAXException | TikaException e) {
			throw failure(ocrParser.failed ? TikaServerException.ErrorType.OCR_EXECUTION
					: TikaServerException.ErrorType.PDF_PARSE, filePath, e);
		}
		// Tika may record OCR errors without throwing, or skip OCR altogether
		if (ocrParser.failed || (!ocrParser.invoked && !"0".equals(metadata.get("xmpTPg:NPages")))) {
			LOG.error("OCR did not complete : {}", filePath);
			throw new TikaServerException(TikaServerException.ErrorType.OCR_EXECUTION, ParserConstants.FAIL_PARSE);
		}
		return handler.toString();
	}

	private static OcrConfig ocrStrategy(OcrConfig.Strategy strategy) {
		OcrConfig ocr = new OcrConfig();
		ocr.setStrategy(strategy);
		return ocr;
	}

	private TikaServerException failure(TikaServerException.ErrorType type, String filePath, Exception cause) {
		LOG.error("{} : {}", ParserConstants.FAIL_PARSE, filePath, cause);
		return new TikaServerException(type, ParserConstants.FAIL_PARSE, cause);
	}

	/** Passes events through and remembers whether any visible text was written. */
	private static final class TextDetector extends ContentHandlerDecorator {

		private boolean found;

		private TextDetector(ContentHandler handler) {
			super(handler);
		}

		@Override
		public void characters(char[] ch, int start, int length) throws SAXException {
			for (int i = start; !found && i < start + length; i++) {
				found = !Character.isWhitespace(ch[i]);
			}
			super.characters(ch, start, length);
		}
	}

	/** Per-request wrapper that remembers whether OCR ran and whether it failed. */
	private static final class RecordingParser implements Parser {

		private static final long serialVersionUID = 1L;

		private final Parser delegate;
		private final Parser fallback;
		private volatile boolean invoked;
		private volatile boolean failed;

		private RecordingParser(Parser delegate, Parser fallback) {
			this.delegate = delegate;
			this.fallback = fallback;
		}

		/**
		 * The PDF parser picks an engine by the rendered image type, which the OCR engine may not declare
		 * under that name. This wrapper only ever receives rendered pages, so it always covers them.
		 */
		@Override
		public Set<MediaType> getSupportedTypes(ParseContext context) {
			Set<MediaType> declared = delegate.getSupportedTypes(context);
			if (!declared.contains(MediaType.image("png")) && !declared.contains(MediaType.image("ocr-png"))) {
				LOG.error("OCR parser {} does not declare PNG support : {}", delegate.getClass().getName(), declared);
			}
			Set<MediaType> types = new HashSet<>(declared);
			for (String subtype : new String[] { "png", "jpeg", "tiff" }) {
				types.add(MediaType.image(subtype));
				types.add(MediaType.image("ocr-" + subtype));
			}
			for (MediaType type : declared) {
				if ("image".equals(type.getType()) && type.getSubtype().startsWith("ocr-")) {
					types.add(MediaType.image(type.getSubtype().substring("ocr-".length())));
				}
			}
			return types;
		}

		@Override
		public void parse(TikaInputStream stream, ContentHandler handler, Metadata metadata, ParseContext context)
				throws IOException, SAXException, TikaException {
			invoked = true;
			try {
				// spool the page image first so that it can be read a second time
				Path image = stream.getPath();
				TextDetector detector = new TextDetector(handler);
				delegate.parse(stream, detector, metadata, context);
				if (!detector.found) {
					LOG.warn("OCR returned no text, retrying the page as a single block");
					try (TikaInputStream again = TikaInputStream.get(image)) {
						fallback.parse(again, handler, metadata, context);
					}
				}
			} catch (IOException | SAXException | TikaException | RuntimeException e) {
				failed = true;
				throw e;
			}
		}
	}
}
