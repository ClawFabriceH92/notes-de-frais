package com.trucdecomptable.notesdefrais.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class CategorieVehicule(val label: String) {
    VOITURE("Voiture"),
    MOTO("Moto / scooter"),
    CYCLO("Cyclomoteur"),
}

/**
 * Barème kilométrique fiscal. Les valeurs officielles (economie.gouv.fr et
 * URSSAF, article 6 B de l'annexe IV au CGI, inchangées depuis 2023) sont
 * portées par [BaremePersonnalise.OFFICIEL] : elles servent de défaut, et le
 * barème saisi dans le paramétrage prend le relais quand il existe.
 *
 * The rate depends on the distance driven over the WHOLE year, not on one trip,
 * so the amount of a trip is the marginal difference between the yearly total
 * before and after it. That avoids the jump an "apply the bracket rate" version
 * produces when a trip crosses the 5 000 km line.
 *
 * Véhicules électriques : majoration de 20 % déjà comprise dans les
 * coefficients de la table « électrique » du barème.
 */
object BaremeKm {

    /** Année du barème officiel livré ; celle du paramétrage peut différer. */
    const val ANNEE = BaremeOfficiel.ANNEE

    /**
     * Three brackets: up to [borne1] km, up to [borne2] km, then beyond.
     * Each bracket is `coef * d + forfait`.
     */
    data class Grille(
        val borne1: Int,
        val borne2: Int,
        val coef1: Double,
        val forfait1: Double,
        val coef2: Double,
        val forfait2: Double,
        val coef3: Double,
        val forfait3: Double,
    ) {
        fun montantEuros(distance: Int): Double = when {
            distance <= 0 -> 0.0
            distance <= borne1 -> coef1 * distance + forfait1
            distance <= borne2 -> coef2 * distance + forfait2
            else -> coef3 * distance + forfait3
        }
    }

    /** The grid that applies to a vehicle, read from [bareme]. */
    fun grille(
        categorie: CategorieVehicule,
        puissanceFiscale: Int,
        electrique: Boolean,
        bareme: BaremePersonnalise = BaremePersonnalise.OFFICIEL,
    ): Grille {
        val cv = puissanceFiscale.coerceAtLeast(1)
        val lignes = bareme.lignes(categorie, electrique)
        // La dernière ligne couvre « et plus » ; le repli ne sert qu'à un
        // barème incomplet, que la validation du paramétrage refuse déjà.
        val ligne = lignes.firstOrNull { cv <= it.cvMax }
            ?: lignes.lastOrNull()
            ?: BaremePersonnalise.OFFICIEL.lignes(categorie, electrique).last()
        val (borne1, borne2) = bareme.bornes(categorie)
        return Grille(
            borne1 = borne1,
            borne2 = borne2,
            coef1 = ligne.coef1,
            forfait1 = 0.0,
            coef2 = ligne.coef2,
            forfait2 = ligne.forfait2,
            coef3 = ligne.coef3,
            forfait3 = 0.0,
        )
    }

    /**
     * Allowance for one trip, in cents.
     *
     * @param cumulAnnuelKm kilometres already claimed this year before this trip
     */
    fun indemniteCentimes(
        distanceKm: Int,
        cumulAnnuelKm: Int,
        categorie: CategorieVehicule,
        puissanceFiscale: Int,
        electrique: Boolean,
        bareme: BaremePersonnalise = BaremePersonnalise.OFFICIEL,
    ): Long {
        if (distanceKm <= 0) return 0L
        val grille = grille(categorie, puissanceFiscale, electrique, bareme)
        // Round each total to the cent before subtracting: 0.470 × 25 000 lands
        // on 11 749,999… in binary floating point, which would lose a cent.
        val avant = enCentimes(grille.montantEuros(cumulAnnuelKm.coerceAtLeast(0)))
        val apres = enCentimes(grille.montantEuros(cumulAnnuelKm.coerceAtLeast(0) + distanceKm))
        return (apres - avant).coerceAtLeast(0L)
    }

    private fun enCentimes(euros: Double): Long =
        BigDecimal.valueOf(euros).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()

    /** Human readable explanation, printed on the feuille de route. */
    fun explication(
        distanceKm: Int,
        cumulAnnuelKm: Int,
        categorie: CategorieVehicule,
        puissanceFiscale: Int,
        electrique: Boolean,
        bareme: BaremePersonnalise = BaremePersonnalise.OFFICIEL,
    ): String {
        val grille = grille(categorie, puissanceFiscale, electrique, bareme)
        val apres = cumulAnnuelKm + distanceKm
        val libelle = when (categorie) {
            CategorieVehicule.VOITURE -> "voiture ${puissanceFiscale.coerceAtLeast(1)} CV"
            CategorieVehicule.MOTO -> "moto ${puissanceFiscale.coerceAtLeast(1)} CV"
            CategorieVehicule.CYCLO -> "cyclomoteur"
        } + if (electrique) " électrique" else ""
        val formule = when {
            apres <= grille.borne1 -> "${pourcent(grille.coef1)} × distance"
            apres <= grille.borne2 -> "(${pourcent(grille.coef2)} × distance) + ${euros(grille.forfait2)}"
            else -> "${pourcent(grille.coef3)} × distance"
        }
        return "Barème ${bareme.annee} · $libelle · $distanceKm km (cumul annuel $apres km) · $formule"
    }

    /**
     * Avertissement non bloquant quand le barème paramétré est plus ancien que
     * l'année du trajet. Rend null quand tout est à jour : l'appelant n'affiche
     * alors rien.
     */
    fun avertissementAnnee(bareme: BaremePersonnalise, anneeTrajet: Int): String? {
        if (anneeTrajet <= 0 || bareme.annee >= anneeTrajet) return null
        return "Barème ${bareme.annee} utilisé pour un trajet de $anneeTrajet : " +
            "mettez à jour le barème dans le paramétrage."
    }

    /** Année civile du trajet, celle du jour si la date n'est pas encore lisible. */
    fun anneeDuTrajet(dateIso: String?): Int =
        runCatching { LocalDate.parse(dateIso.orEmpty().trim()).year }
            .getOrDefault(CumulAnnuelKm.anneeCourante())

    private fun pourcent(coef: Double): String =
        String.format(java.util.Locale.FRANCE, "%.3f €/km", coef)

    private fun euros(valeur: Double): String =
        String.format(java.util.Locale.FRANCE, "%.0f €", valeur)
}
