import '../contrat.dart';

String jour(DateTime d) => d.toIso8601String().split('T').first;
Map<Vue,List<Fiche>> donnees(DateTime maintenant) {
  final date = jour(maintenant);
  return {
    Vue.dossiers: [Fiche('e1','Salma Amrani','Dossier incomplet',{
      'Inscription':jour(maintenant.subtract(const Duration(days:40))),'Prêt examen':'Oui','Référent ID':'u1','Offre ID':'o1','Nom':'Salma Amrani','Permis':'B','Référent':'Yassine','Identité':'Validée',
      'Certificat médical':'Manquante','Photos':'Reçue','Justificatif':'Expirée'}),
      Fiche('e2','Nora Idrissi','Dossier complet',{'Nom':'Nora Idrissi','Permis':'B','Référent ID':'u1','Référent':'Yassine','Inscription':jour(maintenant.subtract(const Duration(days:96))),
        'Identité':'Validée','Photos':'Validée','Certificat médical':'Validée','Justificatif':'Validée','Prêt examen':'Oui'})],
    Vue.forfaits:[Fiche('e1','Salma Amrani','Formation B',{
      'Inclus (min)':'120','Consommé (min)':'60','Solde (min)':'60','Examens inclus':'2',
      'Examens consommés':'0','Validité':jour(maintenant.add(const Duration(days:12))),
      'Historique':'Une réservation de 60 minutes (exemple).','État':'Proche expiration'}),
      Fiche('e2','Nora Idrissi','Formation B',{'Inclus (min)':'120','Consommé (min)':'120','Solde (min)':'0',
        'Examens inclus':'2','Examens consommés':'1','Validité':jour(maintenant.add(const Duration(days:8))),
        'Historique':'Une séance effectuée et une absence décomptée.','État':'Épuisé'})],
    Vue.calendrier:[Fiche('l1','Salma Amrani','Conduite en ville',{
      'Date':date,'Heure':'10:00','Durée (min)':'60','Moniteur':'Yassine',
      'Élève ID':'e1','Moniteur ID':'u1','Véhicule':'DEMO-01','Véhicule ID':'v1','Catégorie':'B','Boîte':'Manuelle','Statut':'Planifiée'}),
      for(final i in [1,2,3])Fiche('h$i','Nora Idrissi','Conduite en ville',{
        'Date':jour(maintenant.subtract(Duration(days:i))),'Heure':'09:00','Durée (min)':'60',
        'Élève ID':'e2','Moniteur ID':'u1','Moniteur':'Yassine','Véhicule':'DEMO-02','Véhicule ID':'v2',
        'Catégorie':'B','Boîte':'Manuelle','Statut':['Terminée','Absent','Annulée'][i-1]})],
    Vue.flotte:[for(final i in [1,2,3]) Fiche('v$i','DEMO-0$i','Véhicule école',{
      'Immatriculation':'DEMO-0$i','Marque':'Dacia','Modèle':'Sandero','Catégorie':'B',
      'Boîte':'Manuelle','Kilométrage':'42000','Statut':i==3?'Maintenance':'Disponible',
      'Assurance':jour(maintenant.add(const Duration(days:18))),
      'Contrôle technique':jour(maintenant.add(const Duration(days:90))),
      'Entretien':i==3?'Vidange en cours':'Révision effectuée','Incidents':'Aucun déclaré','Réparations':'Aucune'})],
    Vue.demandes:[Fiche('d1','Salma Amrani','Report de séance',{
      'Leçon':'l1','Créneau demandé':'${date}T14:00','Date':date,'Motif':'Indisponibilité personnelle','Statut':'En attente'})],
    Vue.utilisateurs:[const Fiche('e1','Salma Amrani','Élève',{'Rôle':'Élève','Statut':'Actif'}),
      const Fiche('e2','Nora Idrissi','Élève',{'Rôle':'Élève','Statut':'Actif'}),const Fiche('u1','Yassine','Moniteur',{
      'Rôle':'Moniteur','Statut':'Actif','Contact':'yassine@example.invalid','Droit/lecturePlanning':'Autorisé','Droit/lectureRapport':'Refusé'})],
    Vue.notifications:[],Vue.audit:[],Vue.examens:[Fiche('ex1','Nora Idrissi','Admis',{'Élève ID':'e2','Date':jour(maintenant.subtract(const Duration(days:2))),'Lieu':'Centre','Convocation':'Session B','Résultat':'Admis'})],Vue.messages:[],Vue.interventions:[],
    Vue.ecole:[const Fiche('ecole','EduDrive Démo','Auto-école',{'Nom':'EduDrive Démo','Adresse':'Centre','Horaires':'09 h – 17 h','Rendez-vous':'Accueil','Catégories':'B'})],
    Vue.personnel:[const Fiche('u1','Yassine','Moniteur',{'Nom':'Yassine','Fonction':'Moniteur','Habilitations':'B','Horaires':'09 h – 17 h','Minutes disponibles par jour':'480'})],
    Vue.catalogue:[const Fiche('o1','Formation B','120 minutes',{'Nom':'Formation B','Minutes incluses':'120','Examens inclus':'2','Validité en jours':'90'})],
    Vue.typesLecon:[const Fiche('t1','Conduite en ville','B',{'Nom':'Conduite en ville','Catégorie':'B','Durée (min)':'60'})],
    Vue.competences:[const Fiche('c1','Stationnement','Manœuvres',{'Nom':'Stationnement','Domaine':'Manœuvres','Description':'Se garer en sécurité','Évaluations':'3','À renforcer':'1'})],
    Vue.disponibilites:[Fiche('dispo1','Yassine','Congé demandé',{'Moniteur ID':'u1','Date':jour(maintenant.add(const Duration(days:5))),'Statut':'En attente'})],
    Vue.questions:[]
  };
}
