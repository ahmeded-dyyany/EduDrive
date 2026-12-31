BEGIN TRANSACTION READ ONLY;

-- Comparer avant et après E06. La séance 700 appartient à un autre élève.
SELECT f.eleve_id, f.minutes_initiales, f.solde,
       count(m.id) FILTER (WHERE m.nature='DEBIT') AS debits,
       coalesce(sum(m.minutes),0) AS variation,
       f.solde = f.minutes_initiales + coalesce(sum(m.minutes),0) AS coherent
FROM forfait f LEFT JOIN mouvement m USING(eleve_id)
WHERE f.eleve_id IN (101,102)
GROUP BY f.eleve_id ORDER BY f.eleve_id;

SELECT r.id, r.operation_id, r.eleve_id, r.creneau_reserve, r.creneau_id, r.statut,
       r.moniteur_id, r.vehicule_id, r.plage, m.nature, m.minutes
FROM reservation r LEFT JOIN mouvement m ON m.lecon_id=r.id
WHERE r.eleve_id=101 ORDER BY r.id, m.id;

-- Les trois contrôles suivants doivent rendre zéro ligne.
SELECT a.id, b.id FROM reservation a JOIN reservation b
  ON a.id < b.id AND a.plage && b.plage
 AND (a.eleve_id=b.eleve_id OR a.moniteur_id=b.moniteur_id OR a.vehicule_id=b.vehicule_id)
WHERE a.statut <> 'ANNULEE' AND b.statut <> 'ANNULEE';

SELECT r.id FROM reservation r LEFT JOIN mouvement m ON m.lecon_id=r.id AND m.nature='DEBIT'
GROUP BY r.id HAVING count(m.id) <> 1;

SELECT eleve_id, operation_id FROM reservation GROUP BY 1,2 HAVING count(*) > 1;

SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint
WHERE conrelid IN ('reservation'::regclass,'mouvement'::regclass) AND contype IN ('x','u');
SELECT * FROM activite ORDER BY jour, moniteur_id, vehicule_id;
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;

-- Trois contrôles supplémentaires. Résultat attendu vide, sur tous les élèves.
SELECT f.eleve_id, f.solde, f.minutes_initiales + coalesce(sum(m.minutes),0) AS recalcule
FROM forfait f LEFT JOIN mouvement m USING(eleve_id) GROUP BY f.eleve_id
HAVING f.solde <> f.minutes_initiales + coalesce(sum(m.minutes),0);

SELECT r.id FROM reservation r JOIN creneau c ON c.id=r.creneau_reserve
LEFT JOIN mouvement m ON m.lecon_id=r.id GROUP BY r.id,c.duree_minutes
HAVING count(*) FILTER (WHERE m.nature='DEBIT' AND m.minutes=-c.duree_minutes) <> 1
    OR sum(m.minutes) FILTER (WHERE m.nature NOT LIKE 'REMBOURSEMENT%') <> -r.duree_minutes;

SELECT nom,capacite FROM lieu
WHERE capacite IS NOT NULL AND pic_lieu(nom,tsrange(NULL,NULL),NULL)>capacite;

-- Reproduire le calendrier de la journée du créneau 501.
WITH calendrier AS (
    SELECT r.moniteur_id,r.vehicule_id,r.statut,count(*) total FROM reservation r
    WHERE r.debut::date=(SELECT debut::date FROM creneau WHERE id=501) GROUP BY 1,2,3
), tableau AS (
    SELECT moniteur_id,vehicule_id,statut,sum(total) total FROM activite_detail
    WHERE jour=(SELECT debut::date FROM creneau WHERE id=501) GROUP BY 1,2,3
)
SELECT * FROM calendrier c FULL JOIN tableau t USING(moniteur_id,vehicule_id,statut)
WHERE c.total IS DISTINCT FROM t.total;

SELECT * FROM occupation_ressources(
    (SELECT debut FROM creneau WHERE id=501), (SELECT debut + interval '90 minutes' FROM creneau WHERE id=501))
ORDER BY 1,2;
SELECT * FROM demande_horaire ORDER BY 1,2,3;
SELECT * FROM progression_moniteur ORDER BY 1,2,3;
SELECT * FROM reussite ORDER BY 1,2;
COMMIT;
