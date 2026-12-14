# Notes de frais

Application Android de notes de frais : un projet par mission, une photo par
justificatif, un ZIP en sortie (récap Excel + PDF renommés).

## Périmètre validé

- **Projets** : nom libre, on passe de l'un à l'autre, renommage et suppression.
- **Archiver un projet** : différent de le clôturer. Clôturer rend le projet en
  lecture seule mais il reste visible ; archiver le range hors de l'accueil
  (icône archives en haut à droite, avec le nombre). Rien n'est supprimé :
  dépenses et justificatifs restent, et « Restaurer » le remet dans la liste.
  Depuis la v1.11.0, si les justificatifs ne sont jamais partis à la comptabilité,
  l'archivage propose « Envoyer et archiver » (PDF à l'adresse de la société, puis
  archivage) ; on peut aussi archiver sans envoyer. La date du dernier envoi est
  retenue et rappelée sur la fiche du projet (« envoyés le … »).
- **Justificatifs allégés** (v1.13.0) : une photo de plus de 5 Mo est
  ré-encodée à l'entrée (côté le plus long ramené à 2560 px, qualité 85 puis 75
  puis 65 jusqu'à passer sous 5 Mo). La pièce reste lisible pour l'OCR et pour
  la comptabilité, et l'export ne dépasse plus la limite d'un mail pour deux
  photos. Un PDF n'est jamais touché. Le menu d'export du projet propose
  « Alléger les justificatifs (> 5 Mo) » pour les photos déjà enregistrées.
- **Export volumineux** : au-delà de 10 Mo, l'app propose de découper le ZIP en
  autant d'archives qu'il faut pour qu'aucune ne dépasse 10 Mo. Le récap part
  dans la première, les justificatifs sont répartis par taille et l'ordre
  chronologique est conservé dans chaque partie. On peut aussi envoyer tel quel.
- **Plusieurs mails si besoin** (v1.10.0) : un envoi dont les pièces jointes
  dépassent 10 Mo est découpé en plusieurs mails, chacun avec ses fichiers. Le
  premier part tout de suite, les suivants sont proposés un par un après retour
  dans l'app (« Envoi 2 sur 3 ») : la messagerie se valide une fois par mail,
  l'app ne peut pas envoyer à sa place. Vaut pour les ZIP découpés comme pour
  l'envoi des justificatifs en PDF.
- **Corbeille** : supprimer une dépense la jette à la corbeille du projet (icône
  en haut à droite, avec le nombre) au lieu de l'effacer. Elle sort des totaux et
  de l'export, mais garde sa pièce jointe et se restaure en un tap. La
  suppression définitive (ou « Vider ») efface la dépense et son fichier, avec
  confirmation.
- **Prise de vue intégrée** (v1.26.0, recadrage respecté en v1.26.1) : l'aperçu de l'appareil photo est dans
  l'application, avec une **grille** d'alignement (trois tiers, activable) et un
  **recadrage** juste après la photo : quatre coins à glisser, rotation par pas
  de 90°, « Toute la photo » pour revenir au cadre entier. La pièce validée suit
  ensuite le circuit habituel (stockage, OCR). Un cadre resserré à la main
  n'est **pas** recadré une seconde fois par l'OCR ; si la photo est gardée
  entière, le recadrage automatique du réglage s'applique comme avant. L'appareil photo du système ne permet ni grille ni recadrage : ses
  réglages ne s'ouvrent pas à l'application, d'où cet aperçu maison.
- **Capture** : appareil photo, fichier existant (photo **ou PDF**), ou
  **partage depuis une autre app** (mail, galerie, boutique) : le fichier arrive
  directement dans le projet ouvert, et attend le choix d'un projet si aucun
  n'est ouvert. Plusieurs fichiers partagés d'un coup sont acceptés.
