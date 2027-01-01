INSERT INTO permission(nom) VALUES ('DOSSIERS'),('EXAMENS'),('PUBLICATION'),('FORFAITS')
ON CONFLICT DO NOTHING;
INSERT INTO permission_role(role,permission)
SELECT 'SECRETAIRE',nom FROM permission WHERE nom IN ('DOSSIERS','EXAMENS','PUBLICATION','FORFAITS')
ON CONFLICT DO NOTHING;
ALTER TABLE demande_donnees ADD COLUMN decision text CHECK(decision IN ('ACCEPTEE','REFUSEE')),
    ADD COLUMN motif text, ADD COLUMN decidee_par bigint REFERENCES utilisateur;
ALTER TABLE question ADD COLUMN precedente bigint REFERENCES question;
CREATE UNIQUE INDEX question_suivante ON question(precedente) WHERE precedente IS NOT NULL;
