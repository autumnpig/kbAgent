package com.kbagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class KbAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(KbAgentApplication.class, args);
    }
}
