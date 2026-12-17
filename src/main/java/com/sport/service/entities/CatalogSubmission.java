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

    @Column(name = "coach_id")
    private Long coachId;

    @Column(name = "coach_version")
    private Long coachVersion;

    @Column(name = "replace_photo", nullable = false)
    private boolean replacePhoto;

    public void editCoach(Coach coach, boolean replacePhoto) {
        this.coachId = coach.getId();
        this.coachVersion = coach.getVersion();
        this.replacePhoto = replacePhoto;
    }

    // Private until approval. No public object URL exists while moderation is pending.
    private byte[] photo;

    public CatalogSubmission(Long subscriberId, Kind kind, String payload, byte[] photo) {
        this.subscriberId = subscriberId;
        this.kind = kind;
        this.payload = payload;
        this.photo = photo;
    }
}
