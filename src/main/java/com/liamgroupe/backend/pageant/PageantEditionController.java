package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantPublicResponse;
import com.liamgroupe.backend.pageant.dto.PageantEditionPublicResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pageant/editions")
public class PageantEditionController {

    private final PageantEditionService editions;
    private final ContestantRegistrationService registrations;

    public PageantEditionController(PageantEditionService editions, ContestantRegistrationService registrations) {
        this.editions = editions;
        this.registrations = registrations;
    }

    @GetMapping("/current")
    public PageantEditionPublicResponse current() {
        return editions.getCurrentOpenEdition();
    }

    @GetMapping("/current/contestants")
    public List<ContestantPublicResponse> currentContestants() {
        return registrations.getApprovedContestantsForCurrentEdition();
    }
}
