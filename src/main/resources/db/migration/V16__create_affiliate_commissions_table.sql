CREATE TABLE affiliate_commissions (
    id               BIGSERIAL     PRIMARY KEY,
    participation_id BIGINT        NOT NULL,
    click_id         UUID          NOT NULL,
    conversion_id    BIGINT,                              -- NULL en CPC (le clic seul est payé)
    amount           NUMERIC(12,2) NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'EN_ATTENTE',
    reason           VARCHAR(255),                        -- motif du refus (US5)
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_affiliate_commissions_participation
        FOREIGN KEY (participation_id) REFERENCES affiliate_participations (id),
    CONSTRAINT fk_affiliate_commissions_click
        FOREIGN KEY (click_id) REFERENCES affiliate_clicks (id),
    CONSTRAINT fk_affiliate_commissions_conversion
        FOREIGN KEY (conversion_id) REFERENCES affiliate_conversions (id),

    CONSTRAINT ck_affiliate_commissions_amount
        CHECK (amount > 0),
    CONSTRAINT ck_affiliate_commissions_status
        CHECK (status IN ('EN_ATTENTE', 'VALIDEE', 'REFUSEE')),
    -- Un motif si et seulement si la commission est refusée
    CONSTRAINT ck_affiliate_commissions_reason
        CHECK ((status = 'REFUSEE') = (reason IS NOT NULL)),

    -- CPL / CPA : une seule commission par conversion (une déclaration renvoyée n'en crée pas d'autre)
    CONSTRAINT uk_affiliate_commissions_conversion
        UNIQUE (conversion_id)
);

-- CPC : une seule commission par clic (les commissions CPA d'un même clic restent possibles)
CREATE UNIQUE INDEX uq_affiliate_commissions_cpc_click
    ON affiliate_commissions (click_id) WHERE conversion_id IS NULL;

-- Commissions d'un publisher (tableaux de bord) et clés étrangères
CREATE INDEX idx_affiliate_commissions_participation ON affiliate_commissions (participation_id);
CREATE INDEX idx_affiliate_commissions_click         ON affiliate_commissions (click_id);