package com.troncalpathfinder;

import java.util.Arrays;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class PathfinderApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(PathfinderApplication.class);
        if (Arrays.asList(args).contains("import")) {
            application.setWebApplicationType(WebApplicationType.NONE);
        }
        application.run(args);
    }
}
