package com.trucdecomptable.notesdefrais

import com.trucdecomptable.notesdefrais.data.Depense
import com.trucdecomptable.notesdefrais.data.Localisation
import com.trucdecomptable.notesdefrais.data.Parametres
import com.trucdecomptable.notesdefrais.data.Projet
import com.trucdecomptable.notesdefrais.data.TypeDepense
import com.trucdecomptable.notesdefrais.export.ExportManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La ville d'une dépense : le champ, son cache, et ce que le document en fait.
 * Sans téléphone : ces tests ne touchent ni au GPS ni au géocodeur, seulement
 * aux parties pures (nom de ville, maille de cache, en-tête et colonne Excel).
 */
class VilleDepenseTest {

    @Test
    fun `nom de ville - la commune d'abord, puis le repli administratif`() {
        assertEquals("Lyon", Localisation.villeDepuis("Lyon", "Rhône", "Auvergne-Rhône-Alpes"))
        // Un géocodeur qui ne rend pas la commune ne doit pas rendre vide.
        assertEquals("Rhône", Localisation.villeDepuis(null, "Rhône", "Auvergne-Rhône-Alpes"))
        assertEquals("Auvergne-Rhône-Alpes", Localisation.villeDepuis("", " ", "Auvergne-Rhône-Alpes"))
        assertEquals("", Localisation.villeDepuis(null, null, null))
        assertEquals("Lyon", Localisation.villeDepuis("  Lyon  ", null, null))
    }

    @Test
    fun `cache - deux positions du meme quartier tombent sur la meme cle`() {
        val ticket = Localisation.clePosition(48.8901, 2.2901)
        val voisin = Localisation.clePosition(48.8922, 2.2878)
        assertEquals(ticket, voisin)
        // Une autre ville ne partage pas la ville déjà obtenue.
        assertNotEquals(ticket, Localisation.clePosition(45.7640, 4.8357))
    }

    @Test
    fun `en-tete du PDF - la ville s'ajoute a cote de la date et du montant`() {
        val nom = "Mission_Paris_2026-10-12_repas-midi-seul_21.40EUR_Justif1.pdf"
        assertEquals(
            "Mission_Paris_2026-10-12_repas-midi-seul_21.40EUR_Justif1 · Lyon",
            ExportManager.enteteJustificatif(nom, "Lyon"),
        )
        // Sans ville : rien de plus, et aucun séparateur orphelin.
        assertEquals(
            "Mission_Paris_2026-10-12_repas-midi-seul_21.40EUR_Justif1",
            ExportManager.enteteJustificatif(nom, ""),
        )
        assertEquals(
            "Mission_Paris_2026-10-12_repas-midi-seul_21.40EUR_Justif1",
            ExportManager.enteteJustificatif(nom, "   "),
        )
        assertFalse(ExportManager.enteteJustificatif(nom, "").endsWith(" ·"))
    }

    @Test
    fun `en-tete du PDF - un nom trop long est coupe mais la ville reste lisible`() {
        val nom = "A".repeat(120) + ".pdf"
        val entete = ExportManager.enteteJustificatif(nom, "Saint-Étienne-du-Rouvray")
        assertTrue(entete.length <= 90)
        assertTrue(entete.endsWith(" · Saint-Étienne-du-Rouvray"))
    }

    @Test
    fun `recap excel - une colonne Ville, vide quand elle n'est pas connue`() {
        val projet = Projet(id = 1, nom = "Mission Lyon")
        val depenses = listOf(
            Depense(
                projetId = 1,
                date = "2026-11-14",
                montantCentimes = 2140,
                type = TypeDepense.RESTAURANT_MIDI_SEUL.name,
                ville = "Lyon",
            ),
            Depense(
                projetId = 1,
                date = "2026-11-15",
                montantCentimes = 890,
                type = TypeDepense.TAXI.name,
            ),
        )
        val detail = ExportManager.feuilles(projet, depenses).first()

        val entetes = detail.lignes.first().map { it.texte }
        assertEquals("Date", entetes[1])
        assertEquals("Ville", entetes[2])
        assertEquals("Type", entetes[3])

        val avecVille = detail.lignes[1]
        assertEquals("Lyon", avecVille[2].texte)
        // La dépense sans ville ne porte rien : ni tiret, ni case vide décorée.
        val sansVille = detail.lignes[2]
        assertEquals("", sansVille[2].texte)
    }

    @Test
    fun `la depense sans ville reste une depense normale`() {
        val depense = Depense(projetId = 1, date = "2026-11-14", montantCentimes = 1000)
        assertEquals("", depense.ville)
        assertEquals(TypeDepense.AUTRE, depense.typeDepense)
        assertEquals(1000L, depense.montantEurCentimes)
    }

    @Test
    fun `parametrage - la geolocalisation est desactivee par defaut`() {
        assertFalse(Parametres().geolocalisation)
        // Un paramétrage écrit avant l'option ne l'active pas en la relisant.
        assertFalse(Parametres.depuisJson(JSONObject("""{"nom":"Heuvrard"}""")).geolocalisation)
        // Et l'accord, une fois donné, est bien relu.
        val actif = Parametres.depuisJson(Parametres(geolocalisation = true).toJson())
        assertTrue(actif.geolocalisation)
    }
}
