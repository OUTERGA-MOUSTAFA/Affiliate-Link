package com.affiliateLink.common;

/** 409 : email déjà utilisé. Message fixe : jamais l'email (loi 09-08, pas d'énumération). */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException() {
        super("Un compte existe déjà avec cet email");
    }
}