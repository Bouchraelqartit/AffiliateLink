package com.affiliateLink.auth.api;

/**
 * Access to the actor authenticated for the current request.
 * No identity is taken from a request body or an offer identifier.
 * The contract exposes no internal auth entity or security principal.
 */
public interface CurrentUserApi {

    Long requireAdvertiserProfileId();

    void requireCatalogAccess();

    boolean isAdministrator();
}
