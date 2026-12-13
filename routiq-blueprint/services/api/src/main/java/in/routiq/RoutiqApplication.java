package in.routiq;

import in.routiq.config.RoutiqProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Routiq modular monolith backend.
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(RoutiqProperties.class)
public class RoutiqApplication {

    public static void main(String[] args) {
        SpringApplication.run(RoutiqApplication.class, args);
    }
}
