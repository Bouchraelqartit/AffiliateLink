package com.affiliateLink.auth.listener;

import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.profile.api.ProfileSuspended;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Component
public class ProfileSuspendedAuthListener {

    private final AuthSessionRepository sessions;
    private final Clock clock;

    public ProfileSuspendedAuthListener(AuthSessionRepository sessions, Clock clock) {
        this.sessions = sessions;
        this.clock = clock;
    }

    // Synchronous: revocation participates in ProfileService's transaction.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onProfileSuspended(ProfileSuspended event) {
        sessions.revokeByProfileId(event.profileId(), clock.instant());
    }
}
