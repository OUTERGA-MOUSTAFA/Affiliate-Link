-- Module affiliate : un publisher rejoint une campagne et reçoit un lien d'affiliation unique.
-- campaign_id et publisher_id sont des identifiants d'autres modules : pas de clé étrangère
-- (chaque module possède ses tables ; la cohérence passe par les API publiques et les événements).
CREATE TABLE affiliate_participations (
    id           BIGSERIAL   PRIMARY KEY,
    campaign_id  BIGINT      NOT NULL,
    publisher_id BIGINT      NOT NULL,
    code         VARCHAR(16) NOT NULL,
    active       BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_affiliate_participations_campaign_publisher UNIQUE (campaign_id, publisher_id),
    CONSTRAINT uk_affiliate_participations_code               UNIQUE (code)
);

-- Tableau de bord du publisher (US6) : ses participations
CREATE INDEX idx_affiliate_participations_publisher ON affiliate_participations (publisher_id);