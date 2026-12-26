package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.util.SupabaseStorageClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@RestController
class PageantPhotoController {
    private final PageantEditionService editions;
    private final SupabaseStorageClient storage;

    PageantPhotoController(PageantEditionService editions, SupabaseStorageClient storage) {
        this.editions = editions;
        this.storage = storage;
    }

    @PostMapping("/api/pageant/photos/upload-url")
    UploadPermit uploadUrl(@Valid @RequestBody UploadRequest request) {
        var edition = editions.getCurrentOpenEdition();
        if (edition.registrationDeadline() != null
                && LocalDate.now(ZoneId.of("Africa/Bangui")).isAfter(edition.registrationDeadline())) {
            throw new BusinessRuleException("La date limite d'inscription est dépassée");
        }
        String extension = request.contentType().substring("image/".length());
        String path = edition.id() + "/" + UUID.randomUUID() + "." + extension;
        return new UploadPermit(path, storage.createSignedUploadToken("pageant-photos", path));
    }

    record UploadRequest(@NotNull @Pattern(regexp = "image/(jpeg|png|webp)") String contentType,
                         @NotNull @Positive @Max(5242880) Long size) { }
    record UploadPermit(String path, String token) { }
}
