package com.guardrail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main Spring Boot application class for the Guardrail Core Engine.
 * This application provides database schema and API evolution guardrail capabilities.
 */
@SpringBootApplication
public class GuardrailApplication {

    private static final Logger logger = LoggerFactory.getLogger(GuardrailApplication.class);

    public static void main(String[] args) {
        logger.info("Starting Guardrail Core Engine Application...");
        SpringApplication.run(GuardrailApplication.class, args);
        logger.info("Guardrail Core Engine Application started successfully");
    }
}

// Made with Bob
