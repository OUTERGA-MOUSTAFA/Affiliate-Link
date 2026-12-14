/**
 * Module affiliate : participations, clics, postbacks, commissions, tableaux de bord.
 * Dépend des API publiques de profile et d'offer, et de common ; aucun accès à leurs packages internal.
 */
@ApplicationModule(allowedDependencies = { "common", "profile", "offer" })
package com.affiliateLink.affiliate;
//اش تزيد annotations على الـ package كاملة
import org.springframework.modulith.ApplicationModule;