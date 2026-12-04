package com.affiliateLink.profile;

/**POST /api/offres  (id=7, role=ADVERTISER)
 * @param id   identifiant du profil
 * @param role rôle du profil
 */
public record CurrentProfile(Long id, Role role) {
    
}
