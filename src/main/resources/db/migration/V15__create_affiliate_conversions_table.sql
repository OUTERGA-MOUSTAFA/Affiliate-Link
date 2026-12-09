CREATE TABLE affiliate_conversions (
    id            BIGSERIAL    PRIMARY KEY,
    click_id      UUID         NOT NULL,
    advertiser_id BIGINT       NOT NULL,
    order_id      VARCHAR(100) NOT NULL,
    type          VARCHAR(10)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_affiliate_conversions_click
        FOREIGN KEY (click_id) REFERENCES affiliate_clicks (id),
    CONSTRAINT ck_affiliate_conversions_type
        CHECK (type IN ('LEAD', 'SALE')),
    -- Idempotence du postback : une marque ne déclare qu'une fois la même commande
    CONSTRAINT uk_affiliate_conversions_advertiser_order
        UNIQUE (advertiser_id, order_id)
);

-- Conversions d'un clic (tableaux de bord) : PostgreSQL n'indexe pas les clés étrangères tout seul
CREATE INDEX idx_affiliate_conversions_click ON affiliate_conversions (click_id);