CREATE TABLE bilan_signe (
    lecon_id BIGINT PRIMARY KEY REFERENCES reservation,
    revision BIGINT NOT NULL CHECK (revision >= 0),
    eleve_id BIGINT NOT NULL,
    moniteur_id BIGINT NOT NULL REFERENCES moniteur,
    signe_le TIMESTAMPTZ NOT NULL DEFAULT now(),
    pdf BYTEA NOT NULL,
    FOREIGN KEY (lecon_id, eleve_id) REFERENCES reservation (id, eleve_id)
);
