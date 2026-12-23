package com.example.invigilation;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.invigilation.mapper")
public class InvigilationApplication {

    public static void main(String[] args) {
        SpringApplication.run(InvigilationApplication.class, args);
    }
}
