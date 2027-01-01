CREATE SEQUENCE creation_vehicule START WITH 1001;
SELECT setval('creation_vehicule', greatest(1000,coalesce(max(id),0))) FROM vehicule;
ALTER SEQUENCE creation_vehicule OWNED BY vehicule.id;
CREATE SEQUENCE creation_modele START WITH 1001;
SELECT setval('creation_modele', greatest(1000,coalesce(max(id),0))) FROM modele;
ALTER SEQUENCE creation_modele OWNED BY modele.id;
