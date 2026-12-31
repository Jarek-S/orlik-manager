--liquibase formatted sql

--changeset orlik:0014-account-deletion
--comment: Deleting an account: the row stays without personal data; the user in Keycloak is removed next, retried until done
ALTER TABLE account ADD COLUMN identity_removed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE account ADD CONSTRAINT account_identity_removed_ck CHECK
    (identity_removed_at IS NULL OR deleted_at IS NOT NULL);
ALTER TABLE account ADD CONSTRAINT account_deleted_empty_ck CHECK
    (deleted_at IS NULL OR (email IS NULL AND NOT email_verified AND platform_role IS NULL));
--rollback ALTER TABLE account DROP CONSTRAINT account_deleted_empty_ck; ALTER TABLE account DROP COLUMN identity_removed_at;
