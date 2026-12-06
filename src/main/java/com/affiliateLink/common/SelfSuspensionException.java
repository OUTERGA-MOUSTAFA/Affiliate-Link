package com.affiliateLink.common;

/**
 * Un admin ne peut pas suspendre son propre profil : requête invalide en soi
 * (400).
 */
public class SelfSuspensionException extends IllegalArgumentException {

    public SelfSuspensionException() {
        super("Un administrateur ne peut pas suspendre son propre profil");
    }
}