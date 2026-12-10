package com.trucdecomptable.notesdefrais.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Un point d'un trajet : le libellé montré à l'écran (adresse ou coordonnées)
 * et la position exacte, seule envoyée au service d'itinéraire.
 */
data class PointGeo(
    val latitude: Double,
    val longitude: Double,
    val libelle: String,
) {
    /** « 48.90687, 2.28333 » : ce que Fabrice voit pour vérifier le point. */
    fun coordonneesLisible(): String =
        String.format(Locale.FRANCE, "%.5f, %.5f", latitude, longitude)

    fun libelleAffiche(): String = libelle.trim().ifEmpty { coordonneesLisible() }
}

/**
 * La ville d'une dépense, sans jamais faire attendre la saisie.
 *
 * Le principe : on demande la position au téléphone (FusedLocationProvider
 * quand Google Play Services est là, LocationManager sinon), on la transforme
 * en nom de ville avec le géocodeur du système, et on rend un texte. Tout est
 * borné dans le temps : au-delà de quelques secondes, on rend `null` et la
 * ville se saisit à la main. Un échec de position ou de géocodage n'est jamais
 * une erreur bloquante : c'est le cas normal hors connexion ou dans un
 * parking.
 *
 * La position précise n'est pas conservée : seule la ville est enregistrée sur
 * la dépense. Le cache ci-dessous ne garde que des noms de ville, indexés sur
 * une maille d'environ un kilomètre, pour ne pas rappeler le géocodeur à chaque
 * dépense du même endroit.
 */
object Localisation {

    /** Budget total pour obtenir une position ; au-delà, on rend null. */
    const val DELAI_POSITION_MS = 5_000L

    /** Le géocodeur dépend du réseau : il a droit à son propre délai. */
    private const val DELAI_GEOCODAGE_MS = 3_000L

    /** Une dernière position connue plus vieille que ça n'est pas fiable. */
    private const val FRAICHEUR_MS = 15 * 60 * 1000L

    /** Au-delà, même une position récente ne dit plus la bonne ville. */
    private const val PRECISION_MAX_M = 2_000f

    private const val VALIDITE_CACHE_MS = 60L * 24 * 3600 * 1000
    private const val CACHE_MAX = 200
    private const val PREFERENCES = "localisation"
    private const val CLE_CACHE = "villes"

