package kr.rootuser.apache.tika.server.wconfig;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class HttpSupport {

	private static final HttpClient CLIENT = HttpClient.newHttpClient();

	private HttpSupport() {
	}

	/** A null value omits the parameter. */
	public static HttpResponse<byte[]> get(int port, String path, String file, String lang)
			throws IOException, InterruptedException {
		StringBuilder url = new StringBuilder("http://localhost:" + port + path + "?x=1");
		if (file != null) {
			url.append("&file=").append(URLEncoder.encode(file, StandardCharsets.UTF_8));
		}
		if (lang != null) {
			url.append("&lang=").append(URLEncoder.encode(lang, StandardCharsets.UTF_8));
		}
		return CLIENT.send(HttpRequest.newBuilder(URI.create(url.toString())).build(),
				HttpResponse.BodyHandlers.ofByteArray());
	}

	/** Strict decoding: fails on malformed input. */
	public static String utf8(HttpResponse<byte[]> response) throws IOException {
		return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(response.body())).toString();
	}
}
