package com.affiliateLink.auth.api;

public interface CurrentUserApi {

    Long requireAdvertiserProfileId();

    Long requirePublisherProfileId();

    void requireCatalogAccess();

    boolean isAdministrator();
}
