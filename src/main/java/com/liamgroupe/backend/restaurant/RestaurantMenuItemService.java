package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.RestaurantMenuItemInput;
import com.liamgroupe.backend.restaurant.dto.RestaurantMenuItemView;
import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional
class RestaurantMenuItemService {
    private final RestaurantMenuItemRepository repository;

    RestaurantMenuItemService(RestaurantMenuItemRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    List<RestaurantMenuItemView> listPublic() {
        return repository.findByAvailableTrue().stream().sorted(Comparator.comparing(RestaurantMenuItem::getId))
                .map(RestaurantMenuItemService::view).toList();
    }

    @Transactional(readOnly = true)
    List<RestaurantMenuItemView> listAdmin() {
        return repository.findAll(Sort.by("id")).stream().map(RestaurantMenuItemService::view).toList();
    }

    RestaurantMenuItemView create(RestaurantMenuItemInput request) {
        var item = new RestaurantMenuItem(request.name(), request.description(), request.category(), request.price(), request.imageUrl());
        applyOptions(item, request);
        return save(item);
    }

    RestaurantMenuItemView update(Long id, RestaurantMenuItemInput request) {
        var item = find(id);
        item.updateDetails(request.name(), request.description(), request.category(), request.price(), request.imageUrl());
        applyOptions(item, request);
        return save(item);
    }

    void deactivate(Long id) {
        find(id).setAvailable(false);
    }

    private RestaurantMenuItem find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Plat introuvable."));
    }

    private static void applyOptions(RestaurantMenuItem item, RestaurantMenuItemInput request) {
        if (request.available() != null) {
            item.setAvailable(request.available());
        }
    }

    private RestaurantMenuItemView save(RestaurantMenuItem item) {
        return view(repository.saveAndFlush(item));
    }

    private static RestaurantMenuItemView view(RestaurantMenuItem item) {
        return new RestaurantMenuItemView(item.getId(), item.getName(), item.getDescription(), item.getPrice(),
                item.getImageUrl(), item.getCategory(), item.isAvailable());
    }
}
