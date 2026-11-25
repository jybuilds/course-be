package com.junsang.course_backend.domain.place.collection.entity;

public enum PlaceCollectionTempStatus {
    PENDING,
    PROCESSING,
    FAILED,
    COMPLETED,
    EXCLUDED,
    MERGED;

    public boolean screenedOut() {
        return this == EXCLUDED || this == MERGED;
    }
}
