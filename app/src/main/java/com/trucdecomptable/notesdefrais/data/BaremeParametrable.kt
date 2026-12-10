package com.trucdecomptable.notesdefrais.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Barème kilométrique paramétrable.
 *
 * Les valeurs officielles (economie.gouv.fr / URSSAF, article 6 B de l'annexe IV
 * au CGI) sont définies UNE SEULE FOIS ici : elles servent de défaut, et
 * [BaremeKm] ne fait plus que les lire. Un barème saisi dans le paramétrage est
 * stocké en JSON avec les [Parametres] ; un JSON plus ancien, sans ce champ,
 * retombe sur [OFFICIEL] (aucune install existante n'est cassée).
 *
 * Les coefficients de la table « électrique » sont ceux du barème officiel, la
 * majoration de 20 % y est déjà comprise : rien n'est recalculé à l'affichage,
 * ce que Fabrice saisit est exactement ce qui est appliqué.
 */
data class LigneBareme(
    /** Puissance fiscale haute de la ligne ; [Int.MAX_VALUE] pour « et plus ». */
    val cvMax: Int,
    val coef1: Double,
    val coef2: Double,
    /** Forfait de la 2e tranche, en euros (la 1re et la 3e n'en ont pas). */
    val forfait2: Double,
    val coef3: Double,
) {
    fun versJson(): JSONObject = JSONObject().apply {
        put("cvMax", cvMax)
        put("coef1", coef1)
        put("coef2", coef2)
        put("forfait2", forfait2)
        put("coef3", coef3)
    }

    companion object {
        /** Rend null dès qu'une valeur manque : l'appelant retombe alors sur l'officiel. */
        fun depuisJson(json: JSONObject?): LigneBareme? {
            json ?: return null
            val cvMax = json.optInt("cvMax", -1)
            if (cvMax < 0) return null
            // optDouble rend NaN quand la clé manque ou n'est pas un nombre.
            val coef1 = json.optDouble("coef1", Double.NaN)
            val coef2 = json.optDouble("coef2", Double.NaN)
            val forfait2 = json.optDouble("forfait2", Double.NaN)
            val coef3 = json.optDouble("coef3", Double.NaN)
            if (coef1.isNaN() || coef2.isNaN() || forfait2.isNaN() || coef3.isNaN()) return null
            return LigneBareme(cvMax, coef1, coef2, forfait2, coef3)
        }
    }
}

/** Les constantes officielles, seules valeurs recopiées dans le code. */
internal object BaremeOfficiel {
    const val ANNEE = 2026

    const val VOITURE_BORNE1 = 5000
    const val VOITURE_BORNE2 = 20000
    const val MOTO_BORNE1 = 3000
    const val MOTO_BORNE2 = 6000

    /**
     * Le cyclomoteur n'a que deux tranches : 0,315 €/km jusqu'à 3 000 km, puis
     * 0,079 €/km + 711 € sans limite haute. Il n'y a pas de troisième borne.
     */
    const val CYCLO_BORNE1 = 3000

    val VOITURE_THERMIQUE = listOf(
        LigneBareme(3, 0.529, 0.316, 1065.0, 0.370),
        LigneBareme(4, 0.606, 0.340, 1330.0, 0.407),
        LigneBareme(5, 0.636, 0.357, 1395.0, 0.427),
        LigneBareme(6, 0.665, 0.374, 1457.0, 0.447),
        LigneBareme(Int.MAX_VALUE, 0.697, 0.394, 1515.0, 0.470),
    )

    val VOITURE_ELECTRIQUE = listOf(
        LigneBareme(3, 0.635, 0.379, 1278.0, 0.444),
        LigneBareme(4, 0.727, 0.408, 1596.0, 0.488),
        LigneBareme(5, 0.763, 0.428, 1674.0, 0.512),
        LigneBareme(6, 0.798, 0.449, 1748.0, 0.536),
        LigneBareme(Int.MAX_VALUE, 0.836, 0.473, 1818.0, 0.564),
    )

    val MOTO_THERMIQUE = listOf(
        LigneBareme(2, 0.395, 0.099, 891.0, 0.248),
        LigneBareme(5, 0.468, 0.082, 1158.0, 0.275),
        LigneBareme(Int.MAX_VALUE, 0.606, 0.079, 1583.0, 0.343),
    )

    val MOTO_ELECTRIQUE = listOf(
        LigneBareme(2, 0.474, 0.119, 1069.0, 0.298),
        LigneBareme(5, 0.562, 0.098, 1390.0, 0.330),
        LigneBareme(Int.MAX_VALUE, 0.727, 0.095, 1900.0, 0.412),
    )

    /** Le cyclomoteur n'a qu'une ligne : ni la puissance fiscale ni le CV ne changent le taux. */
    val CYCLO_THERMIQUE = listOf(
        LigneBareme(Int.MAX_VALUE, 0.315, 0.079, 711.0, 0.0),
    )

    val CYCLO_ELECTRIQUE = listOf(
        LigneBareme(Int.MAX_VALUE, 0.378, 0.095, 853.0, 0.0),
    )
}

data class BaremePersonnalise(
    val annee: Int = BaremeOfficiel.ANNEE,
    val voitureBorne1: Int = BaremeOfficiel.VOITURE_BORNE1,
    val voitureBorne2: Int = BaremeOfficiel.VOITURE_BORNE2,
    val motoBorne1: Int = BaremeOfficiel.MOTO_BORNE1,
    val motoBorne2: Int = BaremeOfficiel.MOTO_BORNE2,
    val cycloBorne1: Int = BaremeOfficiel.CYCLO_BORNE1,
    /** Sans objet : le cyclomoteur n'a que deux tranches, aucune borne haute. */
    val cycloBorne2: Int = 0,
    val voitureThermique: List<LigneBareme> = BaremeOfficiel.VOITURE_THERMIQUE,
    val voitureElectrique: List<LigneBareme> = BaremeOfficiel.VOITURE_ELECTRIQUE,
    val motoThermique: List<LigneBareme> = BaremeOfficiel.MOTO_THERMIQUE,
    val motoElectrique: List<LigneBareme> = BaremeOfficiel.MOTO_ELECTRIQUE,
    val cycloThermique: List<LigneBareme> = BaremeOfficiel.CYCLO_THERMIQUE,
    val cycloElectrique: List<LigneBareme> = BaremeOfficiel.CYCLO_ELECTRIQUE,
) {

    fun lignes(categorie: CategorieVehicule, electrique: Boolean): List<LigneBareme> =
        when (categorie) {
            CategorieVehicule.VOITURE -> if (electrique) voitureElectrique else voitureThermique
            CategorieVehicule.MOTO -> if (electrique) motoElectrique else motoThermique
            CategorieVehicule.CYCLO -> if (electrique) cycloElectrique else cycloThermique
        }

    fun bornes(categorie: CategorieVehicule): Pair<Int, Int> = when (categorie) {
        CategorieVehicule.VOITURE -> voitureBorne1 to voitureBorne2
        CategorieVehicule.MOTO -> motoBorne1 to motoBorne2
        CategorieVehicule.CYCLO -> cycloBorne1 to cycloBorne2
    }

    /** Remplace le tableau d'une catégorie et d'une énergie, sans toucher aux autres. */
    fun avecLignes(
        categorie: CategorieVehicule,
        electrique: Boolean,
        lignes: List<LigneBareme>,
    ): BaremePersonnalise = when (categorie) {
        CategorieVehicule.VOITURE ->
            if (electrique) copy(voitureElectrique = lignes) else copy(voitureThermique = lignes)
        CategorieVehicule.MOTO ->
            if (electrique) copy(motoElectrique = lignes) else copy(motoThermique = lignes)
        CategorieVehicule.CYCLO ->
            if (electrique) copy(cycloElectrique = lignes) else copy(cycloThermique = lignes)
    }

    fun avecBornes(categorie: CategorieVehicule, borne1: Int, borne2: Int): BaremePersonnalise =
        when (categorie) {
            CategorieVehicule.VOITURE -> copy(voitureBorne1 = borne1, voitureBorne2 = borne2)
            CategorieVehicule.MOTO -> copy(motoBorne1 = borne1, motoBorne2 = borne2)
            CategorieVehicule.CYCLO -> copy(cycloBorne1 = borne1, cycloBorne2 = borne2)
        }

    /**
     * Contrôles de saisie, en français et sans exception : chaque message dit
     * quelle ligne et quel champ corriger. Une liste vide = barème utilisable.
     */
    fun erreurs(): List<String> {
        val liste = mutableListOf<String>()
        if (annee !in 1000..9999) {
            liste += "L'année du barème doit être saisie sur 4 chiffres (par exemple 2026)."
        }
        controleBornes("Voiture", CategorieVehicule.VOITURE, voitureBorne1, voitureBorne2, liste)
        controleBornes("Moto", CategorieVehicule.MOTO, motoBorne1, motoBorne2, liste)
        controleBornes("Cyclomoteur", CategorieVehicule.CYCLO, cycloBorne1, cycloBorne2, liste)
        controleLignes("Voiture", CategorieVehicule.VOITURE, voitureThermique, "thermique", liste)
        controleLignes("Voiture", CategorieVehicule.VOITURE, voitureElectrique, "électrique", liste)
        controleLignes("Moto", CategorieVehicule.MOTO, motoThermique, "thermique", liste)
        controleLignes("Moto", CategorieVehicule.MOTO, motoElectrique, "électrique", liste)
        controleLignes("Cyclomoteur", CategorieVehicule.CYCLO, cycloThermique, "thermique", liste)
        controleLignes("Cyclomoteur", CategorieVehicule.CYCLO, cycloElectrique, "électrique", liste)
        return liste
    }

    fun valide(): Boolean = erreurs().isEmpty()

    private fun controleBornes(
        nom: String,
        categorie: CategorieVehicule,
        borne1: Int,
        borne2: Int,
        liste: MutableList<String>,
    ) {
        if (borne1 <= 0) liste += "$nom : la première borne doit être supérieure à 0 km."
        // Un barème à deux tranches n'a pas de seconde borne : ne pas la juger.
        if (categorie.tranches >= 3 && borne2 <= borne1) {
            liste += "$nom : les bornes doivent être croissantes (la seconde doit dépasser la première)."
        }
    }

    private fun controleLignes(
        nom: String,
        categorie: CategorieVehicule,
        lignes: List<LigneBareme>,
        energie: String,
        liste: MutableList<String>,
    ) {
        if (lignes.isEmpty()) {
            liste += "$nom ($energie) : le tableau doit contenir au moins une ligne."
            return
        }
        var precedent = 0
        lignes.forEach { ligne ->
            val libelle = libelleLigne(categorie, lignes, ligne)
            if (ligne.cvMax <= precedent) {
                liste += "$nom ($energie) : les puissances fiscales doivent être croissantes."
            }
            if (ligne.cvMax != Int.MAX_VALUE) precedent = ligne.cvMax
            controleCoef("$nom $libelle ($energie)", "1re tranche", ligne.coef1, liste)
            controleCoef("$nom $libelle ($energie)", "2e tranche", ligne.coef2, liste)
            // Le cyclomoteur s'arrête à deux tranches : son coefficient de
            // 3e tranche n'existe pas et n'est donc pas contrôlé.
            if (categorie.tranches >= 3) {
                controleCoef("$nom $libelle ($energie)", "3e tranche", ligne.coef3, liste)
            }
            if (ligne.forfait2 < 0) {
                liste += "$nom $libelle ($energie) : le forfait de la 2e tranche ne peut pas être négatif."
            }
        }
        if (lignes.last().cvMax != Int.MAX_VALUE) {
            liste += "$nom ($energie) : la dernière ligne doit couvrir les puissances supérieures."
        }
    }

    private fun controleCoef(prefixe: String, tranche: String, valeur: Double, liste: MutableList<String>) {
        if (!valeur.isFinite() || valeur <= 0.0) {
            liste += "$prefixe : le coefficient de la $tranche doit être supérieur à 0."
        }
    }

    fun versJson(): JSONObject = JSONObject().apply {
        put("annee", annee)
        put(
            "voiture",
            JSONObject().apply {
                put("borne1", voitureBorne1)
                put("borne2", voitureBorne2)
                put("thermique", JSONArray(voitureThermique.map { it.versJson() }))
                put("electrique", JSONArray(voitureElectrique.map { it.versJson() }))
            },
        )
        put(
            "moto",
            JSONObject().apply {
                put("borne1", motoBorne1)
                put("borne2", motoBorne2)
                put("thermique", JSONArray(motoThermique.map { it.versJson() }))
                put("electrique", JSONArray(motoElectrique.map { it.versJson() }))
            },
        )
        put(
            "cyclo",
            JSONObject().apply {
                put("borne1", cycloBorne1)
                put("borne2", cycloBorne2)
                put("thermique", JSONArray(cycloThermique.map { it.versJson() }))
                put("electrique", JSONArray(cycloElectrique.map { it.versJson() }))
            },
        )
    }

    companion object {
        /** Barème officiel livré avec l'app : c'est aussi la valeur par défaut. */
        val OFFICIEL = BaremePersonnalise()

        /**
         * Relit un barème enregistré. Rend null (et non un barème à moitié
         * rempli) dès qu'une table manque : l'appelant garde alors l'officiel.
         */
        fun depuisJson(json: JSONObject?): BaremePersonnalise? {
            json ?: return null
            val voiture = json.optJSONObject("voiture") ?: return null
            val moto = json.optJSONObject("moto") ?: return null
            val cyclo = json.optJSONObject("cyclo") ?: return null
            val annee = json.optInt("annee", -1)
            if (annee < 1000 || annee > 9999) return null
            val voitureThermique = lignesDe(voiture, "thermique") ?: return null
            val voitureElectrique = lignesDe(voiture, "electrique") ?: return null
            val motoThermique = lignesDe(moto, "thermique") ?: return null
            val motoElectrique = lignesDe(moto, "electrique") ?: return null
            val cycloThermique = lignesDe(cyclo, "thermique") ?: return null
            val cycloElectrique = lignesDe(cyclo, "electrique") ?: return null
            val bareme = BaremePersonnalise(
                annee = annee,
                voitureBorne1 = voiture.optInt("borne1", BaremeOfficiel.VOITURE_BORNE1),
                voitureBorne2 = voiture.optInt("borne2", BaremeOfficiel.VOITURE_BORNE2),
                motoBorne1 = moto.optInt("borne1", BaremeOfficiel.MOTO_BORNE1),
                motoBorne2 = moto.optInt("borne2", BaremeOfficiel.MOTO_BORNE2),
                cycloBorne1 = cyclo.optInt("borne1", BaremeOfficiel.CYCLO_BORNE1),
                cycloBorne2 = cyclo.optInt("borne2", 0),
                voitureThermique = voitureThermique,
                voitureElectrique = voitureElectrique,
                motoThermique = motoThermique,
                motoElectrique = motoElectrique,
                cycloThermique = cycloThermique,
                cycloElectrique = cycloElectrique,
            )
            // Un barème relu mais inutilisable (coefficient à 0, bornes
            // inversées) ferait un calcul faux : on préfère l'officiel.
            return bareme.takeIf { it.valide() }
        }

        private fun lignesDe(groupe: JSONObject, cle: String): List<LigneBareme>? {
            val tableau = groupe.optJSONArray(cle) ?: return null
            if (tableau.length() == 0) return null
            return (0 until tableau.length()).map { index ->
                LigneBareme.depuisJson(tableau.optJSONObject(index)) ?: return null
            }
        }

        /**
         * « 3 CV et moins », « 4 CV », « 7 CV et plus », « 3 à 5 CV » : le
         * libellé suit la place de la ligne dans le tableau, pas une table en
         * dur, pour rester juste si les bornes changent.
         */
        fun libelleLigne(categorie: CategorieVehicule, lignes: List<LigneBareme>, ligne: LigneBareme): String {
            if (categorie == CategorieVehicule.CYCLO) return "Cyclomoteur"
            val index = lignes.indexOf(ligne)
            if (index < 0) return "${ligne.cvMax} CV"
            val precedent = lignes.getOrNull(index - 1)?.cvMax ?: 0
            return when {
                index == 0 -> "${ligne.cvMax} CV et moins"
                ligne.cvMax == Int.MAX_VALUE -> "${precedent + 1} CV et plus"
                precedent + 1 == ligne.cvMax -> "${ligne.cvMax} CV"
                else -> "${precedent + 1} à ${ligne.cvMax} CV"
            }
        }
    }
}

/**
 * Cumul annuel de kilomètres : il appartient à une année civile. Un trajet
 * d'une autre année repart de zéro, sinon on additionnerait deux exercices et
 * la tranche du barème serait fausse.
 */
object CumulAnnuelKm {

    fun anneeCourante(): Int = LocalDate.now().year

    /** Cumul à utiliser pour un trajet : 0 s'il vient d'une autre année. */
    fun pourTrajet(kmAnnuels: Int, anneeCumul: Int, anneeTrajet: Int): Int =
        if (anneeCumul == anneeTrajet) kmAnnuels.coerceAtLeast(0) else 0

    /**
     * Cumul et année après un trajet.
     *
     * Un trajet plus ancien que le cumul enregistré ne le touche pas : une
     * saisie antidatée ne doit pas effacer l'exercice en cours. Un trajet d'une
     * année postérieure ouvre le nouvel exercice avec cette seule distance.
     */
    fun apresTrajet(kmAnnuels: Int, anneeCumul: Int, anneeTrajet: Int, distanceKm: Int): Pair<Int, Int> {
        val distance = distanceKm.coerceAtLeast(0)
        return when {
            anneeTrajet > anneeCumul -> distance to anneeTrajet
            anneeTrajet == anneeCumul -> kmAnnuels.coerceAtLeast(0) + distance to anneeCumul
            else -> kmAnnuels.coerceAtLeast(0) to anneeCumul
        }
    }
}
