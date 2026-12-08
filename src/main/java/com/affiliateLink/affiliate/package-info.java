@org.springframework.modulith.ApplicationModule(
        displayName = "Affiliate",
        allowedDependencies = {
                "auth::api",
                "profile::api",
                "offer::api",
                "common"
        }
)
package com.affiliateLink.affiliate;