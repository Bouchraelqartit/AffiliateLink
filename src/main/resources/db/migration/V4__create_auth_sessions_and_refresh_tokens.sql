CREATE TABLE auth_sessions (
                               id UUID PRIMARY KEY,
                               user_account_id BIGINT NOT NULL,
                               created_at TIMESTAMP WITH TIME ZONE NOT NULL,
                               absolute_expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                               idle_expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                               revoked_at TIMESTAMP WITH TIME ZONE,

                               CONSTRAINT fk_auth_sessions_user_account
                                   FOREIGN KEY (user_account_id)
                                       REFERENCES auth_user_accounts(id),

                               CONSTRAINT chk_auth_sessions_idle_expiration
                                   CHECK (idle_expires_at <= absolute_expires_at)
);

CREATE INDEX idx_auth_sessions_user_account
    ON auth_sessions(user_account_id);


CREATE TABLE auth_refresh_tokens (
                                     jti UUID PRIMARY KEY,
                                     session_id UUID NOT NULL,
                                     token_hash VARCHAR(64) NOT NULL,
                                     expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                                     consumed_at TIMESTAMP WITH TIME ZONE,

                                     CONSTRAINT fk_auth_refresh_tokens_session
                                         FOREIGN KEY (session_id)
                                             REFERENCES auth_sessions(id)
);

CREATE INDEX idx_auth_refresh_tokens_session
    ON auth_refresh_tokens(session_id);