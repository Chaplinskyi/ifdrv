package ua.ifdrive;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class IfDriveApplication {

	public static void main(String[] args) {
		SpringApplication.run(IfDriveApplication.class, args);
	}

}
