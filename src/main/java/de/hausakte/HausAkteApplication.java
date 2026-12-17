package de.hausakte;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class HausAkteApplication {

    public static void main(String[] args) {
        SpringApplication.run(HausAkteApplication.class, args);
    }
}
