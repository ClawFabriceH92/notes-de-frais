package com.trucdecomptable.notesdefrais

import com.trucdecomptable.notesdefrais.data.Depense
import com.trucdecomptable.notesdefrais.data.Parametres
import com.trucdecomptable.notesdefrais.data.Projet
import com.trucdecomptable.notesdefrais.data.TypeDepense
import com.trucdecomptable.notesdefrais.data.convertirEnEuros
import com.trucdecomptable.notesdefrais.export.ExportManager
import com.trucdecomptable.notesdefrais.export.XlsxWriter
import com.trucdecomptable.notesdefrais.util.centimesDe
import com.trucdecomptable.notesdefrais.util.centimesVersTexte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ExportTest {

    @Test
    fun `nom du PDF - projet date type montant devise`() {
        val depense = Depense(
            projetId = 1,
            date = "2026-10-12",
            montantCentimes = 24850,
            type = TypeDepense.HOTEL.name,
        )
        assertEquals(
            "Mission_Paris_2026-10-12_hotel_248.50EUR.pdf",
            ExportManager.nomJustificatif("Mission_Paris", depense),
        )
    }

    @Test
    fun `slug de projet sans accents ni espaces`() {
        assertEquals("Mission_Paris", ExportManager.slugProjet("Mission Paris"))
        assertEquals("Sejour_a_Lyon", ExportManager.slugProjet("Séjour à Lyon"))
        assertEquals("Projet", ExportManager.slugProjet("   "))
    }

    @Test
    fun `conversion de devise arrondie au centime`() {
        assertEquals(10000L, convertirEnEuros(10800, 1.08))
        assertEquals(5000L, convertirEnEuros(5000, 1.0))
    }

    @Test
    fun `montant saisi a la main`() {
        assertEquals(2450L, centimesDe("24,50"))
        assertEquals(2450L, centimesDe("24.50"))
        assertEquals(124850L, centimesDe("1 248,50"))
        assertNull(centimesDe("abc"))
        assertEquals("24,50", centimesVersTexte(2450))
    }

    @Test
    fun `ventilation HT et TVA`() {
        val depense = Depense(
            projetId = 1,
            date = "2026-10-12",
            montantCentimes = 12000,
            tvaTauxBp = 2000,
        )
        assertEquals(2000L, depense.tvaCentimes)
        assertEquals(10000L, depense.htCentimes)
    }

    @Test
    fun `le xlsx produit un classeur valide`() {
        val projet = Projet(id = 1, nom = "Mission Paris")
        val depenses = listOf(
            Depense(projetId = 1, date = "2026-10-12", montantCentimes = 24850, type = TypeDepense.HOTEL.name, tvaTauxBp = 1000),
            Depense(projetId = 1, date = "2026-10-13", montantCentimes = 8900, type = TypeDepense.TRAIN.name),
        )
        val feuilles = ExportManager.feuilles(projet, depenses)

        val sortie = ByteArrayOutputStream()
        XlsxWriter().ecrire(feuilles, sortie)
        val octets = sortie.toByteArray()

        // A real xlsx is a ZIP starting with "PK".
        assertEquals("PK", String(octets.copyOfRange(0, 2)))

        val entrees = mutableMapOf<String, String>()
        ZipInputStream(octets.inputStream()).use { zip ->
            var entree = zip.nextEntry
            while (entree != null) {
                entrees[entree.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entree = zip.nextEntry
            }
        }

        assertTrue(entrees.containsKey("[Content_Types].xml"))
        assertTrue(entrees.containsKey("xl/workbook.xml"))
        assertTrue(entrees.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entrees.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entrees.containsKey("xl/styles.xml"))

        val detail = entrees["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(detail.contains("Dépenses").not()) // the name lives in workbook.xml
        // Les dates sortent en jj/mm/aaaa, comme Fabrice les lit.
        assertTrue(detail.contains("12/10/2026"))
        assertTrue(detail.contains("Hôtel"))
        assertTrue(detail.contains("248.5") || detail.contains("248.50"))
        assertTrue(detail.contains("TOTAL"))

        val classeur = entrees["xl/workbook.xml"].orEmpty()
        assertTrue(classeur.contains("Dépenses"))
        assertTrue(classeur.contains("Synthèse"))

        val synthese = entrees["xl/worksheets/sheet2.xml"].orEmpty()
        assertTrue(synthese.contains("Mission Paris"))
        assertTrue(synthese.contains("337.5") || synthese.contains("337.50"))
    }

    @Test
    fun `le taux de change garde sa precision dans le xlsx`() {
        val projet = Projet(id = 1, nom = "Mission New York")
        val depenses = listOf(
            Depense(
                projetId = 1, date = "2026-10-12", montantCentimes = 10000, devise = "USD",
                tauxChange = 1.1205, type = TypeDepense.HOTEL.name,
            ),
        )
        val sortie = ByteArrayOutputStream()
        XlsxWriter().ecrire(ExportManager.feuilles(projet, depenses), sortie)

        var detail = ""
        ZipInputStream(sortie.toByteArray().inputStream()).use { zip ->
            var entree = zip.nextEntry
            while (entree != null) {
                if (entree.name == "xl/worksheets/sheet1.xml") detail = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entree = zip.nextEntry
            }
        }
        assertTrue(detail.contains("<v>1.1205</v>"))
    }

    /**
     * Régression : les colonnes « HT EUR » et « TVA EUR » du récap gardaient la
     * devise de la dépense. Une note de 100,00 $ à 1,1205 sortait à 89,25 € de
     * TTC mais 90,91 de HT : un HT supérieur au TTC dans le classeur remis à la
     * comptabilité, et une TVA récupérable fausse.
     */
    @Test
    fun `recap - HT et TVA des devises sont convertis en euros`() {
        val depense = Depense(
            projetId = 1, date = "2026-10-12", montantCentimes = 10000, devise = "USD",
            tauxChange = 1.1205, tvaTauxBp = 1000, type = TypeDepense.HOTEL.name,
        )
        // En dollars : 9,09 $ de TVA sur 100,00 $.
        assertEquals(909L, depense.tvaCentimes)
        assertEquals(9091L, depense.htCentimes)
        // En euros : 8,11 € de TVA, 81,13 € de HT pour 89,25 € de TTC.
        assertEquals(8925L, depense.montantEurCentimes)
        assertEquals(811L, depense.tvaEurCentimes)
        assertEquals(8113L, depense.htEurCentimes)
        assertTrue(depense.htEurCentimes!! < depense.montantEurCentimes!!)
        // Sans parité, pas de faux euro : la colonne reste vide comme le TTC.
        assertNull(depense.copy(tauxChange = null).tvaEurCentimes)
        assertNull(depense.copy(tauxChange = null).htEurCentimes)

        val projet = Projet(id = 1, nom = "Mission New York")
        val sortie = ByteArrayOutputStream()
        XlsxWriter().ecrire(ExportManager.feuilles(projet, listOf(depense)), sortie)
        val feuilles = feuillesDuClasseur(sortie.toByteArray())
        val detail = feuilles.getValue("xl/worksheets/sheet1.xml")
        val synthese = feuilles.getValue("xl/worksheets/sheet2.xml")

        // Colonnes U (HT EUR) et V (TVA EUR) de la ligne de la dépense.
        assertEquals("81.13", valeurCellule(detail, "U", 2))
        assertEquals("8.11", valeurCellule(detail, "V", 2))
        // Et le total « Dont TVA » de la synthèse somme la valeur convertie.
        assertEquals("8.11", valeurApresLibelle(synthese, "Dont TVA"))
    }

    private fun feuillesDuClasseur(octets: ByteArray): Map<String, String> {
        val feuilles = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(octets)).use { zip ->
            var entree = zip.nextEntry
            while (entree != null) {
                feuilles[entree.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entree = zip.nextEntry
            }
        }
        return feuilles
    }

    private fun valeurCellule(feuille: String, colonne: String, ligne: Int): String? =
        Regex("""<c r="${colonne}$ligne"[^>]*><v>([^<]*)</v></c>""")
            .find(feuille)?.groupValues?.get(1)

    /** Valeur de la cellule qui suit un libellé (« Dont TVA » → 8.11). */
    private fun valeurApresLibelle(feuille: String, libelle: String): String? =
        feuille.split("<row ").firstOrNull { it.contains(libelle) }
            ?.let { Regex("""<v>([^<]*)</v>""").find(it)?.groupValues?.get(1) }

    /**
     * Régression : le classeur est lui-même un ZIP. Écrit directement dans une
     * entrée du ZIP d'export, il refermait le flux parent, et l'entrée suivante
     * échouait avec « Stream closed » : aucun export ne sortait.
     */
    @Test
    fun `classeur ecrit dans une entree du ZIP d'export sans fermer le ZIP`() {
        val projet = Projet(id = 1, nom = "Mission Paris")
        val depenses = listOf(
            Depense(projetId = 1, date = "2026-10-12", montantCentimes = 24850, type = TypeDepense.HOTEL.name),
        )
        val sortie = ByteArrayOutputStream()
        ZipOutputStream(sortie).use { zip ->
            zip.putNextEntry(ZipEntry("recap.xlsx"))
            val versClasseur = XlsxWriter.bouclier(zip)
            XlsxWriter().ecrire(ExportManager.feuilles(projet, depenses), versClasseur)
            versClasseur.flush()
            zip.closeEntry()
            // L'entrée suivante est celle qui levait « Stream closed ».
            zip.putNextEntry(ZipEntry("piece.pdf"))
            zip.write("%PDF-1.4".toByteArray())
            zip.closeEntry()
        }

        val entrees = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(sortie.toByteArray())).use { zip ->
            var entree = zip.nextEntry
            while (entree != null) {
                entrees[entree.name] = zip.readBytes()
                zip.closeEntry()
                entree = zip.nextEntry
            }
        }
        assertEquals(setOf("recap.xlsx", "piece.pdf"), entrees.keys)

        // Le classeur reste un vrai xlsx : un ZIP avec ses feuilles.
        val interne = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(entrees.getValue("recap.xlsx"))).use { zip ->
            var entree = zip.nextEntry
            while (entree != null) {
                interne.add(entree.name)
                zip.closeEntry()
                entree = zip.nextEntry
            }
        }
        assertTrue(interne.contains("xl/workbook.xml"))
        assertTrue(interne.any { it.startsWith("xl/worksheets/sheet") })
    }

    @Test
    fun `entete du PDF - nom du fichier sans extension`() {
        assertEquals(
            "Mission_Paris_2026-10-12_hotel_248.50EUR_Justif1",
            ExportManager.enteteJustificatif("Mission_Paris_2026-10-12_hotel_248.50EUR_Justif1.pdf"),
        )
        // Un nom trop long est coupé : il doit tenir sur une ligne de la page.
        val long = "A".repeat(200) + ".pdf"
        val entete = ExportManager.enteteJustificatif(long)
        assertTrue(entete.length <= 90)
        assertTrue(entete.endsWith("…"))
    }

    @Test
    fun `dossier d'envoi PDF - prefixe societe projet horodatage`() {
        // Un dossier par envoi : ni ZIP ni xlsx dedans, uniquement des PDF.
        val nom = ExportManager.nomDossierPdf("Cabinet_", "Mission_Paris", "20261029-093000")
        assertEquals("pdf_Cabinet_Mission_Paris_20261029-093000", nom)
        assertEquals(
            "pdf_Mission_Paris_20261029-093000",
            ExportManager.nomDossierPdf("", "Mission_Paris", "20261029-093000"),
        )
    }

    @Test
    fun `colonne excel au dela de Z`() {
        val writer = XlsxWriter()
        assertEquals("A", writer.colonne(0))
        assertEquals("Z", writer.colonne(25))
        assertEquals("AA", writer.colonne(26))
        assertEquals("AB", writer.colonne(27))
    }

    @Test
    fun `bandeau projet - annonce en clair et coupe si trop long`() {
        // Le bandeau dit « Projet : … » : une feuille imprimée ne peut pas
        // confondre le nom de la mission avec celui du fournisseur.
        assertEquals("Projet : Mission Paris", ExportManager.libelleProjet("Mission Paris"))
        assertEquals("Projet : Mission Paris", ExportManager.libelleProjet("  Mission Paris  "))
        // Pas de projet : pas de bandeau du tout (la page reste comme avant).
        assertEquals("", ExportManager.libelleProjet(""))
        assertEquals("", ExportManager.libelleProjet("   "))
        // Un nom trop long est coupé, avec les points de suspension.
        val long = ExportManager.libelleProjet("A".repeat(120))
        assertTrue(long.endsWith("…"))
        assertTrue(long.length <= "Projet : ".length + 48)
    }

    @Test
    fun `option nom du projet sur les PDF - activee par defaut et conservee`() {
        // Comportement attendu d'une installation neuve : le nom du projet est
        // imprimé en tête des PDF.
        assertTrue(Parametres().nomProjetSurPdf)
        val coupe = Parametres().copy(nomProjetSurPdf = false)
        // L'aller-retour JSON (SharedPreferences) ne doit pas la perdre.
        assertTrue(Parametres.depuisJson(coupe.toJson()).nomProjetSurPdf.not())
        assertTrue(Parametres.depuisJson(Parametres().toJson()).nomProjetSurPdf)
    }
}
