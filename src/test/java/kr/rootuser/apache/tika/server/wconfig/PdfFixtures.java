package kr.rootuser.apache.tika.server.wconfig;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;

public final class PdfFixtures {

	private static final int LINES_PER_PAGE = 60;

	private PdfFixtures() {
	}

	/** Optional redistributable Korean font (test resource). */
	private static final String FONT_RESOURCE = "/fonts/NanumGothic-Regular.ttf";

	/** The bundled font if present, otherwise an installed font that can show Korean. */
	public static Font koreanFont() throws IOException {
		try (InputStream data = PdfFixtures.class.getResourceAsStream(FONT_RESOURCE)) {
			if (data != null) {
				return Font.createFont(Font.TRUETYPE_FONT, data);
			}
		} catch (FontFormatException e) {
			throw new IOException("invalid font: " + FONT_RESOURCE, e);
		}
		return Arrays.stream(GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts())
				.filter(candidate -> candidate.canDisplayUpTo("안녕하세요대한민국HELLO") == -1)
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("a Korean font is required"));
	}

	private static Path embeddedTextPdf(Path file, List<String> lines, InputStream fontData) throws IOException {
		try (PDDocument document = new PDDocument()) {
			PDType0Font font = PDType0Font.load(document, fontData);
			for (int from = 0; from < lines.size(); from += LINES_PER_PAGE) {
				PDPage page = new PDPage(PDRectangle.A4);
				document.addPage(page);
				try (PDPageContentStream content = new PDPageContentStream(document, page)) {
					content.beginText();
					content.setFont(font, 10);
					content.setLeading(12);
					content.newLineAtOffset(20, 800);
					for (String line : lines.subList(from, Math.min(lines.size(), from + LINES_PER_PAGE))) {
						content.showText(line);
						content.newLine();
					}
					content.endText();
				}
			}
			document.save(file.toFile());
		}
		return file;
	}

	/**
	 * Text-layer PDF. Embeds the bundled font if present; otherwise writes a
	 * ToUnicode map only, so extraction needs no installed font.
	 */
	public static Path textPdf(Path file, List<String> lines) throws IOException {
		try (InputStream font = PdfFixtures.class.getResourceAsStream(FONT_RESOURCE)) {
			if (font != null) {
				return embeddedTextPdf(file, lines, font);
			}
		}
		int pages = (lines.size() + LINES_PER_PAGE - 1) / LINES_PER_PAGE;
		List<String> objects = new ArrayList<>();
		StringBuilder kids = new StringBuilder();
		for (int i = 0; i < pages; i++) {
			kids.append(7 + i * 2).append(" 0 R ");
		}
		objects.add("<< /Type /Catalog /Pages 2 0 R >>");
		objects.add("<< /Type /Pages /Count " + pages + " /Kids [" + kids + "] >>");
		objects.add("<< /Type /Font /Subtype /Type0 /BaseFont /TestFont /Encoding /Identity-H"
				+ " /DescendantFonts [4 0 R] /ToUnicode 6 0 R >>");
		objects.add("<< /Type /Font /Subtype /CIDFontType0 /BaseFont /TestFont /CIDSystemInfo"
				+ " << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /FontDescriptor 5 0 R /DW 1000 >>");
		objects.add("<< /Type /FontDescriptor /FontName /TestFont /Flags 4 /FontBBox [0 -200 1000 900]"
				+ " /ItalicAngle 0 /Ascent 900 /Descent -200 /CapHeight 700 /StemV 80 >>");
		objects.add(stream(toUnicode(lines)));
		for (int page = 0; page < pages; page++) {
			objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842]"
					+ " /Resources << /Font << /F1 3 0 R >> >> /Contents " + (8 + page * 2) + " 0 R >>");
			StringBuilder content = new StringBuilder("BT /F1 10 Tf 20 800 Td\n");
			int end = Math.min(lines.size(), (page + 1) * LINES_PER_PAGE);
			for (String line : lines.subList(page * LINES_PER_PAGE, end)) {
				content.append('<');
				line.chars().forEach(c -> content.append(hex(c)));
				content.append("> Tj 0 -12 Td\n");
			}
			objects.add(stream(content.append("ET").toString()));
		}

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		write(out, "%PDF-1.7\n");
		List<Integer> offsets = new ArrayList<>();
		for (int i = 0; i < objects.size(); i++) {
			offsets.add(out.size());
			write(out, (i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n");
		}
		int xref = out.size();
		write(out, "xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
		for (int offset : offsets) {
			write(out, String.format(Locale.ROOT, "%010d 00000 n \n", offset));
		}
		write(out, "trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
		return Files.write(file, out.toByteArray());
	}

	/** Image-only PDF without any text layer. */
	public static Path imagePdf(Path file, String text, Font font) throws IOException {
		BufferedImage image = new BufferedImage(2480, 900, BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = image.createGraphics();
		graphics.setColor(Color.WHITE);
		graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
		graphics.setColor(Color.BLACK);
		graphics.setFont(font.deriveFont(130f));
		graphics.drawString(text, 120, 450);
		graphics.dispose();
		try (PDDocument document = new PDDocument()) {
			PDPage page = new PDPage(new PDRectangle(595, 216));
			document.addPage(page);
			try (PDPageContentStream content = new PDPageContentStream(document, page)) {
				content.drawImage(LosslessFactory.createFromImage(document, image), 0, 0, 595, 216);
			}
			document.save(file.toFile());
		}
		return file;
	}

	private static String toUnicode(List<String> lines) {
		List<Integer> characters = String.join("", lines).chars().distinct().boxed().toList();
		StringBuilder map = new StringBuilder("/CIDInit /ProcSet findresource begin 12 dict begin begincmap\n"
				+ "/CMapName /Test def /CMapType 2 def\n1 begincodespacerange <0000> <FFFF> endcodespacerange\n");
		for (int from = 0; from < characters.size(); from += 100) {
			List<Integer> part = characters.subList(from, Math.min(from + 100, characters.size()));
			map.append(part.size()).append(" beginbfchar\n");
			part.forEach(c -> map.append('<').append(hex(c)).append("> <").append(hex(c)).append(">\n"));
			map.append("endbfchar\n");
		}
		return map.append("endcmap CMapName currentdict /CMap defineresource pop end end").toString();
	}

	private static String hex(int character) {
		return String.format(Locale.ROOT, "%04X", character);
	}

	private static String stream(String data) {
		return "<< /Length " + data.length() + " >>\nstream\n" + data + "\nendstream";
	}

	private static void write(ByteArrayOutputStream out, String value) {
		out.writeBytes(value.getBytes(StandardCharsets.US_ASCII));
	}
}
