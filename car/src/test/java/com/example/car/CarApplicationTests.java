package com.example.car;

import com.example.car.entities.Client;
import com.example.car.services.CarService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
class CarApplicationTests {
    @Autowired
    CarService service;
    @MockBean
    RestTemplate restTemplate;

    @Test
    void returnsCarsWithClients() {
        when(restTemplate.getForEntity("http://localhost:8888/SERVICE-CLIENT/api/client", Client[].class))
                .thenReturn(ResponseEntity.ok(new Client[]{new Client(1L,"Amine",23), new Client(2L,"Amal",22)}));
        assertThat(service.findAll()).hasSize(2)
                .allMatch(car -> car.getClient() != null);
    }
    @Test
    void returnsOneCar() throws Exception {
        when(restTemplate.getForObject("http://localhost:8888/SERVICE-CLIENT/api/client/1", Client.class))
                .thenReturn(new Client(1L,"Amine",23));
        assertThat(service.findById(1L).getBrand()).isEqualTo("Toyota");
    }
}
