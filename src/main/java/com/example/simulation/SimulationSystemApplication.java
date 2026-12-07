package com.example.simulation;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.simulation.repository")
public class SimulationSystemApplication {
    public static void main(String[] args) {
        SpringApplication.run(SimulationSystemApplication.class, args);
    }
}
