package com.sport.service.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "catalog_submissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CatalogSubmission {
    public enum Kind { COACH, PLACE, EVENT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subscriber_id", nullable = false)
    private Long subscriberId;

    @Enumerated(EnumType.STRING)
    private Kind kind;

    @Column(columnDefinition = "TEXT")
    private String payload;

    // Private until approval. No public object URL exists while moderation is pending.
    private byte[] photo;

    public CatalogSubmission(Long subscriberId, Kind kind, String payload, byte[] photo) {
        this.subscriberId = subscriberId;
        this.kind = kind;
        this.payload = payload;
        this.photo = photo;
    }
}
