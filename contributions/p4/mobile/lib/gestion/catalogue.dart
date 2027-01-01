import 'contrat.dart';
import 'formulaire.dart';

class SaisieGestion {
  final Vue vue;
  final String titre;
  final List<Champ> champs;
  const SaisieGestion(this.vue,this.titre,this.champs);
}

const saisies={
  ActionP4.disponibilite:SaisieGestion(Vue.disponibilites,'Décision de disponibilité',[Champ('Décision',choix:['Approuvée','Refusée']),Champ('Motif')]),
  ActionP4.prolonger:SaisieGestion(Vue.forfaits,'Prolonger la validité',[Champ('Validité'),Champ('Motif')]),
  ActionP4.examen:SaisieGestion(Vue.examens,'Session d’examen',[Champ('Élève ID'),Champ('Date'),Champ('Lieu'),Champ('Convocation'),Champ('Résultat',choix:['Convoqué','Admis','Ajourné'])]),
  ActionP4.message:SaisieGestion(Vue.messages,'Message lié à un dossier ou une leçon',[Champ('Objet lié'),Champ('Destinataire ID'),Champ('Message')]),
  ActionP4.ecole:SaisieGestion(Vue.ecole,'Informations de l’école',[Champ('Nom'),Champ('Adresse'),Champ('Horaires'),Champ('Rendez-vous'),Champ('Catégories')]),
  ActionP4.personnel:SaisieGestion(Vue.personnel,'Membre du personnel',[Champ('Nom'),Champ('Fonction',choix:['Moniteur','Secrétaire','Administrateur']),Champ('Habilitations'),Champ('Horaires'),Champ('Minutes disponibles par jour')]),
  ActionP4.offre:SaisieGestion(Vue.catalogue,'Forfait de formation',[Champ('Nom'),Champ('Minutes incluses'),Champ('Examens inclus'),Champ('Validité en jours')]),
  ActionP4.typeLecon:SaisieGestion(Vue.typesLecon,'Type de leçon',[Champ('Nom'),Champ('Catégorie'),Champ('Durée (min)',choix:['30','60','90'])]),
  ActionP4.competence:SaisieGestion(Vue.competences,'Compétence',[Champ('Nom'),Champ('Domaine'),Champ('Description')]),
  ActionP4.question:SaisieGestion(Vue.questions,'Question de code',[Champ('Question'),Champ('Thème'),Champ('Choix A'),Champ('Choix B'),Champ('Bonne réponse',choix:['A','B']),Champ('Explication')]),
  ActionP4.intervention:SaisieGestion(Vue.interventions,'Événement véhicule',[Champ('Véhicule ID'),Champ('Date'),Champ('Type',choix:['Entretien','Incident','Réparation','Contrôle technique','Assurance']),Champ('Détail'),Champ('Kilométrage'),Champ('Échéance',facultatif:true)])
};
const nomsVues={
  Vue.disponibilites:'Disponibilités et congés',Vue.examens:'Examens pratiques',Vue.messages:'Messagerie',Vue.ecole:'Auto-école',Vue.personnel:'Personnel',
  Vue.catalogue:'Catalogue des forfaits',Vue.typesLecon:'Types de leçons',Vue.competences:'Référentiel des compétences',
  Vue.questions:'Banque de questions',Vue.interventions:'Historique de la flotte'
};
