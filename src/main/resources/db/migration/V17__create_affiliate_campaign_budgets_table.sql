-- Budget d'une campagne vu par affiliate : une ligne verrouillable (SELECT ... FOR UPDATE)
-- par campagne. total est copié depuis OfferApi ; engaged ne bouge que dans affiliate.
CREATE TABLE affiliate_campaign_budgets (
    campaign_id BIGINT        PRIMARY KEY,                -- identifiant du module offer, sans FK
    total       NUMERIC(12,2) NOT NULL,
    engaged     NUMERIC(12,2) NOT NULL DEFAULT 0,

    CONSTRAINT ck_affiliate_campaign_budgets_total
        CHECK (total > 0),
    CONSTRAINT ck_affiliate_campaign_budgets_engaged
        CHECK (engaged >= 0),
    -- Dernier rempart du scénario 4.3 : le budget n'est jamais dépassé, même si un verrou est oublié
    CONSTRAINT ck_affiliate_campaign_budgets_not_exceeded
        CHECK (engaged <= total)
);