package com.example.backendgigsapp.steps;

import com.example.backendgigsapp.AbstractPostgresIntegrationTest;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(RecordingEmailSender.class)
public class CucumberSpringConfiguration extends AbstractPostgresIntegrationTest {
}
