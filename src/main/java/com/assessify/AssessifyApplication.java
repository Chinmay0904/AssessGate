package com.assessify;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of Assessify, a role-based assessment and auto-grading engine.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class AssessifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(AssessifyApplication.class, args);
    }
}
