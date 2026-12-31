package pl.net.orlik.account.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import pl.net.orlik.account.CurrentAccount;

/** Identity only (Keycloak {@code sub} and e-mail) — names and other personal data live in group profiles. */
@Entity
@Table(name = "account")
class Account {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "keycloak_sub", nullable = false, updatable = false)
    private String keycloakSub;

    @Column(name = "email")
    private String email;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform_role")
    private PlatformRole platformRole;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_login_at", nullable = false)
    private Instant lastLoginAt;

    /** Set: the person deleted the account; the row stays, without their data, for what refers to it. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** When the user of a deleted account was removed from Keycloak; {@code null}: still to be done. */
    @Column(name = "identity_removed_at")
    private Instant identityRemovedAt;

    protected Account() {
    }

    Account(TokenIdentity identity, Instant now) {
        this.keycloakSub = identity.sub();
        this.email = identity.email();
        this.emailVerified = identity.emailVerified();
        this.createdAt = now;
        this.lastLoginAt = identity.loginAt();
    }

    /** Takes the e-mail from the latest token and records a newer sign-in; Hibernate writes only real changes. */
    void refresh(TokenIdentity identity) {
        this.email = identity.email();
        this.emailVerified = identity.emailVerified();
        if (identity.loginAt().isAfter(lastLoginAt)) {
            this.lastLoginAt = identity.loginAt();
        }
    }

    /** Whether {@link #refresh} would change anything. */
    boolean isOutdated(TokenIdentity identity) {
        return !Objects.equals(email, identity.email()) || emailVerified != identity.emailVerified()
                || identity.loginAt().isAfter(lastLoginAt);
    }

    /**
     * Forgets the person. {@code keycloak_sub} stays, so that a token issued earlier is recognised and does not
     * create the account anew.
     */
    void delete(Instant now) {
        this.email = null;
        this.emailVerified = false;
        this.platformRole = null;
        this.deletedAt = now;
    }

    void identityRemoved(Instant now) {
        this.identityRemovedAt = now;
    }

    boolean isDeleted() {
        return deletedAt != null;
    }

    String getKeycloakSub() {
        return keycloakSub;
    }

    void grantOperator() {
        this.platformRole = PlatformRole.OPERATOR;
    }

    boolean isOperator() {
        return platformRole == PlatformRole.OPERATOR;
    }

    CurrentAccount toCurrentAccount() {
        return new CurrentAccount(id, email, emailVerified, isOperator());
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Account account && id != null && id.equals(account.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
