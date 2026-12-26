package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shop.dto.ShopProductInput;
import com.liamgroupe.backend.shop.dto.ShopProductView;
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
class ShopProductController {
    private final ShopProductService service;

    ShopProductController(ShopProductService service) {
        this.service = service;
    }

    @GetMapping("/api/shop/products")
    List<ShopProductView> listPublic() {
        return service.listPublic();
    }

    @GetMapping("/api/admin/shop/products")
    List<ShopProductView> listAdmin() {
        return service.listAdmin();
    }

    @PostMapping("/api/admin/shop/products")
    @ResponseStatus(HttpStatus.CREATED)
    ShopProductView create(@Valid @RequestBody ShopProductInput request) {
        return service.create(request);
    }

    @PutMapping("/api/admin/shop/products/{id}")
    ShopProductView update(@PathVariable Long id, @Valid @RequestBody ShopProductInput request) {
        return service.update(id, request);
    }

    @DeleteMapping("/api/admin/shop/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@PathVariable Long id) {
        service.deactivate(id);
    }
}
