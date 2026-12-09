CREATE TABLE affiliate_clicks (
                                  id UUID PRIMARY KEY,
                                  participation_id BIGINT NOT NULL,
                                  ip_hash VARCHAR(64) NOT NULL,
                                  billable BOOLEAN NOT NULL,
                                  created_at TIMESTAMPTZ NOT NULL,

                                  CONSTRAINT fk_affiliate_clicks_participation
                                      FOREIGN KEY (participation_id)
                                          REFERENCES affiliate_participations(id),

                                  CONSTRAINT chk_affiliate_clicks_ip_hash
                                      CHECK (ip_hash ~ '^[0-9a-f]{64}$')
    );

CREATE INDEX idx_affiliate_clicks_dedup
    ON affiliate_clicks (
                         participation_id,
                         ip_hash,
                         billable,
                         created_at
        );