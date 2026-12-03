package com.swiggy.gatewindows;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GateWindowsApplication {
    public static void main(String[] args) {
        SpringApplication.run(GateWindowsApplication.class, args);
    }
}
