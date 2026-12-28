package com.example.backendgigsapp.steps;

import com.example.backendgigsapp.AbstractPostgresIntegrationTest;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({RecordingEmailSender.class, FakeStripe.class})
public class CucumberSpringConfiguration extends AbstractPostgresIntegrationTest {

    @DynamicPropertySource
    static void registerStripe(DynamicPropertyRegistry registry) {
        registry.add("billing.api-base", FakeStripe::address);
    }
}
