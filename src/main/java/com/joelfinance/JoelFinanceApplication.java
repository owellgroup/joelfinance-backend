package com.joelfinance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JoelFinanceApplication {
    public static void main(String[] args) {
        SpringApplication.run(JoelFinanceApplication.class, args);
    }
}
