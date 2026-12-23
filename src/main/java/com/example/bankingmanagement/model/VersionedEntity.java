package com.example.bankingmanagement.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

/**
 * Optimistic locking for rows that hold money or a money-moving status. If two requests change the
 * same row at once (for example two "break FD" clicks, or a batch job and a customer), the second
 * one fails instead of silently paying out twice or overwriting the first one's balance.
 */
@MappedSuperclass
public abstract class VersionedEntity {

    @Version
    @Column(nullable = false)
    private Long version;

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
