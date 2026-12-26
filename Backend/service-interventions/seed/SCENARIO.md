# SCENARIO.md

| Étape | Action dans le front | Résultat attendu |
|---|---|---|
| 1 | Liste/filtres | 10 demandes (IDs 101-110) affichées |
| 2 | Création valide | Demande créée, statut OPEN |
| 3 | Création invalide | Erreur 400 |
| 4 | Modif/Suppr | Mise à jour/Suppr OK |
| 5 | Affectation R1 (101) | Succès |
| 6 | Affectation R3 (103) | Succès |
| 7 | Estimation R2 (102) | Enregistrement OK |
| 8 | Réservation (bon) | Acceptée |
| 9 | Réservation (0) | Erreur 409 |
| 10 | CRUD pièces | Ajout/Suppression OK |
| 11 | Création (V/N) | OK / 422 |
| 12 | Clôture R6 (106) | COMPLETED |
| 13 | Clôture R7 (107) | FAILED |
| 14 | Clôture R1 (101) | Bouton désactivé |
| 15 | Événement réappro | Mise à jour part_usages |
| 16 | Événement indisponible | Affectation R4 (104) supprimée |
