package com.affiliateLink.affiliate.internal.metrics;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Métriques métier d'affiliate. Valeurs de tags fixes (enums) : jamais d'id, d'orderId ni de code
 * (une valeur de tag = une série en mémoire).
 */
@Component
public class AffiliateMetrics {

    public enum Resultat { ACCEPTE, DOUBLON, REFUSE }
    public enum Raison { CLIC_INCONNU, AUTRE_MARQUE, FENETRE_DEPASSEE, TYPE_INCOMPATIBLE, BUDGET_EPUISE, AUCUNE }
    public enum Decision { VALIDEE, REFUSEE }

    private final MeterRegistry registry;
    private final Counter limites;

    public AffiliateMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.limites = Counter.builder("affiliate.postbacks.limites")
                .description("Postbacks refusés par la limite de débit (429)")
                .register(registry);
    }

    public void clic(boolean facturable) {
        Counter.builder("affiliate.clics")
                .description("Clics enregistrés")
                .tag("facturable", String.valueOf(facturable))
                .register(registry)
                .increment();
    }

    public Timer.Sample debutPostback() {
        return Timer.start(registry);
    }

    public void postback(Timer.Sample sample, Resultat resultat, Raison raison) {
        sample.stop(Timer.builder("affiliate.postbacks")
                .description("Traitement des postbacks")
                .tag("resultat", resultat.name().toLowerCase())
                .tag("raison", raison.name())
                .publishPercentileHistogram()          // p95 / p99 dans Grafana
                .register(registry));
    }

    public void postbackLimite() {
        limites.increment();
    }

    public void commission(String payoutModel) {
        Counter.builder("affiliate.commissions")
                .description("Commissions réservées")
                .tag("modele", modele(payoutModel))
                .register(registry)
                .increment();
    }

    public void decision(Decision decision) {
        Counter.builder("affiliate.commissions.decisions")
                .description("Commissions validées ou refusées par l'advertiser")
                .tag("decision", decision.name().toLowerCase())
                .register(registry)
                .increment();
    }

    /** CPA_FIXED et CPA_PERCENT → CPA : trois valeurs seulement. */
    static String modele(String payoutModel) {
        if (payoutModel.startsWith("CPA")) {
            return "CPA";
        }
        return switch (payoutModel) {
            case "CPC", "CPL" -> payoutModel;
            default -> throw new IllegalArgumentException("Modèle inconnu");
        };
    }
}