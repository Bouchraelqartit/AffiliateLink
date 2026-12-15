ALTER TABLE affiliate_commissions
DROP CONSTRAINT chk_affiliate_commissions_amount;

ALTER TABLE affiliate_commissions
    ADD CONSTRAINT chk_affiliate_commissions_amount
        CHECK (amount >= 0);