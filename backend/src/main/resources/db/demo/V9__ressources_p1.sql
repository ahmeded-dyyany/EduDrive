UPDATE utilisateur SET suspendu = true WHERE contact = 'suspendu@demo.test' AND NOT actif;
UPDATE vehicule SET categorie = 'B', kilometrage = 0,
    boite = CASE WHEN id = 302 THEN 'AUTOMATIQUE' ELSE 'MANUELLE' END,
    etat = CASE WHEN disponible THEN 'SERVICE' ELSE 'HORS_SERVICE' END
WHERE id IN (301,302,303) AND categorie IS NULL AND boite IS NULL AND kilometrage IS NULL;
UPDATE eleve SET categorie = 'B' WHERE id IN (101,102,103,104) AND categorie IS NULL;
INSERT INTO habilitation (moniteur_id,categorie) VALUES (201,'B'),(202,'B') ON CONFLICT DO NOTHING;
