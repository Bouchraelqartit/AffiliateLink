ALTER TABLE affiliate_conversions
    ADD COLUMN sale_amount NUMERIC(19, 2);

ALTER TABLE affiliate_conversions
    ADD CONSTRAINT chk_affiliate_conversions_sale_amount
        CHECK (
            sale_amount IS NULL
                OR (sale_amount > 0 AND type = 'SALE')
            );