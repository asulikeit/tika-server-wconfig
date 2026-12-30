package kr.rootuser.apache.tika.server.wconfig;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.env.Environment;

@Configuration
@PropertySource({"classpath:user.properties"})
public class ApplicationConfig {
	
	/** Resolved once per context; may be null or blank, which is rejected when OCR is requested. */
	private final String tessdata;

	public ApplicationConfig(Environment env) {
		this.tessdata = env.getProperty("parse.config.tessdata");
	}

	public String getTessdata() {
		return tessdata;
	}
	
}
