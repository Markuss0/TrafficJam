-- Consent to the privacy notice: which version the user accepted and when (NULL = not yet).
ALTER TABLE users
    ADD COLUMN privacy_consent_version smallint CHECK (privacy_consent_version > 0),
    ADD COLUMN privacy_consent_at timestamptz,
    ADD CONSTRAINT users_privacy_consent_complete
        CHECK ((privacy_consent_version IS NULL) = (privacy_consent_at IS NULL));
