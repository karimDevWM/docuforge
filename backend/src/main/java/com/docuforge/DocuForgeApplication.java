package com.docuforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point for the DocuForge conversion service. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DocuForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocuForgeApplication.class, args);
    }
}
