package com.liamgroupe.backend.shop.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "shop_order")
public class ShopOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, length = 32)
    private String orderNo;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "guest_name", length = 100)
    private String guestName;

    @Column(name = "guest_phone", length = 20)
    private String guestPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShopOrderStatus status = ShopOrderStatus.PENDING_WHATSAPP;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "whatsapp_sent_at")
    private LocalDateTime whatsappSentAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<ShopOrderItem> items = new ArrayList<>();

    protected ShopOrder() {
    }

    public ShopOrder(String orderNo, UUID userId, String guestName, String guestPhone, BigDecimal totalAmount) {
        this.orderNo = orderNo;
        this.userId = userId;
        this.guestName = guestName;
        this.guestPhone = guestPhone;
        this.totalAmount = totalAmount;
    }

    @PrePersist
    private void initializeTimestamps() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
        updatedAt = createdAt;
    }

    @PreUpdate
    private void updateTimestamp() {
        updatedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public ShopOrderItem addItem(Long productId, String productName, int quantity, BigDecimal unitPrice) {
        ShopOrderItem item = new ShopOrderItem(this, productId, productName, quantity, unitPrice);
        items.add(item);
        return item;
    }

    public void removeItem(ShopOrderItem item) {
        if (items.remove(item)) {
            item.detachFromOrder();
        }
    }

    public Long getId() {
        return id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getGuestName() {
        return guestName;
    }

    public String getGuestPhone() {
        return guestPhone;
    }

    public ShopOrderStatus getStatus() {
        return status;
    }

    public void setStatus(ShopOrderStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getWhatsappSentAt() {
        return whatsappSentAt;
    }

    public void setWhatsappSentAt(LocalDateTime whatsappSentAt) {
        this.whatsappSentAt = whatsappSentAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public List<ShopOrderItem> getItems() {
        return List.copyOf(items);
    }
}
