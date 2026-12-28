package kr.rootuser.apache.tika.server.wconfig.service;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import kr.rootuser.apache.tika.server.wconfig.logic.impl.TikaServerException;

public class AbstractService {

	protected static final String ENG_KOR = "eng+kor";
	protected static final String LANG = "lang";

	protected ResponseEntity<String> buildResponse(String content) {
		return ResponseEntity.ok()
				.contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
				.body(content);
	}

	protected ResponseEntity<String> buildResponseError(TikaServerException e) {
		if (e == null || e.getType() != TikaServerException.ErrorType.FILE_OPEN) {
			return new ResponseEntity<String>(HttpStatus.NO_CONTENT);
		} else {
			return new ResponseEntity<String>(HttpStatus.BAD_REQUEST);
		}
	}
}
