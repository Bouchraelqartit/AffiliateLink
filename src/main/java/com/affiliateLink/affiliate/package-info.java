@org.springframework.modulith.ApplicationModule(
        displayName = "Affiliate",
        allowedDependencies = {
                "auth::api",
                "profile::api",
                "common"
        }
)
package com.affiliateLink.affiliate;