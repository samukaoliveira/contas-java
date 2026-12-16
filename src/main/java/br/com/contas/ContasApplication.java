package br.com.contas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude=org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration.class)
public class ContasApplication {
    public static void main(String[] args) {
        SpringApplication.run(ContasApplication.class, args);
    }
}
