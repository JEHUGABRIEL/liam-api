package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantRegistrationAdminResponse;
import com.liamgroupe.backend.pageant.dto.UpdateRegistrationStatusRequest;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/pageant/registrations")
public class ContestantRegistrationAdminController {

    private final ContestantRegistrationService registrations;

    public ContestantRegistrationAdminController(ContestantRegistrationService registrations) {
        this.registrations = registrations;
    }

    @GetMapping
    public Page<ContestantRegistrationAdminResponse> list(@RequestParam(required = false) Long editionId,
            @RequestParam(required = false) RegistrationStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return registrations.listRegistrations(editionId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }

    @GetMapping("/{id}")
    public ContestantRegistrationAdminResponse detail(@PathVariable Long id) {
        return registrations.getRegistration(id);
    }

    @PatchMapping("/{id}/status")
    public ContestantRegistrationAdminResponse updateStatus(@PathVariable Long id,
            @Valid @RequestBody UpdateRegistrationStatusRequest request) {
        return registrations.updateStatus(id, request.status(), request.rejectionReason());
    }
}
