package com.trucdecomptable.notesdefrais

import com.trucdecomptable.notesdefrais.data.BaremeKm
import com.trucdecomptable.notesdefrais.data.BaremePersonnalise
import com.trucdecomptable.notesdefrais.data.CategorieVehicule
import com.trucdecomptable.notesdefrais.data.CumulAnnuelKm
import com.trucdecomptable.notesdefrais.data.LigneBareme
import com.trucdecomptable.notesdefrais.data.Parametres
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Barème kilométrique 2026, valeurs officielles (economie.gouv.fr, URSSAF,
 * article 6 B de l'annexe IV au CGI). Les exemples de l'administration servent
 * de référence : 4 000 km en 5 CV = 2 544 €, 4 000 km en 6 CV = 2 660 €.
 */
class BaremeKmTest {

    private fun centimes(euros: Double) = Math.round(euros * 100)

    @Test
    fun `exemple officiel 4000 km en 5 CV`() {
        val montant = BaremeKm.indemniteCentimes(4000, 0, CategorieVehicule.VOITURE, 5, false)
        assertEquals(centimes(2544.0), montant)
    }

    @Test
    fun `exemple officiel 4000 km en 6 CV`() {
        val montant = BaremeKm.indemniteCentimes(4000, 0, CategorieVehicule.VOITURE, 6, false)
        assertEquals(centimes(2660.0), montant)
    }

    @Test
    fun `3 CV et moins au dela de 7 CV utilisent la bonne ligne`() {
        assertEquals(centimes(0.529 * 1000), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 2, false))
        assertEquals(centimes(0.697 * 1000), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 9, false))
    }

    @Test
    fun `vehicule electrique majore de 20 pourcent`() {
        val thermique = BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 5, false)
        val electrique = BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 5, true)
        assertEquals(centimes(636.0), thermique)
        assertEquals(centimes(763.0), electrique)
    }

    @Test
    fun `deuxieme tranche - cumul 4800 puis 400 km`() {
        // F(d) = 0,357 d + 1 395 au-delà de 5 000 km.
        val avant = 0.636 * 4800
        val apres = 0.357 * 5200 + 1395
        val montant = BaremeKm.indemniteCentimes(400, 4800, CategorieVehicule.VOITURE, 5, false)
        assertEquals(centimes(apres - avant), montant)
    }

    @Test
    fun `troisieme tranche - au dela de 20000 km le coefficient seul s applique`() {
        // Au-delà de 20 000 km le barème officiel n'a plus de forfait : les deux
        // totaux annuels utilisent 0,470 €/km, donc le trajet vaut 0,470 × d.
        val montant = BaremeKm.indemniteCentimes(1000, 24000, CategorieVehicule.VOITURE, 7, false)
        assertEquals(centimes(470.0), montant)
    }

    @Test
    fun `moto et cyclomoteur`() {
        assertEquals(centimes(468.0), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.MOTO, 3, false))
        assertEquals(centimes(315.0), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.CYCLO, 1, false))
        // Moto électrique : 0,474 €/km dans la première tranche
        assertEquals(centimes(474.0), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.MOTO, 1, true))
    }

    /**
     * Régression : le barème cyclomoteur n'a que deux tranches (0,315 €/km
     * jusqu'à 3 000 km, puis 0,079 €/km + 711 €). Le code en appliquait une
     * troisième inventée à 0,198 €/km au-delà de 6 000 km : +122 € sur un
     * trajet de 2 000 km après 5 000 km cumulés, +479 € sur 10 000 km.
     */
    @Test
    fun `cyclomoteur - deux tranches seulement au dela de 3000 km`() {
        // Première tranche : 3 000 × 0,315 = 945 €.
        assertEquals(centimes(945.0), BaremeKm.indemniteCentimes(3000, 0, CategorieVehicule.CYCLO, 1, false))
        // Au-delà : 0,079 × 10 000 + 711 = 1 501 € (et non 1 980 €).
        assertEquals(centimes(1501.0), BaremeKm.indemniteCentimes(10000, 0, CategorieVehicule.CYCLO, 1, false))
        // Trajet de 2 000 km après 5 000 km cumulés : différence des deux
        // totaux annuels, soit 158 € (et non 396 €).
        assertEquals(centimes(158.0), BaremeKm.indemniteCentimes(2000, 5000, CategorieVehicule.CYCLO, 1, false))
        // Électrique : 0,095 × 10 000 + 853 = 1 803 €.
        assertEquals(centimes(1803.0), BaremeKm.indemniteCentimes(10000, 0, CategorieVehicule.CYCLO, 1, true))

        // Un coefficient de 3e tranche resté dans un barème enregistré par une
        // ancienne version est ignoré, pas appliqué.
        val ancien = BaremePersonnalise.OFFICIEL.copy(
            cycloBorne2 = 6000,
            cycloThermique = listOf(LigneBareme(Int.MAX_VALUE, 0.315, 0.079, 711.0, 0.198)),
        )
        assertEquals(centimes(1501.0), BaremeKm.indemniteCentimes(10000, 0, CategorieVehicule.CYCLO, 1, false, ancien))
        assertTrue(ancien.valide())

        // L'explication ne cite plus de formule de 3e tranche.
        val texte = BaremeKm.explication(2000, 5000, CategorieVehicule.CYCLO, 1, false)
        assertTrue(texte.contains("0,079"))
        assertTrue(!texte.contains("0,198"))
    }

    @Test
    fun `distance nulle ne produit rien`() {
        assertEquals(0L, BaremeKm.indemniteCentimes(0, 0, CategorieVehicule.VOITURE, 5, false))
        assertEquals(0L, BaremeKm.indemniteCentimes(-30, 0, CategorieVehicule.VOITURE, 5, false))
    }

    @Test
    fun `explication cite le bareme et la formule`() {
        val texte = BaremeKm.explication(250, 0, CategorieVehicule.VOITURE, 5, false)
        assertTrue(texte.contains("2026"))
        assertTrue(texte.contains("5 CV"))
        assertTrue(texte.contains("0,636 €/km"))
    }

    @Test
    fun `parametres serialises et relus sans perte`() {
        val p = Parametres(
            nom = "Heuvrard",
            prenom = "Fabrice",
            societe = "HL Conseil",
            adresse = "12 rue des Fleurs, 92600 Asnières",
            siret = "12345678900012",
            emailDestinataire = "compta@exemple.fr",
            plaque = "AB-123-CD",
            categorieVehicule = CategorieVehicule.MOTO.name,
            puissanceFiscale = 3,
            electrique = true,
            kmAnnuels = 4200,
            deviseDefaut = "CHF",
            tvaDefautBp = 1000,
        )
        val relu = Parametres.depuisJson(JSONObject(p.toJson().toString()))
        assertEquals(p, relu)
        assertEquals("HL Conseil · Fabrice Heuvrard", relu.mention)
        assertEquals(CategorieVehicule.MOTO, relu.categorie)
    }

    @Test
    fun `parametres vides restent utilisables`() {
        val p = Parametres.depuisJson(JSONObject("{}"))
        assertEquals("Notes de frais", p.mention)
        assertEquals(CategorieVehicule.VOITURE, p.categorie)
        assertEquals(20.0, p.tvaDefautBp / 100.0, 0.001)
    }

    // ------------------------------------------------------ barème paramétrable

    /** Le barème explicite par défaut doit donner exactement les montants officiels. */
    @Test
    fun `bareme par defaut identique au bareme officiel`() {
        val explicite = BaremePersonnalise.OFFICIEL
        assertEquals(
            BaremeKm.indemniteCentimes(4000, 0, CategorieVehicule.VOITURE, 5, false),
            BaremeKm.indemniteCentimes(4000, 0, CategorieVehicule.VOITURE, 5, false, explicite),
        )
        assertEquals(centimes(2544.0), BaremeKm.indemniteCentimes(4000, 0, CategorieVehicule.VOITURE, 5, false, explicite))
    }

    @Test
    fun `bareme personnalise est pris en compte`() {
        // 5 CV thermique : coefficient de 1re tranche doublé.
        val perso = BaremePersonnalise.OFFICIEL.copy(
            voitureThermique = BaremePersonnalise.OFFICIEL.voitureThermique.map { ligne ->
                if (ligne.cvMax == 5) ligne.copy(coef1 = 1.272) else ligne
            },
        )
        assertEquals(centimes(636.0), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 5, false))
        assertEquals(centimes(1272.0), BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 5, false, perso))
        // Les autres lignes ne bougent pas.
        assertEquals(
            centimes(665.0),
            BaremeKm.indemniteCentimes(1000, 0, CategorieVehicule.VOITURE, 6, false, perso),
        )
    }

    @Test
    fun `bareme personnalise change aussi les bornes`() {
        val perso = BaremePersonnalise.OFFICIEL.copy(voitureBorne1 = 1000, voitureBorne2 = 2000)
        // À 1 500 km, la 2e tranche s'applique : 0,357 × 1500 + 1395.
        val attendu = centimes(0.357 * 1500 + 1395)
        assertEquals(attendu, BaremeKm.indemniteCentimes(1500, 0, CategorieVehicule.VOITURE, 5, false, perso))
    }

    @Test
    fun `alerte quand le bareme est celui de l annee precedente`() {
        val ancien = BaremePersonnalise.OFFICIEL.copy(annee = 2025)
        val alerte = BaremeKm.avertissementAnnee(ancien, 2026)
        assertNotNull(alerte)
        assertTrue(alerte!!.contains("2025"))
        assertTrue(alerte.contains("2026"))
        assertTrue(alerte.contains("mettez à jour"))
        // Même année : aucune alerte.
        assertNull(BaremeKm.avertissementAnnee(BaremePersonnalise.OFFICIEL, 2026))
        // Barème plus récent que le trajet : aucune alerte non plus.
        assertNull(BaremeKm.avertissementAnnee(ancien, 2025))
    }

    @Test
    fun `explication cite l annee du bareme parametre`() {
        val ancien = BaremePersonnalise.OFFICIEL.copy(annee = 2025)
        val texte = BaremeKm.explication(250, 0, CategorieVehicule.VOITURE, 5, false, ancien)
        assertTrue(texte.startsWith("Barème 2025"))
    }

    @Test
    fun `json sans champ bareme garde le bareme officiel`() {
        // Paramétrage d'une install d'avant cette version : ni barème, ni année de cumul.
        val p = Parametres.depuisJson(JSONObject("""{"nom":"Heuvrard","kmAnnuels":4200}"""))
        assertEquals(BaremePersonnalise.OFFICIEL, p.baremeKm)
        assertEquals(4200, p.kmAnnuels)
        assertEquals(CumulAnnuelKm.anneeCourante(), p.kmAnnee)
    }

    @Test
    fun `bareme personnalise serialise et relu sans perte`() {
        val perso = BaremePersonnalise.OFFICIEL.copy(
            annee = 2025,
            voitureBorne1 = 4800,
            voitureThermique = BaremePersonnalise.OFFICIEL.voitureThermique.map { ligne ->
                if (ligne.cvMax == 5) ligne.copy(coef1 = 0.700, forfait2 = 1400.0) else ligne
            },
        )
        val p = Parametres(baremeKm = perso, kmAnnuels = 1200, kmAnnee = 2025)
        val relu = Parametres.depuisJson(JSONObject(p.toJson().toString()))
        assertEquals(p, relu)
        assertEquals(2025, relu.baremeKm.annee)
        assertEquals(4800, relu.baremeKm.voitureBorne1)
        assertEquals(0.700, relu.baremeKm.voitureThermique.first { it.cvMax == 5 }.coef1, 0.0001)
    }

    @Test
    fun `bareme invalide est refuse avec un message explicite`() {
        val anneeCourte = BaremePersonnalise.OFFICIEL.copy(annee = 26)
        assertFalse(anneeCourte.valide())
        assertTrue(anneeCourte.erreurs().any { it.contains("4 chiffres") })

        val bornesInversees = BaremePersonnalise.OFFICIEL.copy(voitureBorne2 = 4000)
        assertTrue(bornesInversees.erreurs().any { it.contains("croissantes") })

        val coefNul = BaremePersonnalise.OFFICIEL.copy(
            voitureThermique = BaremePersonnalise.OFFICIEL.voitureThermique.map { ligne ->
                if (ligne.cvMax == 5) ligne.copy(coef2 = 0.0) else ligne
            },
        )
        assertTrue(coefNul.erreurs().any { it.contains("5 CV") && it.contains("2e tranche") })

        assertTrue(BaremePersonnalise.OFFICIEL.valide())
    }

    @Test
    fun `cumul rattache a son annee civile`() {
        // Install existante : le cumul garde son année tant qu'on ne change pas d'exercice.
        assertEquals(4200, CumulAnnuelKm.pourTrajet(4200, 2026, 2026))
        // Trajet d'une autre année : on repart de zéro.
        assertEquals(0, CumulAnnuelKm.pourTrajet(4200, 2025, 2026))
        assertEquals(0, CumulAnnuelKm.pourTrajet(4200, 2026, 2025))
    }

    @Test
    fun `cumul remis a zero au changement d annee`() {
        assertEquals(4500 to 2026, CumulAnnuelKm.apresTrajet(4200, 2026, 2026, 300))
        // Nouvelle année : le cumul repart de la distance du trajet.
        assertEquals(300 to 2027, CumulAnnuelKm.apresTrajet(4200, 2026, 2027, 300))
        // Trajet antidaté : l'exercice en cours n'est pas effacé.
        assertEquals(4200 to 2026, CumulAnnuelKm.apresTrajet(4200, 2026, 2025, 300))
    }
}