- **Justificatif de plusieurs pages** (v1.21.0, question posée avant la photo
  depuis la v1.21.2) : « Prendre une photo » demande d'abord **une seule page ou
  plusieurs pages**. Une seule page : la dépense est créée et la prise de vue
  refermée, comme avant. Plusieurs pages : la première photo crée la dépense, un
  bandeau « Justificatif en cours » la garde ouverte et le bouton
  « Ajouter la page 2 » (puis 3, 4…) enchaîne les vues de la même pièce (facture
  sur deux feuilles, ticket plus facture, note d'hôtel et son annexe) au lieu de
  créer une dépense de plus. « Terminer » referme la prise de vue. Depuis la
  fiche d'une dépense, les mêmes boutons ajoutent une page à la caméra ou un
  fichier. À l'export, **toutes les
  pages d'un justificatif sont réunies dans un seul PDF** (`…_JustifN.pdf`,
  pages numérotées dans l'en-tête) : le ZIP comme l'envoi PDF contiennent donc
  un fichier par justificatif, plus jamais d'annexe séparée.
- **Extraction 100 % locale** (ML Kit, hors ligne, aucune donnée envoyée) :
  date, montant TTC, type de dépense, taux de TVA, devise. Un PDF est rendu page
  par page (3 pages au plus) avant lecture, puisque le moteur ne lit que des
  images ; s'il est protégé ou abîmé, le formulaire s'ouvre et le fichier reste
  joint.
- **Enregistrement direct** quand la date et le montant sont trouvés ; sinon le
  formulaire s'ouvre avec ce qui a été lu, et les champs manquants en clair.
- **Types** : avion, train, taxi, location de voiture, essence, péage, hôtel,
  petit déjeuner, repas midi seul, repas midi avec invité, restaurant soir,
  indemnité km, autres.
  Les dépenses « restaurant midi » d'avant la séparation deviennent « midi seul ».
- **Petit déjeuner** (v1.15.0) : un type à part, pour le petit-déjeuner facturé
  séparément de la chambre. Pas d'invités à saisir. Côté plafond, l'URSSAF n'en
  publie pas de propre : le petit-déjeuner n'existe que dans la ligne « logement
  et petit déjeuner » du grand déplacement (76,60 € Paris et 92/93/94, 56,80 €
  ailleurs, pour la nuitée entière). Facturé seul, il est donc comparé au
  plafond repas au restaurant (21,40 €) et l'alerte de dépassement le signale
  comme les autres repas. Sur un ticket, « petit déjeuner », « petit-déjeuner »,
  « breakfast » ou « formule matin » le reconnaissent ; une note d'hôtel qui
  mentionne le petit-déjeuner entre ses lignes reste une nuitée.
- **Train et avion** : un aller simple ou un aller-retour, à cocher sur la dépense.
- **Repas** : nom et prénom des invités, leur société, motif du repas, pour que la
  dépense reste justifiée sur le plan fiscal.
- **Dates** : saisies et affichées en `jj/mm/aaaa` (le 12/10/2026 s'écrit aussi
  12-10-2026 ou 12/10/26), stockées en ISO pour le tri et les noms de fichiers.
- **Mode de paiement** par dépense : les cartes et autres moyens sont nommés
  dans le paramétrage (plusieurs CB, espèces, virement, **payé par un tiers**), un
  moyen par défaut est proposé sur chaque nouvelle dépense, et le total par moyen
  apparaît dans la synthèse de l'export.
- **Organisme de formation** (v1.14.0) : sur chaque dépense, un organisme se
  coche parmi une **liste permanente** réglée dans le paramétrage (FOROM, CNCC
  Formation au départ, complétable, supprimable) ou se saisit librement. La
  dépense enregistre le **nom** de l'organisme, pas un renvoi vers la liste :
  retirer un organisme du paramétrage ne change rien aux dépenses déjà saisies,
  et son nom continue de s'afficher sur la fiche, dans la liste du projet et
  dans la colonne « Organisme » du récap Excel.
- **Profils de société** : une société par jeu de projets (deux cabinets, deux
  SARL…). L'écran Projets filtre sur la société choisie, l'export reprend son nom,
  son SIRET, son adresse et son destinataire, et **chaque société a son propre
  moyen de paiement par défaut**. La société du projet est rappelée sous le total.
  Supprimer une société ne perd pas ses projets : ils repassent en « sans société ».
- **SIRET** : vérifié par sa clé, puis l'annuaire des entreprises
  (recherche-entreprises.api.gouv.fr) remplit la raison sociale et l'adresse.
- **Devises** : EUR, USD, GBP, CHF avec le taux de la **Banque de France**
  (série BCE), récupéré depuis https://trucdecomptable.fr/taux-devises-bdf.json
  à la **date de la dépense** (repli sur la dernière parité publiée, week-end
  compris), et modifiable à la main.
- **Ventilation HT / TVA** en option, par dépense (20 %, 10 %, 5,5 %, 0 %).
- **Paramétrage** (icône engrenage) : prénom, nom, société, adresse, SIRET,
  email destinataire des exports, plaque, catégorie de véhicule, puissance
  fiscale, électrique ou non, cumul kilométrique annuel, devise et TVA par défaut.
- **Indemnité kilométrique** : le montant n'est pas saisi, il est calculé avec le
  barème fiscal 2026 (voiture, moto, cyclomoteur ; électrique majoré de 20 %),
  péages et stationnement en supplément, et une **feuille de route PDF** est
  générée comme justificatif.
- **Pièces jointes visibles** : vignette dans la liste des dépenses, **PDF
  rendus page par page** (PdfRenderer, sans dépendance) comme les photos, plein
  écran au toucher avec **zoom au pincement ou par boutons**, page suivante pour
  un PDF, bouton « Ouvrir avec… », et pièces multiples par dépense.
- **Recadrage** d'une photo dans la visionneuse : quatre coins à glisser,
  rotation par pas de 90°, la version recadrée devient la pièce principale et
  l'originale est conservée en annexe.
- **Option** : ouvrir la pièce jointe en grand dès qu'on touche une dépense,
  avant le formulaire (paramétrage).
- **Sauvegarde et restauration** : archive complète (base, justificatifs,
  paramétrage), créée à la demande et **automatiquement avant chaque mise à
  jour**, partageable par mail ou vers Drive.
- **Paramétrage seul** : un fichier JSON avec le titulaire, le véhicule, les
  moyens de paiement et les sociétés, **sans aucune dépense**, à sauvegarder et
  restaurer séparément. À la restauration, les sociétés sont rapprochées par nom
  et SIRET (mise à jour ou ajout) et les projets existants ne bougent pas.
- **Rangement** : un projet s'affecte à une société depuis son menu, et une
  dépense se déplace vers un autre projet (jamais vers un projet clôturé) depuis
  sa fiche.
- **Envoi des justificatifs en PDF** (v1.9.0, découpé en plusieurs mails depuis
  la v1.10.0) : depuis un projet, le bouton de
  partage propose soit le ZIP complet, soit **les justificatifs seuls en PDF**,
  sans ZIP ni classeur Excel, adressés à l'email du profil du projet (celui du
  paramétrage si la société n'en a pas). L'envoi rapide (icône e-mail de
  l'accueil) demande d'abord **la société** : chacune a son adresse, la choisir
  remplit le champ « À » et restreint les projets proposés à ceux de cette
  société ; l'adresse reste modifiable pour un envoi ponctuel. Depuis la
  v1.22.0, cette fenêtre permet aussi de **prendre une photo** (icône e-mail de
  l'accueil, section « Photos à joindre ») : la pièce part en PDF avec l'envoi,
  sans créer de dépense ni de projet, et « Ajouter la page 2 » complète la même
  pièce. Les photos prises ainsi sont effacées une fois le mail remis à la
  messagerie. Depuis la v1.22.1, **dès qu'une photo est jointe, seules ces photos
  partent** : le choix « Toute la société / Un projet » disparaît, puisque la
  fenêtre sert alors à envoyer un ou deux justificatifs précis, pas le solde de
  la société. L'adresse visée est rappelée sur la
  fiche du projet (« PDF → … ») et sous chaque société dans le paramétrage. Une
  photo est convertie en PDF avec son nom de fichier en haut de page, un PDF est
  joint tel quel ; les noms restent ceux du ZIP (`…_JustifN`).
- **Nom du projet sur les PDF** (v1.23.0, option du paramétrage, active par
  défaut) : chaque page de justificatif porte en tête un **bandeau plein vert
  avec le nom du projet en blanc gras** (« Projet : Mission Paris »). Le fond est
  peint avant le texte, sans transparence : le nom reste lisible quel que soit
  le fond de la photo, à l'impression comme au scanner, et une feuille séparée
  du reste se rattache à sa mission. Sous le bandeau, le nom du fichier reste
  inscrit en petit. Le réglage « Nom du projet en tête des PDF » se coupe dans
  le paramétrage, section « Pièces jointes » : les pages reprennent alors leur
  en-tête d'origine. Un PDF joint seul est ré-imprimé en image quand le bandeau
  est demandé (sinon il est recopié tel quel, texte conservé). L'envoi rapide
  de photos, qui n'a pas de projet, part sans bandeau.
- **Export ZIP par projet** :
  - `recap.xlsx` : feuille « Dépenses » (détail + total, colonnes « N° » qui
    numérote les justificatifs dans l'ordre du ZIP, « Paiement », « Trajet »,
    « Invités », « Société invités », « Motif » et le **nom exact du fichier
    joint**, annexes comprises) et feuille « Synthèse » (société du profil, SIRET,
    adresse, par type, par moyen de paiement, dont TVA) ;
  - un PDF par dépense, nommé `Projet_AAAA-MM-JJ_type_montantDEVISE.pdf`,
    par exemple `Mission_Paris_2026-10-12_hotel_248.50EUR.pdf`. Les pièces
    supplémentaires suivent en `_annexe2`, `_annexe3`… et deux dépenses qui
    donneraient le même nom sont suffixées `_2`.

## Taux de change (trucdecomptable.fr)

Les parités viennent de la Banque de France, publiées par le site de Fabrice :

- source : `https://webstat.banque-france.fr/export/csv-columns/fr/selection/5385698`
  (série EXR, source BCE, parité = nombre d'unités de devise pour 1 €) ;
- `scripts/maj_taux_bdf.py` télécharge ce CSV, le convertit en
  `{date: {DEVISE: parité}}` (12 ans d'historique, 30 devises, ~1,2 Mo), le
  dépose par FTP à la racine du site et vérifie l'URL publique ;
- publié ici : `https://trucdecomptable.fr/taux-devises-bdf.json` ;
- l'app le télécharge une fois puis le rafraîchit toutes les 20 h, et applique
  la parité du jour de la dépense (ou la dernière publiée avant, 7 jours max) ;
- cron quotidien ARGOS à 6 h 10 (`taux-bdf-quotidien`), silencieux si tout va
  bien, alerte si le fichier ne bouge plus.

## Mise à jour intégrée

Même mécanisme qu'ollamachat : le workflow publie une release roulante tag
`latest` contenant `app-release.apk` et `version.json`. L'app lit d'abord
`version.json` (un simple téléchargement d'asset, sans le quota de 60 requêtes
par heure de l'API GitHub), puis l'API en secours. Téléchargement direct avec
vérification des octets `PK`, puis installation par FileProvider.

**Quand la vérification tourne** : au démarrage, puis toutes les 30 minutes
tant que l'app reste ouverte (plancher d'une heure côté `UpdateManager`), et à
la demande via l'icône nuage de l'écran Projets.

**Ce qui est automatique** : la détection, et le téléchargement de l'APK
lorsque le réseau n'est pas facturé (Wi-Fi). Sur données mobiles, le
téléchargement reste un bouton. L'installation, elle, demande toujours le tap
« Installer » puis la confirmation Android : le système interdit une
installation silencieuse.

Le dépôt doit rester **public**, sinon les assets de release répondent 404.

## Build

```bash
export ANDROID_HOME=/opt/android-sdk
./gradlew testDebugUnitTest assembleRelease
```

APK : `app/build/outputs/apk/release/app-release.apk`.

Signature : keystore `notesdefrais-release.keystore` (alias `notesdefrais`),
empreinte SHA-256 `7A:AD:68:FF:1F:21:30:F3:E3:DC:B8:B7:D0:C8:4C:29:81:A9:D2:9C:75:D2:89:4C:27:9E:CF:D9:3D:59:99:C9`.
Secrets CI : `NOTESDEFRAIS_KEYSTORE_B64`, `NOTESDEFRAIS_KEYSTORE_PASSWORD`,
`NOTESDEFRAIS_KEY_ALIAS`, `NOTESDEFRAIS_KEY_PASSWORD`.

## Tests

116 tests unitaires JVM : lecture des tickets (15 cas, dont le petit déjeuner
et la note d'hôtel qui le mentionne), générateur xlsx
(vérifié en dézippant le classeur), nommage et numérotation des justificatifs,
dates françaises (saisie et affichage), aller-retour et invités d'un repas,
profils de société dans l'export, validation du SIRET, conversion de devises,
ventilation TVA, barème kilométrique 2026 (exemples officiels de
l'administration), plafonds d'exonération URSSAF 2026, détection de doublons,
comparaison de versions et lecture du manifeste de MAJ, paramétrage des moyens de
paiement, et organisme de formation (nom conservé quand la liste du paramétrage
change).

## Technique

Kotlin · Jetpack Compose · Room · ML Kit Text Recognition · PdfDocument ·
OkHttp · minSdk 26 · targetSdk 35. Aucune dépendance pour produire le .xlsx :
les parties SpreadsheetML sont écrites directement.
