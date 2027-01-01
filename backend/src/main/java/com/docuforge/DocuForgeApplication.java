package com.docuforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the DocuForge conversion service. */
@SpringBootApplication
public class DocuForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocuForgeApplication.class, args);
    }
}
