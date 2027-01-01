INSERT INTO permission(nom) VALUES ('RESERVATION'),('ANNULATION'),('QCM'),('EVALUATION'),
    ('SEANCE'),('DISPONIBILITES'),('STATISTIQUES'),('FLOTTE'),('GESTION_QCM')
ON CONFLICT DO NOTHING;
INSERT INTO permission_role(role,permission) VALUES
    ('ELEVE','RESERVATION'),('ELEVE','ANNULATION'),('ELEVE','QCM'),
    ('MONITEUR','EVALUATION'),('MONITEUR','SEANCE'),('MONITEUR','DISPONIBILITES'),
    ('ADMINISTRATEUR','STATISTIQUES'),('ADMINISTRATEUR','FLOTTE'),('ADMINISTRATEUR','GESTION_QCM')
ON CONFLICT DO NOTHING;

-- L’alerte se fonde sur une plage définie explicitement par l’école.
CREATE TABLE horaires_connexion (
    role text PRIMARY KEY REFERENCES role(nom),
    debut time NOT NULL, fin time NOT NULL, CHECK (debut < fin)
);
