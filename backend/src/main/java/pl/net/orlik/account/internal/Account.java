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

    @Column(name = "deleted_at")
    private Instant deletedAt;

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
