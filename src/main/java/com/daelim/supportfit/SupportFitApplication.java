package com.daelim.supportfit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SupportFitApplication {

    public static void main(String[] args) {
        SpringApplication.run(SupportFitApplication.class, args);
    }

}
