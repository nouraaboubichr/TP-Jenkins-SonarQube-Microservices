package com.example.car;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.CommandLineRunner;
import com.example.car.entities.Car;
import com.example.car.repositories.CarRepository;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
public class CarApplication {

    public static void main(String[] args) {
        SpringApplication.run(CarApplication.class, args);
    }

    @Bean
    CommandLineRunner initializeDatabase(CarRepository repository) {
        return args -> {
            if (repository.count() != 0) return;
            repository.save(new Car(null, "Toyota", "Yaris", "A-12345", 1L));
            repository.save(new Car(null, "Renault", "Clio", "B-67890", 2L));
        };
    }

    @Bean
    public RestTemplate restTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5000);
        requestFactory.setReadTimeout(5000);
        restTemplate.setRequestFactory(requestFactory);

        return restTemplate;
    }
}
