package com.trucdecomptable.notesdefrais.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Distance et durée d'un itinéraire routier, telles que rendues par OSRM. */
data class ItineraireRoute(
    val distanceMetres: Int,
    val dureeSecondes: Int,
)

/** Succès ou échec explicite : jamais de distance inventée. */
sealed interface ResultatItineraire {
    data class Succes(val route: ItineraireRoute) : ResultatItineraire
    data class Echec(val message: String) : ResultatItineraire
}

/**
 * Itinéraire routier réel entre deux points, par le service public OSRM
 * (router.project-osrm.org). Pas de vol d'oiseau, pas d'estimation : si le
 * service ne répond pas, on le dit et la distance se saisit à la main.
 *
 * Seules les deux coordonnées choisies partent dans l'URL ; rien n'est
 * conservé après le calcul, et l'app n'interroge jamais la position en
 * arrière-plan.
 */
object ItineraireOsrm {

    const val BASE = "https://router.project-osrm.org"

    /** Délai imposé à l'appel : au-delà, on rend la main à la saisie manuelle. */
    const val DELAI_MS = 8_000L

    /**
     * URL OSRM. L'ordre est longitude,latitude (convention GeoJSON) : inverser
     * les deux placerait le trajet en mer.
     */
    fun url(depart: PointGeo, arrivee: PointGeo): String = String.format(
        Locale.US,
        "%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false",
        BASE,
        depart.longitude,
        depart.latitude,
        arrivee.longitude,
        arrivee.latitude,
    )

    /**
     * Mètres -> kilomètres arrondis. L'aller simple est arrondi au km, puis
     * doublé pour un aller-retour : la distance affichée est toujours un
     * nombre entier de kilomètres, celui qui part dans la dépense.
     */
    fun distanceKm(metres: Int, allerRetour: Boolean): Int {
        if (metres <= 0) return 0
        val simple = Math.round(metres / 1000.0).toInt()
        return if (allerRetour) simple * 2 else simple
    }

    /** « 38 min » ou « 1 h 05 », pour l'affichage à côté de la distance. */
    fun dureeLisible(secondes: Int): String {
        val minutes = Math.round(secondes / 60.0).toInt().coerceAtLeast(1)
        return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${String.format(Locale.FRANCE, "%02d", minutes % 60)}"
    }

    /**
     * Lecture d'une réponse OSRM figée, sans réseau : c'est la partie testée
     * par les tests unitaires. Rend null si le code n'est pas « Ok » ou si le
     * premier itinéraire manque.
     */
    fun lireReponse(corps: String): ItineraireRoute? {
        val json = runCatching { JSONObject(corps) }.getOrNull() ?: return null
        if (!json.optString("code").equals("Ok", ignoreCase = true)) return null
        val route = json.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val distance = route.optDouble("distance", -1.0)
        val duree = route.optDouble("duration", -1.0)
        if (!distance.isFinite() || distance < 0) return null
        if (!duree.isFinite() || duree < 0) return null
        return ItineraireRoute(
            distanceMetres = Math.round(distance).toInt(),
            dureeSecondes = Math.round(duree).toInt(),
        )
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(DELAI_MS, TimeUnit.MILLISECONDS)
            .readTimeout(DELAI_MS, TimeUnit.MILLISECONDS)
            .callTimeout(DELAI_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    /** Appel réseau. Ne lève pas : tout échec devient un message lisible. */
    suspend fun calculer(depart: PointGeo, arrivee: PointGeo): ResultatItineraire =
        withContext(Dispatchers.IO) {
            try {
                val requete = Request.Builder()
                    .url(url(depart, arrivee))
                    .header("User-Agent", "notes-de-frais/1.24 (Android)")
                    .build()
                client.newCall(requete).execute().use { reponse ->
                    val corps = reponse.body?.string().orEmpty()
                    when {
                        !reponse.isSuccessful -> ResultatItineraire.Echec(
                            "Service d'itinéraire indisponible (erreur ${reponse.code}). " +
                                "Saisis la distance à la main.",
                        )
                        else -> {
                            val route = lireReponse(corps)
                            if (route == null) {
                                ResultatItineraire.Echec(
                                    "Le service d'itinéraire n'a pas rendu de trajet. " +
                                        "Saisis la distance à la main.",
                                )
                            } else {
                                ResultatItineraire.Succes(route)
                            }
                        }
                    }
                }
            } catch (annulation: CancellationException) {
                throw annulation
            } catch (erreur: Exception) {
                ResultatItineraire.Echec(
                    "Pas de réseau ou service d'itinéraire injoignable. " +
                        "La distance se saisit à la main.",
                )
            }
        }
}
