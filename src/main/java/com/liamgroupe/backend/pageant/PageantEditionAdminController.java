package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.CreateEditionRequest;
import com.liamgroupe.backend.pageant.dto.PageantEditionAdminResponse;
import com.liamgroupe.backend.pageant.dto.UpdateEditionRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/pageant/editions")
public class PageantEditionAdminController {

    private final PageantEditionService editions;

    public PageantEditionAdminController(PageantEditionService editions) {
        this.editions = editions;
    }

    @GetMapping
    public Page<PageantEditionAdminResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return editions.listEditions(page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PageantEditionAdminResponse create(@Valid @RequestBody CreateEditionRequest request) {
        return editions.createEdition(request);
    }

    @PutMapping("/{id}")
    public PageantEditionAdminResponse update(@PathVariable Long id,
            @Valid @RequestBody UpdateEditionRequest request) {
        return editions.updateEdition(id, request);
    }

    @PatchMapping("/{id}/open")
    public PageantEditionAdminResponse open(@PathVariable Long id) {
        return editions.openEdition(id);
    }

    @PatchMapping("/{id}/close")
    public PageantEditionAdminResponse close(@PathVariable Long id) {
        return editions.closeEdition(id);
    }
}
