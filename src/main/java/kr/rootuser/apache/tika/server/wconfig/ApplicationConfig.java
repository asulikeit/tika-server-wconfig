package kr.rootuser.apache.tika.server.wconfig;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.env.Environment;

@Configuration
@PropertySource({"classpath:user.properties"})
public class ApplicationConfig {
	
	private final Environment env;

	public ApplicationConfig(Environment env) {
		this.env = env;
	}

	public String getTessdata() {
		return env.getProperty("parse.config.tessdata");
	}
	
}
