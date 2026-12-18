package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.fixtures.GoldenFixtures;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class MetaController {

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "obs-interest-engine", "timestamp", Instant.now().toString());
    }

    @GetMapping(value = "/meta/openapi.yaml", produces = "application/yaml")
    public ResponseEntity<String> contract() throws IOException {
        String yaml = new String(new ClassPathResource("openapi.yaml").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/yaml")).body(yaml);
    }

    @GetMapping("/scenarios")
    public Map<String, Object> scenarios() {
        List<GoldenFixtures.Scenario> scenarios = GoldenFixtures.scenarios();
        return Map.of("count", scenarios.size(), "scenarios", scenarios);
    }

    @GetMapping("/scenarios/{scenarioId}")
    public GoldenFixtures.Scenario scenario(@PathVariable String scenarioId) {
        return GoldenFixtures.scenario(scenarioId);
    }
}
