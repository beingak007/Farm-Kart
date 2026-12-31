package com.farmkart.starter.common.persistence;

import com.farmkart.starter.common.security.FkCurrentUser;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * Audit columns every Farm Kart entity carries: who created and last changed
 * the row, when (epoch millis), plus soft-delete and expiry markers.
 *
 * <p>Filled automatically from {@link FkCurrentUser} on persist/update, so
 * entities never set these by hand. Rows written by system jobs (ingestion,
 * outbox relay, schedulers) keep NULL user columns — the dates still stamp.
 * Name columns stay NULL until tokens carry name claims.</p>
 */
@MappedSuperclass
public abstract class FkAuditableEntity implements Serializable {
	@Serial
	private static final long serialVersionUID = -8676973319133733449L;

    @Column(name = "created_user_id", updatable = false)
    private Long createdUserId;

    @Column(name = "updated_user_id")
    private Long updatedUserId;

    @Column(name = "created_date", updatable = false)
    private Long createdDate;

    @Column(name = "updated_date")
    private Long updatedDate;

    @Column(name = "expired_date")
    private Long expiredDate;

    @Column(name = "is_deleted", nullable = false)
    private Boolean isDeleted = Boolean.FALSE;

    @Column(name = "created_user_name", updatable = false)
    private String createdUserName;

    @Column(name = "updated_user_name")
    private String updatedUserName;

    /** The acting user's display name (first + last), as the UI shows it. */
    @Column(name = "user_display_name")
    private String userDisplayName;

    @PrePersist
    void auditOnCreate() {
        long now = Instant.now().toEpochMilli();
        createdDate = now;
        updatedDate = now;
        if (isDeleted == null) {
            isDeleted = Boolean.FALSE;
        }
        FkCurrentUser.get().ifPresent(acting -> {
            createdUserId = acting.userId();
            updatedUserId = acting.userId();
            createdUserName = acting.userName();
            updatedUserName = acting.userName();
            userDisplayName = acting.displayName();
        });
    }

    @PreUpdate
    void auditOnUpdate() {
        updatedDate = Instant.now().toEpochMilli();
        FkCurrentUser.get().ifPresent(acting -> {
            updatedUserId = acting.userId();
            updatedUserName = acting.userName();
            userDisplayName = acting.displayName();
        });
    }

    public Long getCreatedUserId() { return createdUserId; }
    public Long getUpdatedUserId() { return updatedUserId; }
    public Long getCreatedDate() { return createdDate; }
    public Long getUpdatedDate() { return updatedDate; }
    public Long getExpiredDate() { return expiredDate; }
    public void setExpiredDate(Long expiredDate) { this.expiredDate = expiredDate; }
    public Boolean getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Boolean isDeleted) { this.isDeleted = isDeleted; }
    public String getCreatedUserName() { return createdUserName; }
    public String getUpdatedUserName() { return updatedUserName; }
    public String getUserDisplayName() { return userDisplayName; }
}
