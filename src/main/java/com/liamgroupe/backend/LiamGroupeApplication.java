package com.liamgroupe.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LiamGroupeApplication {

    public static void main(String[] args) {
        SpringApplication.run(LiamGroupeApplication.class, args);
    }
}
