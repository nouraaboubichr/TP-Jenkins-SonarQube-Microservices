package com.example.client;

import com.example.client.services.ClientService;
import com.example.client.entities.Client;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ClientApplicationTests {
    @Autowired
    ClientService service;

    @Test
    void contextLoads() {
        assertThat(service.findAll()).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void savesClient() {
        service.addClient(new Client(null, "Test TP", 22f));
        assertThat(service.findAll()).anyMatch(c -> "Test TP".equals(c.getNom()));
    }
}
