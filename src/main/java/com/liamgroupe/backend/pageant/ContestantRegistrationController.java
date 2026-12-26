package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantRegistrationRequest;
import com.liamgroupe.backend.pageant.dto.ContestantRegistrationResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pageant")
public class ContestantRegistrationController {

    private final ContestantRegistrationService registrations;

    public ContestantRegistrationController(ContestantRegistrationService registrations) {
        this.registrations = registrations;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ContestantRegistrationResponse register(@Valid @RequestBody ContestantRegistrationRequest request) {
        return registrations.register(request);
    }
}
