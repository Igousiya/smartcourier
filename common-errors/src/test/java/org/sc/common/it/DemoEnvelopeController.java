package org.sc.common.it;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class DemoEnvelopeController {
    @GetMapping("/api/demo")
    public Map<String, String> demo() {
        return Map.of("hello", "world");
    }
}
