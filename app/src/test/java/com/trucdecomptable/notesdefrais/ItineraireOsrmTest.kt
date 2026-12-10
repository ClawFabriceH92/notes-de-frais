package com.trucdecomptable.notesdefrais

import com.trucdecomptable.notesdefrais.data.ItineraireOsrm
import com.trucdecomptable.notesdefrais.data.PointGeo
import com.trucdecomptable.notesdefrais.data.TrajetGps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Itinéraire OSRM : conversions et lecture de réponse, sans aucun appel réseau.
 *
 * Le JSON figé ci-dessous est la forme réelle d'une réponse OSRM (`code`,
 * `routes[0].distance` en mètres, `duration` en secondes). Le parseur doit
 * refuser tout le reste plutôt que de fabriquer une distance.
 */
class ItineraireOsrmTest {

    private val asnieres = PointGeo(48.90687, 2.28333, "Asnières-sur-Seine")
    private val rouen = PointGeo(49.44320, 1.09930, "Rouen")

    @Test
    fun `distance arrondie au kilometre`() {
        assertEquals(12, ItineraireOsrm.distanceKm(12_400, false))
        assertEquals(13, ItineraireOsrm.distanceKm(12_500, false))
        assertEquals(1, ItineraireOsrm.distanceKm(500, false))
        assertEquals(0, ItineraireOsrm.distanceKm(0, false))
    }

    @Test
    fun `aller retour double la distance`() {
        assertEquals(24, ItineraireOsrm.distanceKm(12_400, true))
        assertEquals(26, ItineraireOsrm.distanceKm(12_500, true))
    }

    @Test
    fun `duree lisible en minutes puis heures`() {
        assertEquals("15 min", ItineraireOsrm.dureeLisible(900))
        assertEquals("1 min", ItineraireOsrm.dureeLisible(10))
        assertEquals("1 h 05", ItineraireOsrm.dureeLisible(3_900))
    }

    @Test
    fun `url osrm en longitude latitude`() {
        val url = ItineraireOsrm.url(asnieres, rouen)
        assertTrue(url.startsWith("https://router.project-osrm.org/route/v1/driving/"))
        assertTrue(url.contains("2.283330,48.906870;1.099300,49.443200"))
        assertTrue(url.endsWith("?overview=false"))
    }

    @Test
    fun `reponse osrm figee est lue`() {
        val corps = """
            {
              "code": "Ok",
              "routes": [
                {
                  "legs": [],
                  "distance": 12345.6,
                  "duration": 900.4,
                  "weight_name": "routability",
                  "weight": 900.4
                }
              ],
              "waypoints": []
            }
        """.trimIndent()
        val route = ItineraireOsrm.lireReponse(corps)
        assertNotNull(route)
        assertEquals(12_346, route!!.distanceMetres)
        assertEquals(900, route.dureeSecondes)
    }

    @Test
    fun `reponse sans trajet est refusee`() {
        assertNull(ItineraireOsrm.lireReponse("""{"code":"NoRoute","routes":[]}"""))
        assertNull(ItineraireOsrm.lireReponse("""{"code":"Ok","routes":[]}"""))
        assertNull(ItineraireOsrm.lireReponse("""{"code":"Ok"}"""))
        assertNull(ItineraireOsrm.lireReponse("pas du json"))
        assertNull(ItineraireOsrm.lireReponse(""))
    }

    @Test
    fun `aucune distance n est calculee avant confirmation`() {
        // Rien de renseigné.
        assertFalse(TrajetGps().peutCalculer)
        // Un seul point : insuffisant.
        assertFalse(TrajetGps(depart = asnieres).peutCalculer)
        // Les deux points, mais pas encore confirmés : toujours rien.
        val deuxPoints = TrajetGps(depart = asnieres, arrivee = rouen)
        assertTrue(deuxPoints.pret)
        assertFalse(deuxPoints.peutCalculer)
        // Après confirmation, le calcul est autorisé.
        val confirme = deuxPoints.confirmer()
        assertTrue(confirme.peutCalculer)
        // Modifier un point redemande la confirmation.
        assertFalse(confirme.pointChange(estDepart = false, point = PointGeo(49.0, 1.0, "Ailleurs")).peutCalculer)
        assertFalse(confirme.modifier().peutCalculer)
        // Effacer un point pour le ressaisir autrement aussi.
        assertFalse(confirme.pointEfface(estDepart = true).peutCalculer)
    }

    @Test
    fun `libelle du trajet reprend les deux points`() {
        val trajet = TrajetGps(depart = asnieres, arrivee = rouen)
        assertEquals("Asnières-sur-Seine → Rouen", trajet.libelle())
    }

    @Test
    fun `point sans libelle affiche ses coordonnees`() {
        val point = PointGeo(48.90687, 2.28333, "")
        assertEquals("48,90687, 2,28333", point.coordonneesLisible())
        assertEquals(point.coordonneesLisible(), point.libelleAffiche())
    }
}
