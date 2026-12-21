package com.affiliateLink.affiliate.service;

import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;

final class PostbackRejection {

    private PostbackRejection() {
    }

    enum Reason {
        CLIC_INCONNU,
        AUTRE_MARQUE,
        FENETRE_DEPASSEE,
        TYPE_INCOMPATIBLE,
        BUDGET_EPUISE
    }

    interface Explained {
        Reason reason();
    }

    static final class Conflict extends BusinessConflictException implements Explained {
        private final Reason reason;

        Conflict(Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        @Override
        public Reason reason() {
            return reason;
        }
    }

    static final class UnknownClick extends ResourceNotFoundException implements Explained {
        UnknownClick() {
            super("Click not found");
        }

        @Override
        public Reason reason() {
            return Reason.CLIC_INCONNU;
        }
    }

    static final class OtherAdvertiser extends AccessDeniedException implements Explained {
        OtherAdvertiser() {
            super("The click does not belong to your campaigns");
        }

        @Override
        public Reason reason() {
            return Reason.AUTRE_MARQUE;
        }
    }
}
