package dev.jidnesh.arp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

// Authentication is JWT-only, so Spring's default in-memory user (and its logged password) is not wanted.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class ArpApplication {

    public static void main(String[] args) {
        SpringApplication.run(ArpApplication.class, args);
    }
}
