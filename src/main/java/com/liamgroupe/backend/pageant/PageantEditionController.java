package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.PageantEditionPublicResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pageant/editions")
public class PageantEditionController {

    private final PageantEditionService editions;

    public PageantEditionController(PageantEditionService editions) {
        this.editions = editions;
    }

    @GetMapping("/current")
    public PageantEditionPublicResponse current() {
        return editions.getCurrentOpenEdition();
    }
}
