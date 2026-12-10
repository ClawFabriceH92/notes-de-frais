package com.trucdecomptable.notesdefrais.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.trucdecomptable.notesdefrais.data.BaremePersonnalise
import com.trucdecomptable.notesdefrais.data.CategorieVehicule
import com.trucdecomptable.notesdefrais.data.CumulAnnuelKm
import com.trucdecomptable.notesdefrais.data.LigneBareme

/** Orange du bandeau d'avertissement : lisible, sans crier. */
internal val ORANGE_FOND = Color(0xFFFFE0B2)
internal val ORANGE_TEXTE = Color(0xFF6B3D00)

/**
 * Section « Barème kilométrique » du paramétrage.
 *
 * Le tableau affiché est celui de la catégorie du véhicule paramétré, et
 * l'énergie se choisit par une puce : thermique ou électrique (coefficients
 * majorés déjà compris). Chaque frappe met à jour le barème remonté par
 * [onBareme] ; les contrôles (coefficients, bornes, année) sont faits à
 * l'enregistrement, avec un message explicite plutôt qu'un crash.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlocBaremeKm(
    bareme: BaremePersonnalise,
    categorie: CategorieVehicule,
    electriqueParDefaut: Boolean,
    onBareme: (BaremePersonnalise) -> Unit,
) {
    // Les états d'édition sont rattachés à la catégorie et à l'énergie : changer
    // de véhicule recharge le bon tableau au lieu de recopier l'ancien.
    var energieElectrique by remember { mutableStateOf(electriqueParDefaut) }
    var annee by remember(categorie) { mutableStateOf(bareme.annee.toString()) }
    var borne1 by remember(categorie) { mutableStateOf(bareme.bornes(categorie).first.toString()) }
    var borne2 by remember(categorie) { mutableStateOf(bareme.bornes(categorie).second.toString()) }
    var lignes by remember(categorie, energieElectrique) {
        mutableStateOf(bareme.lignes(categorie, energieElectrique).map { ligne -> SaisieLigne.depuis(ligne) })
    }

    fun publier(
        nouvellesLignes: List<SaisieLigne> = lignes,
        nouvelleAnnee: String = annee,
        nouvelleBorne1: String = borne1,
        nouvelleBorne2: String = borne2,
    ) {
        val modele = bareme
            .copy(annee = nouvelleAnnee.trim().toIntOrNull() ?: 0)
            .avecBornes(
                categorie,
                nouvelleBorne1.trim().toIntOrNull() ?: 0,
                nouvelleBorne2.trim().toIntOrNull() ?: 0,
            )
            .avecLignes(categorie, energieElectrique, nouvellesLignes.map { it.versLigne() })
        onBareme(modele)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Barème kilométrique", style = MaterialTheme.typography.titleMedium)
        val anneeCourante = CumulAnnuelKm.anneeCourante()
        if (bareme.annee < anneeCourante) {
            // Avertissement, pas un blocage : le barème reste utilisable.
            Column(
                Modifier.fillMaxWidth()
                    .background(ORANGE_FOND, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    "Barème ${bareme.annee} : il est plus ancien que l'année en cours ($anneeCourante).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ORANGE_TEXTE,
                )
                Text(
                    "Les trajets de $anneeCourante seront calculés avec ce barème tant qu'il n'est pas mis à jour.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ORANGE_TEXTE,
                )
            }
        }
        Text(
            "Année du barème et bornes des tranches, en kilomètres. Les coefficients " +
                "sont en euros par kilomètre, le forfait de la 2e tranche en euros.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChampNombre(
                valeur = annee,
                libelle = "Année (4 chiffres)",
                onValeur = { texte ->
                    annee = texte
                    publier(nouvelleAnnee = texte)
                },
                chiffresSeulement = true,
                modifier = Modifier.weight(1f),
            )
            ChampNombre(
                valeur = borne1,
                libelle = "1re borne (km)",
                onValeur = { texte ->
                    borne1 = texte
                    publier(nouvelleBorne1 = texte)
                },
                chiffresSeulement = true,
                modifier = Modifier.weight(1f),
            )
            if (categorie.tranches >= 3) {
                ChampNombre(
                    valeur = borne2,
                    libelle = "2e borne (km)",
                    onValeur = { texte ->
                        borne2 = texte
                        publier(nouvelleBorne2 = texte)
                    },
                    chiffresSeulement = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (categorie.tranches < 3) {
            // Ne pas laisser croire à une troisième tranche qui n'existe pas
            // dans le barème officiel du cyclomoteur.
            Text(
                "Cyclomoteur : deux tranches seulement. Au-delà de ${borne1.ifBlank { "3 000" }} km, " +
                    "le coefficient et le forfait de 2e tranche s'appliquent sans limite haute.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Text("Lignes ${categorie.label}", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PuceChoix(
                selected = !energieElectrique,
                onClick = { energieElectrique = false },
                label = { Text("Thermique") },
            )
            PuceChoix(
                selected = energieElectrique,
                onClick = { energieElectrique = true },
                label = { Text("Électrique (majoré)") },
            )
        }

        lignes.forEachIndexed { index, ligne ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    BaremePersonnalise.libelleLigne(categorie, lignes.map { it.modele }, ligne.modele),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChampNombre(
                        valeur = ligne.coef1,
                        libelle = "Coef. 1re tranche",
                        onValeur = { texte -> lignes = lignes.maj(index) { it.copy(coef1 = texte) }; publier() },
                        modifier = Modifier.weight(1f),
                    )
                    ChampNombre(
                        valeur = ligne.coef2,
                        libelle = "Coef. 2e tranche",
                        onValeur = { texte -> lignes = lignes.maj(index) { it.copy(coef2 = texte) }; publier() },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChampNombre(
                        valeur = ligne.forfait2,
                        libelle = "Forfait 2e tranche (€)",
                        onValeur = { texte -> lignes = lignes.maj(index) { it.copy(forfait2 = texte) }; publier() },
                        modifier = Modifier.weight(1f),
                    )
                    // Pas de 3e tranche pour un barème qui n'en a que deux.
                    if (categorie.tranches >= 3) {
                        ChampNombre(
                            valeur = ligne.coef3,
                            libelle = "Coef. 3e tranche",
                            onValeur = { texte -> lignes = lignes.maj(index) { it.copy(coef3 = texte) }; publier() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                val officiel = BaremePersonnalise.OFFICIEL
                annee = officiel.annee.toString()
                borne1 = officiel.bornes(categorie).first.toString()
                borne2 = officiel.bornes(categorie).second.toString()
                lignes = officiel.lignes(categorie, energieElectrique).map { SaisieLigne.depuis(it) }
                onBareme(officiel)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Rétablir le barème officiel")
        }
        Text(
            "Source : economie.gouv.fr / URSSAF, article 6 B de l'annexe IV au CGI. " +
                "Rétablir remet toutes les catégories et les deux énergies au barème officiel " +
                "livré avec l'app (${BaremePersonnalise.OFFICIEL.annee}).",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Les champs restent du texte : on peut taper « 0, » sans que la virgule disparaisse. */
