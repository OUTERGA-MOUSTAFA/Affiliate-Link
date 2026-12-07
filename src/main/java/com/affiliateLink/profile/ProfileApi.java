package com.affiliateLink.profile;

import java.util.List;
import java.util.Optional;
public interface ProfileApi {

    Optional<AdvertiserInfo> getAdvertiser(Long id);
    // Advertise n'existe pas -> 404 Not Found
    // ecvertise exist mais pas actif (PENDING or SUSPENDED) -> 409 Conflict

    default boolean isActive(Long id) {
        return getAdvertiser(id).map(AdvertiserInfo::active).orElse(false);
    }

    List<String> getActivePublisherEmails(); // findCredentialsByEmail(email)
    

    // true si un publisher existe avec cet id et est ACTIVE ; false sinon (inexistant, PENDING, SUSPENDED, ou pas un publisher)
    //  
    //  Indique si l'identifiant désigne un publisher au statut ACTIVE.
    // 
    //  return false si le profil n'existe pas, n'est pas un publisher,
    //   ou est PENDING ou SUSPENDED
    //  
    boolean isActivePublisher(Long id);//dans l'API publique de profile et son implémentation interne.
}
