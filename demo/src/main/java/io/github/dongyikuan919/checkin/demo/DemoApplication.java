package io.github.dongyikuan919.checkin.demo;

import io.github.dongyikuan919.checkin.CheckInUserResolver;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class DemoApplication {
    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }

    @Bean
    CheckInUserResolver demoCheckInUserResolver() {
        return request -> "demo-user";
    }
}
