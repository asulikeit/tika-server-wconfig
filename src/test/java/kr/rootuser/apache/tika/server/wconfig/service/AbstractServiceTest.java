package kr.rootuser.apache.tika.server.wconfig.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AbstractServiceTest {

	@Test
	void missingExceptionReturnsNoContent() {
		assertEquals(HttpStatus.NO_CONTENT, new AbstractService().buildResponseError(null).getStatusCode());
	}
}