    /** Les permissions à demander, la précise d'abord (l'utilisateur peut répondre « approximative »). */
    val PERMISSIONS = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun permissionAccordee(context: Context): Boolean = PERMISSIONS.any { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * La ville de la position actuelle, ou null si le téléphone ne sait pas
     * répondre à temps. Ne lève jamais : c'est une information facultative.
     */
    suspend fun ville(context: Context, delaiMs: Long = DELAI_POSITION_MS): String? {
        if (!permissionAccordee(context)) return null
        val position = meilleurePosition(context, delaiMs) ?: return null
        val connue = villeEnCache(context, position.latitude, position.longitude)
        if (connue != null) return connue
        val ville = villeDePosition(context, position.latitude, position.longitude) ?: return null
        memoriser(context, position.latitude, position.longitude, ville)
        return ville
    }

    // ------------------------------------------------------------------ position

    /**
     * Une position récente suffit pour une ville. Si la dernière connue est
     * vieille, on demande une position courante et on attend le délai imparti,
     * pas plus.
     */
    private suspend fun meilleurePosition(context: Context, delaiMs: Long): Location? {
        dernierePosition(context)?.let { if (estFraiche(it)) return it }
        return positionCourante(context, delaiMs)
    }

    private fun estFraiche(position: Location): Boolean {
        val age = System.currentTimeMillis() - position.time
        if (age !in 0..FRAICHEUR_MS) return false
        return !position.hasAccuracy() || position.accuracy <= PRECISION_MAX_M
    }

    private fun servicesDisponibles(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    private suspend fun dernierePosition(context: Context): Location? {
        if (servicesDisponibles(context)) {
            val fused = runCatching {
                val client = LocationServices.getFusedLocationProviderClient(context)
                withTimeoutOrNull(1_500L) {
                    suspendCancellableCoroutine<Location?> { suite ->
                        client.lastLocation
                            .addOnSuccessListener { position -> if (suite.isActive) suite.resume(position) }
                            .addOnFailureListener { if (suite.isActive) suite.resume(null) }
                    }
                }
            }.getOrNull()
            if (fused != null) return fused
        }
        val gestionnaire = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return runCatching {
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            ).mapNotNull { fournisseur ->
                runCatching { gestionnaire.getLastKnownLocation(fournisseur) }.getOrNull()
            }.maxByOrNull { it.time }
        }.getOrNull()
    }

    private suspend fun positionCourante(context: Context, delaiMs: Long): Location? {
        if (servicesDisponibles(context)) {
            positionFused(context, delaiMs)?.let { return it }
        }
        return positionSysteme(context, delaiMs)
    }

    /** Google Play Services : la position « équilibrée » suffit pour une ville. */
    private suspend fun positionFused(context: Context, delaiMs: Long): Location? = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val jeton = CancellationTokenSource()
        withTimeoutOrNull(delaiMs) {
            suspendCancellableCoroutine<Location?> { suite ->
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, jeton.token)
                    .addOnSuccessListener { position -> if (suite.isActive) suite.resume(position) }
                    .addOnFailureListener { if (suite.isActive) suite.resume(null) }
                suite.invokeOnCancellation { runCatching { jeton.cancel() } }
            }
        }
    }.getOrNull()

    /** Repli sans Play Services : GPS puis réseau, chacun avec sa part du délai. */
    private suspend fun positionSysteme(context: Context, delaiMs: Long): Location? {
        val gestionnaire = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val fournisseurs = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { fournisseur ->
                runCatching { gestionnaire.isProviderEnabled(fournisseur) }.getOrDefault(false)
            }
        if (fournisseurs.isEmpty()) return null
        val parFournisseur = (delaiMs / fournisseurs.size).coerceAtLeast(1_000L)
        for (fournisseur in fournisseurs) {
            positionUnique(context, gestionnaire, fournisseur, parFournisseur)?.let { return it }
        }
        return null
    }

    // L'API androidx non dépréciée n'existe qu'à partir d'Android 11 ; ici le
    // repli doit couvrir minSdk 26, donc on garde la variante compatible.
    @Suppress("DEPRECATION")
    private suspend fun positionUnique(
        context: Context,
        gestionnaire: LocationManager,
        fournisseur: String,
        delaiMs: Long,
    ): Location? = withTimeoutOrNull(delaiMs) {
        suspendCancellableCoroutine<Location?> { suite ->
            val signal = androidx.core.os.CancellationSignal()
            runCatching {
                LocationManagerCompat.getCurrentLocation(
                    gestionnaire,
                    fournisseur,
                    signal,
                    ContextCompat.getMainExecutor(context),
                ) { position -> if (suite.isActive) suite.resume(position) }
            }.onFailure { if (suite.isActive) suite.resume(null) }
            suite.invokeOnCancellation { runCatching { signal.cancel() } }
        }
    }

    // ------------------------------------------------------------------ géocodage

    /**
     * Le nom de la ville pour une position. Le géocodeur du système interroge un
     * service en ligne : hors connexion il rend une liste vide, et ce n'est pas
     * une erreur, seulement l'absence de ville.
     */
    private suspend fun villeDePosition(context: Context, latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(DELAI_GEOCODAGE_MS) {
                if (!Geocoder.isPresent()) return@withTimeoutOrNull null
                @Suppress("DEPRECATION")
                val adresses = runCatching {
                    Geocoder(context, Locale.FRENCH).getFromLocation(latitude, longitude, 1)
                }.getOrNull().orEmpty()
                adresses.firstOrNull()?.let { adresse ->
                    villeDepuis(adresse.locality, adresse.subAdminArea, adresse.adminArea)
                }?.takeIf { it.isNotBlank() }
            }
        }

    /**
     * Pure, donc testable sans téléphone : la commune d'abord, puis
     * l'arrondissement administratif, puis la région. Vide si rien.
     */
    fun villeDepuis(localite: String?, sousAdmin: String?, admin: String?): String =
        listOf(localite, sousAdmin, admin)
            .mapNotNull { valeur -> valeur?.trim()?.takeIf { it.isNotEmpty() } }
            .firstOrNull()
            .orEmpty()

    // ------------------------------------------------------------------ points d'un trajet

    /** Budget pour une position destinée à un calcul d'itinéraire. */
    const val DELAI_POSITION_IK_MS = 8_000L

    /**
     * La position actuelle, pour le départ ou l'arrivée d'un trajet. Demande une
     * position précise (le point de départ compte), puis se rabat sur la
     * dernière connue. Rend null sans permission ou sans réponse à temps :
     * l'appelant propose alors la saisie d'une adresse.
     */
    suspend fun positionActuelle(context: Context, delaiMs: Long = DELAI_POSITION_IK_MS): PointGeo? {
        if (!permissionAccordee(context)) return null
        val position = positionPrecise(context, delaiMs)
            ?: dernierePosition(context)?.takeIf { estFraiche(it) }
            ?: return null
        return PointGeo(
            latitude = position.latitude,
            longitude = position.longitude,
            libelle = libelleDePosition(context, position.latitude, position.longitude).orEmpty(),
        )
    }

    /**
     * L'adresse complète d'une position, pour l'afficher telle quelle. Vide hors
     * connexion : les coordonnées prennent alors le relais à l'écran.
     */
    suspend fun libelleDePosition(context: Context, latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(DELAI_GEOCODAGE_MS) {
                if (!Geocoder.isPresent()) return@withTimeoutOrNull null
                @Suppress("DEPRECATION")
                val adresses = runCatching {
                    Geocoder(context, Locale.FRENCH).getFromLocation(latitude, longitude, 1)
                }.getOrNull().orEmpty()
                adresses.firstOrNull()?.let { adresse ->
                    @Suppress("DEPRECATION")
                    adresse.getAddressLine(0)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: villeDepuis(adresse.locality, adresse.subAdminArea, adresse.adminArea)
                            .takeIf { it.isNotEmpty() }
                }
            }
        }

    /**
     * Géocodage direct : une adresse tapée devient un point. Null si le service
     * ne trouve rien, ce qui laisse la main à la saisie manuelle.
     */
    suspend fun pointDepuisAdresse(context: Context, adresse: String): PointGeo? {
        val texte = adresse.trim()
        if (texte.length < 3) return null
        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(DELAI_GEOCODAGE_MS) {
                if (!Geocoder.isPresent()) return@withTimeoutOrNull null
                @Suppress("DEPRECATION")
                val resultats = runCatching {
                    Geocoder(context, Locale.FRENCH).getFromLocationName(texte, 1)
                }.getOrNull().orEmpty()
                resultats.firstOrNull()?.let { trouvee ->
                    @Suppress("DEPRECATION")
                    val libelle = trouvee.getAddressLine(0)?.trim()?.takeIf { it.isNotEmpty() } ?: texte
                    PointGeo(trouvee.latitude, trouvee.longitude, libelle)
                }
            }
        }
    }

    /** Position haute précision : un point de départ approximatif fausse la distance. */
    private suspend fun positionPrecise(context: Context, delaiMs: Long): Location? {
        if (servicesDisponibles(context)) {
            val fused = runCatching {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val jeton = CancellationTokenSource()
                withTimeoutOrNull(delaiMs) {
                    suspendCancellableCoroutine<Location?> { suite ->
                        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, jeton.token)
                            .addOnSuccessListener { position -> if (suite.isActive) suite.resume(position) }
                            .addOnFailureListener { if (suite.isActive) suite.resume(null) }
                        suite.invokeOnCancellation { runCatching { jeton.cancel() } }
                    }
                }
            }.getOrNull()
            if (fused != null) return fused
        }
        return positionSysteme(context, delaiMs)
    }

    // ------------------------------------------------------------------ cache

    /**
     * Maille d'environ un kilomètre : deux tickets du même quartier tombent sur
     * la même clé, et un déplacement de quelques centaines de mètres ne rappelle
     * pas le service.
     */
    fun clePosition(latitude: Double, longitude: Double): String {
        val lat = Math.round(latitude * 100.0) / 100.0
        val lon = Math.round(longitude * 100.0) / 100.0
        return String.format(Locale.US, "%.2f,%.2f", lat, lon)
    }

    fun villeEnCache(context: Context, latitude: Double, longitude: Double): String? {
        val cache = lireCache(context)
        val maintenant = System.currentTimeMillis()
        // La clé exacte, puis les huit voisines : une position à cheval sur deux
        // mailles retrouve quand même la ville déjà obtenue.
        return clesVoisines(latitude, longitude)
            .firstNotNullOfOrNull { cle ->
                val entree = cache.optJSONObject(cle) ?: return@firstNotNullOfOrNull null
                if (maintenant - entree.optLong("t") > VALIDITE_CACHE_MS) return@firstNotNullOfOrNull null
                entree.optString("v").trim().takeIf { it.isNotEmpty() }
            }
    }

    private fun clesVoisines(latitude: Double, longitude: Double): List<String> = buildList {
        val lat = Math.round(latitude * 100.0) / 100.0
        val lon = Math.round(longitude * 100.0) / 100.0
        for (dLat in listOf(0.0, -0.01, 0.01)) {
            for (dLon in listOf(0.0, -0.01, 0.01)) {
                add(String.format(Locale.US, "%.2f,%.2f", lat + dLat, lon + dLon))
            }
        }
    }

    fun memoriser(context: Context, latitude: Double, longitude: Double, ville: String) {
        val propre = ville.trim()
        if (propre.isEmpty()) return
        val cache = lireCache(context)
        cache.put(
            clePosition(latitude, longitude),
            JSONObject().put("v", propre).put("t", System.currentTimeMillis()),
        )
        // Le cache ne doit pas grossir sans fin : on garde les entrées les plus
        // récentes, et on jette les périmées au passage.
        val maintenant = System.currentTimeMillis()
        val gardees = cache.keys().asSequence()
            .mapNotNull { cle -> cache.optJSONObject(cle)?.let { cle to it } }
            .filter { (_, entree) -> maintenant - entree.optLong("t") <= VALIDITE_CACHE_MS }
            .sortedByDescending { (_, entree) -> entree.optLong("t") }
            .take(CACHE_MAX)
        val nouveau = JSONObject()
        gardees.forEach { (cle, entree) -> nouveau.put(cle, entree) }
        ecrireCache(context, nouveau)
    }

    /** Oublie toutes les villes déjà obtenues (paramétrage). */
    fun oublierCache(context: Context) {
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().remove(CLE_CACHE).apply()
    }

    private fun lireCache(context: Context): JSONObject {
        val brut = context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(CLE_CACHE, null)
        return runCatching { JSONObject(brut.orEmpty()) }.getOrDefault(JSONObject())
    }

    private fun ecrireCache(context: Context, cache: JSONObject) {
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putString(CLE_CACHE, cache.toString()).apply()
    }
}
