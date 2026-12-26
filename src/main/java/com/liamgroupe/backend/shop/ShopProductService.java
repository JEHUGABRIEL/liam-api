package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shop.dto.ShopProductInput;
import com.liamgroupe.backend.shop.dto.ShopProductView;
import com.liamgroupe.backend.shop.entity.ShopProduct;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional
class ShopProductService {
    private final ShopProductRepository repository;

    ShopProductService(ShopProductRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    List<ShopProductView> listPublic() {
        return repository.findByActiveTrue().stream().sorted(Comparator.comparing(ShopProduct::getId))
                .map(ShopProductService::view).toList();
    }

    @Transactional(readOnly = true)
    List<ShopProductView> listAdmin() {
        return repository.findAll(Sort.by("id")).stream().map(ShopProductService::view).toList();
    }

    ShopProductView create(ShopProductInput request) {
        var item = new ShopProduct(request.name(), request.description(), request.price(), request.imageUrl());
        applyOptions(item, request);
        return save(item);
    }

    ShopProductView update(Long id, ShopProductInput request) {
        var item = find(id);
        item.setName(request.name());
        item.setDescription(request.description());
        item.setPrice(request.price());
        item.setImageUrl(request.imageUrl());
        applyOptions(item, request);
        return save(item);
    }

    void deactivate(Long id) {
        find(id).setActive(false);
    }

    private ShopProduct find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Produit introuvable."));
    }

    private static void applyOptions(ShopProduct item, ShopProductInput request) {
        item.setDisplayDetails(request.slug(), request.category(), request.domain());
        if (request.active() != null) {
            item.setActive(request.active());
        }
    }

    private ShopProductView save(ShopProduct item) {
        try {
            return view(repository.saveAndFlush(item));
        } catch (DataIntegrityViolationException error) {
            if (error.getCause() instanceof ConstraintViolationException constraint
                    && "idx_shop_product_slug".equals(constraint.getConstraintName())) {
                throw new ConflictException("Cette référence de produit est déjà utilisée.");
            }
            throw error;
        }
    }

    private static ShopProductView view(ShopProduct item) {
        return new ShopProductView(item.getId(), item.getName(), item.getDescription(), item.getPrice(),
                item.getImageUrl(), item.getSlug(), item.getCategory(), item.getDomain(), item.isActive());
    }
}
