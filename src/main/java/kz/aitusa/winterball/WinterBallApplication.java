package kz.aitusa.winterball;

import kz.aitusa.winterball.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class WinterBallApplication {

    public static void main(String[] args) {
        SpringApplication.run(WinterBallApplication.class, args);
    }
}
