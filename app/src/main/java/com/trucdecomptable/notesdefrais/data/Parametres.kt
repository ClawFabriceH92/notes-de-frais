package com.trucdecomptable.notesdefrais.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the app remembers about its owner and their vehicle. Kept in
 * SharedPreferences as one JSON blob: one read at startup, no database round
 * trip, and a plain-text file that can be inspected or backed up.
 */
data class Parametres(
    val nom: String = "",
    val prenom: String = "",
    val societe: String = "",
    val adresse: String = "",
    val siret: String = "",
    /** Where the export ZIP is mailed by default. Empty means "ask each time". */
    val emailDestinataire: String = "",
    val plaque: String = "",
    val categorieVehicule: String = CategorieVehicule.VOITURE.name,
    val puissanceFiscale: Int = 5,
    val electrique: Boolean = false,
    /** Kilometres already driven this year for business: picks the rate bracket. */
    val kmAnnuels: Int = 0,
    /**
     * Année civile à laquelle se rattache [kmAnnuels]. Un trajet d'une autre
     * année repart de zéro : on n'additionne pas deux exercices. Absent d'un
     * paramétrage plus ancien = l'année en cours, pour que le cumul déjà saisi
     * reste valable tel quel.
     */
    val kmAnnee: Int = CumulAnnuelKm.anneeCourante(),
    /**
     * Barème kilométrique appliqué, officiel par défaut. Sérialisé avec les
     * paramètres ; un JSON sans ce champ garde le barème officiel.
     */
    val baremeKm: BaremePersonnalise = BaremePersonnalise.OFFICIEL,
    val deviseDefaut: String = "EUR",
    /** 2000 = 20 %. */
    val tvaDefautBp: Int = 2000,
    /** Paris and the 92/93/94 departments have higher accommodation ceilings. */
    val zoneParis: Boolean = false,
    /** SHA-256 of the access code, empty when the app is not locked. */
    val codeAccesHash: String = "",
    /** Cards and other ways to pay, as Fabrice names them ("CB BNP", "CB perso"). */
    val moyensPaiement: List<String> = MOYENS_PAIEMENT_DEFAUT,
    /**
     * Organismes de formation proposés sur une dépense. Liste permanente, mais
     * la dépense garde le nom qu'elle portait : en retirer un ici ne change
     * rien aux dépenses déjà enregistrées.
     */
    val organismes: List<String> = ORGANISMES_DEFAUT,
    /** Pre-selected in the expense form; empty means "nothing pre-selected". */
    val moyenPaiementDefaut: String = MOYENS_PAIEMENT_DEFAUT.first(),
    /** Set once the expenses recorded before the feature got the default card. */
    val paiementRempliAuto: Boolean = false,
    /** Open the attachment full screen as soon as an expense is opened. */
    val pieceEnGrand: Boolean = true,
    /** Set once the attachment-first default was pushed to an existing install. */
    val pieceEnGrandV2: Boolean = false,
    /** Société (profil) sur laquelle on travaille : ses projets, ses exports. */
    val profilCourant: Long = 0,
    /** Set once the "payé par un tiers" default was merged into an old list. */
    val moyensPaiementV2: Boolean = false,
    /**
     * Coupe le fond des photos de justificatif : seule la zone du ticket est
     * conservée. Désactivable dans le paramétrage.
     */
    val recadrageAuto: Boolean = true,
    /**
     * Nom du projet inscrit en tête de chaque page des PDF de justificatif,
     * dans un bandeau plein (texte blanc sur fond vert) : une feuille imprimée
     * reste rattachée à sa mission. Option du paramétrage.
     */
    val nomProjetSurPdf: Boolean = true,
    /**
     * Proposer la ville de la dépense à partir du GPS. **Désactivée par
     * défaut** : la géolocalisation d'un salarié est une donnée personnelle,
     * elle suppose un accord explicite (texte de consentement dans le
     * paramétrage). Quand elle est active, seule la ville est enregistrée sur la
     * dépense ; la position n'est pas conservée.
     */
    val geolocalisation: Boolean = false,
) {
    val verrouillageActif: Boolean get() = codeAccesHash.isNotBlank()

    val categorie: CategorieVehicule get() = runCatching { CategorieVehicule.valueOf(categorieVehicule) }
        .getOrDefault(CategorieVehicule.VOITURE)

    /** "Fabrice Heuvrard" or the company when there is one. */
    val identite: String
        get() = listOf(prenom, nom).filter { it.isNotBlank() }.joinToString(" ")

    val mention: String
        get() = when {
            societe.isNotBlank() && identite.isNotBlank() -> "$societe · $identite"
            societe.isNotBlank() -> societe
            identite.isNotBlank() -> identite
            else -> "Notes de frais"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("nom", nom)
        put("prenom", prenom)
        put("societe", societe)
        put("adresse", adresse)
        put("siret", siret)
        put("emailDestinataire", emailDestinataire)
        put("plaque", plaque)
        put("categorieVehicule", categorieVehicule)
        put("puissanceFiscale", puissanceFiscale)
        put("electrique", electrique)
        put("kmAnnuels", kmAnnuels)
        put("kmAnnee", kmAnnee)
        put("baremeKm", baremeKm.versJson())
        put("deviseDefaut", deviseDefaut)
        put("tvaDefautBp", tvaDefautBp)
        put("zoneParis", zoneParis)
        put("codeAccesHash", codeAccesHash)
        put("moyensPaiement", JSONArray(moyensPaiement))
        put("organismes", JSONArray(organismes))
        put("moyenPaiementDefaut", moyenPaiementDefaut)
        put("paiementRempliAuto", paiementRempliAuto)
        put("pieceEnGrand", pieceEnGrand)
        put("pieceEnGrandV2", pieceEnGrandV2)
        put("profilCourant", profilCourant)
        put("moyensPaiementV2", moyensPaiementV2)
        put("recadrageAuto", recadrageAuto)
        put("nomProjetSurPdf", nomProjetSurPdf)
        put("geolocalisation", geolocalisation)
    }

    companion object {
        /** Enough to be usable on the first launch; renamed in the settings. */
        val MOYENS_PAIEMENT_DEFAUT = listOf("CB", "Espèces", "Payé par un tiers")

        /**
         * Les organismes que Fabrice retrouve le plus souvent. La liste se
         * complète et se vide dans le paramétrage ; un nom saisi librement sur
         * une dépense n'entre pas ici tout seul.
         */
        val ORGANISMES_DEFAUT = listOf("FOROM", "CNCC Formation")

        fun depuisJson(json: JSONObject): Parametres = Parametres(
            nom = json.optString("nom", ""),
            prenom = json.optString("prenom", ""),
            societe = json.optString("societe", ""),
            adresse = json.optString("adresse", ""),
            siret = json.optString("siret", ""),
            emailDestinataire = json.optString("emailDestinataire", ""),
            plaque = json.optString("plaque", ""),
            categorieVehicule = json.optString("categorieVehicule", CategorieVehicule.VOITURE.name),
            puissanceFiscale = json.optInt("puissanceFiscale", 5),
            electrique = json.optBoolean("electrique", false),
            kmAnnuels = json.optInt("kmAnnuels", 0),
            // Rétrocompatibilité : sans année de cumul, on considère l'année en
            // cours, ce qui garde le cumul d'une install existante.
            kmAnnee = json.optInt("kmAnnee", CumulAnnuelKm.anneeCourante()),
            // Sans champ barème (paramétrage d'avant cette version), le barème
            // officiel s'applique : aucune sauvegarde n'est rejetée.
            baremeKm = json.optJSONObject("baremeKm")
                ?.let { BaremePersonnalise.depuisJson(it) }
                ?: BaremePersonnalise.OFFICIEL,
            deviseDefaut = json.optString("deviseDefaut", "EUR"),
            tvaDefautBp = json.optInt("tvaDefautBp", 2000),
            zoneParis = json.optBoolean("zoneParis", false),
            codeAccesHash = json.optString("codeAccesHash", ""),
            moyensPaiement = json.optJSONArray("moyensPaiement")?.let { tableau ->
                (0 until tableau.length())
                    .mapNotNull { tableau.optString(it).trim().takeIf(String::isNotEmpty) }
                    .distinct()
            } ?: MOYENS_PAIEMENT_DEFAUT,
            organismes = json.optJSONArray("organismes")?.let { tableau ->
                (0 until tableau.length())
                    .mapNotNull { tableau.optString(it).trim().takeIf(String::isNotEmpty) }
                    .distinct()
            } ?: ORGANISMES_DEFAUT,
            moyenPaiementDefaut = json.optString("moyenPaiementDefaut", MOYENS_PAIEMENT_DEFAUT.first()),
            paiementRempliAuto = json.optBoolean("paiementRempliAuto", false),
            pieceEnGrand = json.optBoolean("pieceEnGrand", true),
            pieceEnGrandV2 = json.optBoolean("pieceEnGrandV2", false),
            profilCourant = json.optLong("profilCourant", 0L),
            moyensPaiementV2 = json.optBoolean("moyensPaiementV2", false),
            recadrageAuto = json.optBoolean("recadrageAuto", true),
            nomProjetSurPdf = json.optBoolean("nomProjetSurPdf", true),
            // Absent d'un paramétrage plus ancien = désactivée : on ne décide
            // jamais de géolocaliser à la place de l'utilisateur.
            geolocalisation = json.optBoolean("geolocalisation", false),
        )
    }
}

class ParametresStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    fun lire(): Parametres {
        val brut = prefs.getString(CLE, null) ?: return Parametres()
        return runCatching { Parametres.depuisJson(JSONObject(brut)) }.getOrDefault(Parametres())
    }

    fun ecrire(parametres: Parametres) {
        prefs.edit().putString(CLE, parametres.toJson().toString()).apply()
    }

    /** Used by the restore path, which replaces the whole settings blob. */
    fun ecrireJson(brut: String) {
        prefs.edit().putString(CLE, brut).apply()
    }

    /** Écriture sûre pour la restauration : attend la fin de l'écriture et dit si elle a réussi. */
    fun ecrireJsonSynchrone(brut: String): Boolean =
        prefs.edit().putString(CLE, brut).commit()

    fun lireJson(): String? = prefs.getString(CLE, null)

    companion object {
        private const val FICHIER = "parametres"
        private const val CLE = "parametres"
    }
}