private data class SaisieLigne(
    val cvMax: Int,
    val coef1: String,
    val coef2: String,
    val forfait2: String,
    val coef3: String,
) {
    val modele: LigneBareme get() = versLigne()

    fun versLigne(): LigneBareme = LigneBareme(
        cvMax = cvMax,
        coef1 = nombre(coef1),
        coef2 = nombre(coef2),
        forfait2 = nombre(forfait2),
        coef3 = nombre(coef3),
    )

    companion object {
        fun depuis(ligne: LigneBareme): SaisieLigne = SaisieLigne(
            cvMax = ligne.cvMax,
            coef1 = decimal(ligne.coef1),
            coef2 = decimal(ligne.coef2),
            forfait2 = decimal(ligne.forfait2),
            coef3 = decimal(ligne.coef3),
        )

        /** Une saisie illisible vaut 0 : la validation la refuse avec un message clair. */
        private fun nombre(texte: String): Double =
            texte.trim().replace(',', '.').replace(" ", "").toDoubleOrNull() ?: 0.0

        private fun decimal(valeur: Double): String =
            java.math.BigDecimal.valueOf(valeur).stripTrailingZeros().toPlainString().replace('.', ',')
    }
}

private fun List<SaisieLigne>.maj(index: Int, transformation: (SaisieLigne) -> SaisieLigne): List<SaisieLigne> =
    mapIndexed { position, ligne -> if (position == index) transformation(ligne) else ligne }

@Composable
private fun ChampNombre(
    valeur: String,
    libelle: String,
    onValeur: (String) -> Unit,
    modifier: Modifier = Modifier,
    chiffresSeulement: Boolean = false,
) {
    OutlinedTextField(
        value = valeur,
        onValueChange = { texte ->
            val filtre = if (chiffresSeulement) {
                texte.filter { caractere -> caractere.isDigit() }
            } else {
                texte.filter { caractere -> caractere.isDigit() || caractere == ',' || caractere == '.' }
            }
            onValeur(filtre)
        },
        label = { Text(libelle, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (chiffresSeulement) KeyboardType.Number else KeyboardType.Decimal,
        ),
        modifier = modifier,
    )
}

/** Liste des erreurs du barème, telle qu'elle s'affiche dans le dialogue. */
@Composable
fun DialogueErreursBareme(erreurs: List<String>, onFermer: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Barème à corriger") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Le paramétrage n'a pas été enregistré :")
                erreurs.forEach { erreur ->
                    Text("• $erreur", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onFermer) { Text("Corriger") }
        },
    )
}
