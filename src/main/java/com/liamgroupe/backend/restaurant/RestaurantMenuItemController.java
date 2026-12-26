package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.RestaurantMenuItemInput;
import com.liamgroupe.backend.restaurant.dto.RestaurantMenuItemView;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class RestaurantMenuItemController {
    private final RestaurantMenuItemService service;

    RestaurantMenuItemController(RestaurantMenuItemService service) {
        this.service = service;
    }

    @GetMapping("/api/restaurant/menu")
    List<RestaurantMenuItemView> listPublic() {
        return service.listPublic();
    }

    @GetMapping("/api/admin/restaurant/menu")
    List<RestaurantMenuItemView> listAdmin() {
        return service.listAdmin();
    }

    @PostMapping("/api/admin/restaurant/menu")
    @ResponseStatus(HttpStatus.CREATED)
    RestaurantMenuItemView create(@Valid @RequestBody RestaurantMenuItemInput request) {
        return service.create(request);
    }

    @PutMapping("/api/admin/restaurant/menu/{id}")
    RestaurantMenuItemView update(@PathVariable Long id, @Valid @RequestBody RestaurantMenuItemInput request) {
        return service.update(id, request);
    }

    @DeleteMapping("/api/admin/restaurant/menu/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable Long id) {
        service.deactivate(id);
    }
}
