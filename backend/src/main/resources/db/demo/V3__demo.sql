INSERT INTO auto_ecole(nom,adresse,horaires) VALUES ('EduDrive','Casablanca','{"lun-sam":"08:00-18:00"}');
INSERT INTO lieu(nom,ecole_id) VALUES ('Agence',1),('Circuit A',1),('Circuit B',1);
INSERT INTO categorie_permis VALUES ('B');
INSERT INTO type_lecon VALUES ('Circuit','B'),('Conduite en ville','B'),('Autoroute','B');
INSERT INTO duree_autorisee SELECT nom,minutes FROM type_lecon CROSS JOIN (VALUES(30),(60),(90)) d(minutes);
INSERT INTO utilisateur(id,contact,nom,role,actif,hachage) VALUES
    (101, 'eleve1@demo.test', 'Sara', 'ELEVE', true, '!'),
    (102, 'eleve2@demo.test', 'Yassine', 'ELEVE', true, '!'),
    (104, 'eleve3@demo.test', 'Lina', 'ELEVE', true, '!'),
    (201, 'moniteur1@demo.test', 'Amine', 'MONITEUR', true, '!'),
    (202, 'moniteur2@demo.test', 'Salma', 'MONITEUR', true, '!'),
    (401, 'secretaire@demo.test', 'Nora', 'SECRETAIRE', true, '!'),
    (402, 'admin@demo.test', 'Rania', 'ADMINISTRATEUR', true, '!'),
    (103, 'suspendu@demo.test', 'Compte suspendu', 'ELEVE', false, '!');
INSERT INTO moniteur(id) VALUES (201),(202);
INSERT INTO eleve(id) VALUES (101),(102),(103),(104);
INSERT INTO modele(id,nom,minutes,examens_blancs,jours) VALUES (1, 'Découverte', 120, 1, 60), (2, 'Formation', 1200, 3, 180);
INSERT INTO forfait(eleve_id,solde,fin_validite,minutes_initiales,examens_blancs) VALUES (101, 120, CURRENT_DATE + 60, 120, 1), (102, 120, CURRENT_DATE + 60, 120, 1),
    (104, 60, CURRENT_DATE + 60, 120, 1);
UPDATE forfait SET modele_id=1;
INSERT INTO vehicule(id,immatriculation,disponible) VALUES (301, 'DEMO-01', TRUE), (302, 'DEMO-02', TRUE), (303, 'DEMO-03', FALSE);
INSERT INTO creneau(id,debut,duree_minutes,type_lecon,moniteur_id,vehicule_id,lieu) VALUES
    (501, CURRENT_DATE + 3 + time '10:00', 60, 'Circuit', 201, 301, 'Circuit A'),
    (502, CURRENT_DATE + 3 + time '10:00', 60, 'Circuit', 202, 301, 'Circuit B'),
    (503, CURRENT_DATE + 3 + time '10:00', 60, 'Conduite en ville', 201, 302, 'Agence'),
    (504, CURRENT_DATE + 3 + time '10:00', 60, 'Conduite en ville', 202, 302, 'Agence'),
    (505, CURRENT_DATE + 3 + time '11:00', 30, 'Circuit', 201, 301, 'Circuit A'),
    (506, CURRENT_DATE + 3 + time '12:00', 90, 'Autoroute', 202, 302, 'Agence'),
    (507, CURRENT_DATE + 1 + time '14:00', 60, 'Circuit', 201, 301, 'Circuit A'),
    (508, CURRENT_DATE + 3 + time '15:00', 60, 'Circuit', 201, 303, 'Circuit A'),
    (509, CURRENT_DATE + 3 + time '10:30', 30, 'Circuit', 202, 301, 'Circuit B'),
    (510, CAST(CURRENT_DATE AS TIMESTAMP), 60, 'Conduite en ville', 202, 302, 'Agence');
INSERT INTO reservation (id, eleve_id, creneau_id, creneau_reserve, operation_id, statut)
VALUES (700, 104, 510, 510, 'demo-moniteur', 'CONFIRMEE');
INSERT INTO mouvement (eleve_id, lecon_id, nature, minutes) VALUES (104, 700, 'DEBIT', -60);

INSERT INTO question(theme,difficulte,enonce,choix,correction,explication) VALUES
    ('Signalisation',1,'Quel panneau impose un arrêt complet ?', '["Stop","Cédez le passage"]','[0]','Le stop impose un arrêt.'),
    ('Véhicule',1,'Que mesure le compteur de vitesse ?', '["La distance","La vitesse"]','[1]','La vitesse est indiquée en km/h.');
INSERT INTO parametre(cle,valeur) VALUES ('seuil_examen','80');
