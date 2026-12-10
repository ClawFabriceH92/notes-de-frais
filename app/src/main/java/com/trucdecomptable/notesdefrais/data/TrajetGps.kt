package com.trucdecomptable.notesdefrais.data

/**
 * Les deux points d'un trajet calculé par GPS, et l'état de leur validation.
 *
 * Règle explicite demandée par Fabrice : le calcul d'itinéraire ne part
 * qu'après confirmation des deux points. [peutCalculer] est donc faux tant que
 * le départ ou l'arrivée manque, et tant que l'utilisateur n'a pas confirmé.
 * Changer un point annule la confirmation : on revalide ce qu'on envoie.
 */
data class TrajetGps(
    val depart: PointGeo? = null,
    val arrivee: PointGeo? = null,
    val confirme: Boolean = false,
) {
    /** Les deux points sont renseignés (pas forcément validés). */
    val pret: Boolean get() = depart != null && arrivee != null

    /** Le calcul n'est autorisé qu'après la confirmation explicite. */
    val peutCalculer: Boolean get() = pret && confirme

    fun confirmer(): TrajetGps = if (pret) copy(confirme = true) else this

    fun modifier(): TrajetGps = copy(confirme = false)

    /** Renseigner ou remplacer un point invalide la confirmation précédente. */
    fun pointChange(estDepart: Boolean, point: PointGeo): TrajetGps {
        val nouveau = if (estDepart) copy(depart = point) else copy(arrivee = point)
        return nouveau.copy(confirme = false)
    }

    /** Oublier un point pour le ressaisir autrement (adresse ou position). */
    fun pointEfface(estDepart: Boolean): TrajetGps {
        val nouveau = if (estDepart) copy(depart = null) else copy(arrivee = null)
        return nouveau.copy(confirme = false)
    }

    /** « Asnières-sur-Seine → Rouen », pour le libellé du trajet. */
    fun libelle(): String {
        val d = depart?.libelleAffiche().orEmpty()
        val a = arrivee?.libelleAffiche().orEmpty()
        return when {
            d.isNotEmpty() && a.isNotEmpty() -> "$d → $a"
            else -> d.ifEmpty { a }
        }
    }
}
