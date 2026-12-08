CREATE TABLE affiliate_clicks (
    id               UUID        PRIMARY KEY,
    participation_id BIGINT      NOT NULL,
    ip_hash          VARCHAR(64) NOT NULL,
    billable         BOOLEAN     NOT NULL,
    created_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_affiliate_clicks_participation
        FOREIGN KEY (participation_id) REFERENCES affiliate_participations (id)
);

-- Règle des 10 minutes : retrouver vite un clic récent du même visiteur sur le même lien
CREATE INDEX idx_affiliate_clicks_participation_ip_created
    ON affiliate_clicks (participation_id, ip_hash, created_at);