package com.trucdecomptable.notesdefrais.ui

/**
 * Le texte montré avant la demande système, et dans le paramétrage à
 * l'activation de l'option. Il dit exactement ce qui est enregistré : la
 * géolocalisation d'un salarié est une donnée personnelle, et un texte vague ne
 * vaut pas un accord.
 */
const val TEXTE_CONSENTEMENT_LOCALISATION =
    "L'app demande la position du téléphone au moment de la saisie, puis la transforme en nom de ville. " +
        "Ce qui est enregistré : la ville seule (par exemple « Lyon »), sur la dépense, dans la base de " +
        "l'application. Ce qui ne l'est pas : la position précise, ni aucun trajet. " +
        "Le nom de la ville est demandé au service de géocodage du téléphone (Google), qui reçoit la " +
        "position à ce moment-là. " +
        "La ville reste facultative : on peut refuser, ou la saisir à la main."

/**
 * Texte montré dans le calcul d'indemnité par GPS, avant tout envoi.
 *
 * Le calcul d'itinéraire est ponctuel : deux points, un appel, rien de gardé.
 * Il ne dépend pas de l'option « ville par GPS » du paramétrage, qui reste
 * désactivée par défaut.
 */
const val TEXTE_CONSENTEMENT_ITINERAIRE =
    "Pour calculer une indemnité kilométrique, l'app a besoin d'un point de départ et d'un point d'arrivée. " +
        "Chacun vient de la position du téléphone (si tu l'autorises) ou d'une adresse que tu saisis. " +
        "Les deux coordonnées retenues, et elles seules, sont envoyées au service d'itinéraire OSRM " +
        "(router.project-osrm.org) pour obtenir la distance routière réelle. " +
        "Rien n'est conservé après le calcul : ni les points, ni l'itinéraire. " +
        "L'app ne suit aucun déplacement en arrière-plan et ne relève pas la position en continu ; " +
        "chaque demande part d'un bouton que tu actionnes. " +
        "Si tu préfères ne rien envoyer, la distance se saisit à la main, et le calcul se fait avec le barème."
