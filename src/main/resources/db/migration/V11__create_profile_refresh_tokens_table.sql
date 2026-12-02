CREATE TABLE profile_refresh_tokens (
    id          BIGSERIAL PRIMARY KEY,
    token_hash  VARCHAR(64)              NOT NULL UNIQUE,   -- SHA-256 en hexadécimal = 64 caractères
    profile_id  BIGINT                   NOT NULL
                REFERENCES profile_profiles (id) ON DELETE CASCADE,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked     BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- revokeAllByProfileId et la recherche des tokens d'un profil
CREATE INDEX idx_profile_refresh_tokens_profile_id ON profile_refresh_tokens (profile_id);