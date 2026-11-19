--liquibase formatted sql

--changeset orlik:0002-account
--comment: Platform account: identity from Keycloak (sub, e-mail) and the platform-wide role
CREATE TABLE account
(
    id             UUID                     NOT NULL,
    keycloak_sub   VARCHAR(255)             NOT NULL,
    email          VARCHAR(320),
    email_verified BOOLEAN                  NOT NULL,
    platform_role  VARCHAR(20),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    last_login_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    deleted_at     TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id),
    CONSTRAINT account_keycloak_sub_uk UNIQUE (keycloak_sub),
    CONSTRAINT account_platform_role_ck CHECK (platform_role IN ('OPERATOR'))
);
--rollback DROP TABLE account;
