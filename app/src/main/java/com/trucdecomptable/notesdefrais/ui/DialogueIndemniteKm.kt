package com.trucdecomptable.notesdefrais.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.trucdecomptable.notesdefrais.data.BaremeKm
import com.trucdecomptable.notesdefrais.data.CumulAnnuelKm
import com.trucdecomptable.notesdefrais.data.ItineraireOsrm
import com.trucdecomptable.notesdefrais.data.ItineraireRoute
import com.trucdecomptable.notesdefrais.data.Localisation
import com.trucdecomptable.notesdefrais.data.Parametres
import com.trucdecomptable.notesdefrais.data.PointGeo
import com.trucdecomptable.notesdefrais.data.ResultatItineraire
import com.trucdecomptable.notesdefrais.data.TrajetGps
import com.trucdecomptable.notesdefrais.util.centimesDe
import com.trucdecomptable.notesdefrais.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * Mileage allowance entry. The amount is not typed: it comes from the official
 * bracket, shown live with the formula used, so the figure can be checked before
 * it is recorded.
 *
 * La saisie manuelle reste le chemin par défaut. Le calcul par GPS est un mode
 * séparé, déclenché par un bouton : deux points, une confirmation explicite de
 * Fabrice, puis un itinéraire routier réel. Tant que les deux points ne sont
 * pas confirmés, aucune distance n'est calculée ni écrite dans le champ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueIndemniteKm(
    parametres: Parametres,
    onAnnuler: () -> Unit,
    onValider: (date: String, distanceKm: Int, trajet: String, fraisCentimes: Long, libelle: String) -> Unit,
) {
    var date by remember { mutableStateOf(Dates.aujourdhuiFr()) }
    var trajet by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var frais by remember { mutableStateOf("") }
    var libelle by remember { mutableStateOf("") }
    var choixDate by remember { mutableStateOf(false) }

    // --- Calcul par GPS : mode replié par défaut, jamais activé tout seul.
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    var modeGps by remember { mutableStateOf(false) }
    var points by remember { mutableStateOf(TrajetGps()) }
    var adresseDepart by remember { mutableStateOf("") }
    var adresseArrivee by remember { mutableStateOf("") }
    var chargementPoint by remember { mutableStateOf<String?>(null) }
    var erreurPoint by remember { mutableStateOf<String?>(null) }
    var ciblePermission by remember { mutableStateOf<String?>(null) }
    var itineraire by remember { mutableStateOf<ItineraireRoute?>(null) }
    var calculEnCours by remember { mutableStateOf(false) }
    var erreurItineraire by remember { mutableStateOf<String?>(null) }
    var tentative by remember { mutableStateOf(0) }
    var allerRetour by remember { mutableStateOf(false) }

    val anneeTrajet = Dates.frVersIso(date)?.let { BaremeKm.anneeDuTrajet(it) }
        ?: CumulAnnuelKm.anneeCourante()
    val distanceKm = distance.toIntOrNull() ?: 0
    val fraisCentimes = centimesDe(frais) ?: 0L
    val cumulAnnuel = CumulAnnuelKm.pourTrajet(parametres.kmAnnuels, parametres.kmAnnee, anneeTrajet)
    val indemnite = BaremeKm.indemniteCentimes(
        distanceKm = distanceKm,
        cumulAnnuelKm = cumulAnnuel,
        categorie = parametres.categorie,
        puissanceFiscale = parametres.puissanceFiscale,
        electrique = parametres.electrique,
        bareme = parametres.baremeKm,
    )
    val total = indemnite + fraisCentimes
    val valide = distanceKm > 0 && Dates.estValide(date)

    /** Position ponctuelle, jamais en arrière-plan : un clic, un point. */
    fun chercherPosition(cible: String) {
        if (chargementPoint != null) return
        erreurPoint = null
        chargementPoint = cible
        portee.launch {
            val point = withContext(Dispatchers.IO) {
                runCatching { Localisation.positionActuelle(contexte) }.getOrNull()
            }
            chargementPoint = null
            if (point == null) {
                erreurPoint = "Position indisponible : saisis une adresse pour ce point."
            } else {
                points = points.pointChange(estDepart = cible == "depart", point = point)
                erreurItineraire = null
            }
        }
    }

    /** Géocodage direct de l'adresse tapée pour ce point. */
    fun chercherAdresse(cible: String) {
        val texte = if (cible == "depart") adresseDepart else adresseArrivee
        if (texte.isBlank() || chargementPoint != null) return
        erreurPoint = null
        chargementPoint = cible
        portee.launch {
            val point = withContext(Dispatchers.IO) {
                runCatching { Localisation.pointDepuisAdresse(contexte, texte) }.getOrNull()
            }
            chargementPoint = null
            if (point == null) {
                erreurPoint = "Adresse introuvable. Précise la ville ou le code postal, ou utilise la position actuelle."
            } else {
                points = points.pointChange(estDepart = cible == "depart", point = point)
                erreurItineraire = null
            }
        }
    }

    val permissionLocalisation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { reponses ->
        val cible = ciblePermission
        ciblePermission = null
        if (reponses.values.any { it }) {
            cible?.let { chercherPosition(it) }
        } else {
            erreurPoint = "Position refusée : saisis une adresse, ou la distance à la main."
        }
    }

    fun demanderPosition(cible: String) {
        if (Localisation.permissionAccordee(contexte)) {
            chercherPosition(cible)
        } else {
            // La demande système ne part que de ce geste.
            ciblePermission = cible
            permissionLocalisation.launch(Localisation.PERMISSIONS)
        }
    }

    // L'itinéraire ne part qu'après la confirmation des deux points.
    LaunchedEffect(points.confirme, points.depart, points.arrivee, tentative) {
        if (!points.confirme) return@LaunchedEffect
        val depart = points.depart ?: return@LaunchedEffect
        val arrivee = points.arrivee ?: return@LaunchedEffect
        calculEnCours = true
        erreurItineraire = null
        itineraire = null
        when (val resultat = ItineraireOsrm.calculer(depart, arrivee)) {
            is ResultatItineraire.Succes -> {
                itineraire = resultat.route
                if (trajet.isBlank()) trajet = "${depart.libelleAffiche()} → ${arrivee.libelleAffiche()}"
            }
            is ResultatItineraire.Echec -> erreurItineraire = resultat.message
        }
        calculEnCours = false
    }

    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Indemnité kilométrique") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Date (jj/mm/aaaa)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { choixDate = true }) {
                        Icon(Icons.Default.DateRange, contentDescription = "Choisir une date")
                    }
                }
                // Barème plus ancien que le trajet : avertissement visible, mais
                // la saisie continue.
                BaremeKm.avertissementAnnee(parametres.baremeKm, anneeTrajet)?.let { alerte ->
                    Column(
                        Modifier.fillMaxWidth()
                            .background(ORANGE_FOND, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                    ) {
                        Text(alerte, style = MaterialTheme.typography.bodySmall, color = ORANGE_TEXTE)
                    }
                }
                OutlinedTextField(
                    value = trajet,
                    onValueChange = { trajet = it },
                    label = { Text("Trajet (Asnières → Rouen)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = distance,
                    onValueChange = { distance = it.filter { c -> c.isDigit() } },
                    label = { Text("Distance (km)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = frais,
                    onValueChange = { frais = it },
                    label = { Text("Péages et stationnement (optionnel)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = libelle,
                    onValueChange = { libelle = it },
                    label = { Text("Objet du déplacement") },
                    modifier = Modifier.fillMaxWidth(),
                )

                // ------------------------------------------------ calcul par GPS
                OutlinedButton(
                    onClick = { modeGps = !modeGps },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (modeGps) "Masquer le calcul par GPS" else "Calculer la distance par GPS")
                }
                if (modeGps) {
                    BlocCalculGps(
                        points = points,
                        adresseDepart = adresseDepart,
                        adresseArrivee = adresseArrivee,
                        chargementPoint = chargementPoint,
                        erreurPoint = erreurPoint,
                        itineraire = itineraire,
                        calculEnCours = calculEnCours,
                        erreurItineraire = erreurItineraire,
                        allerRetour = allerRetour,
                        onAdresseDepart = { adresseDepart = it },
                        onAdresseArrivee = { adresseArrivee = it },
                        onPosition = { cible -> demanderPosition(cible) },
                        onChercherAdresse = { cible -> chercherAdresse(cible) },
                        onEffacer = { cible -> points = points.pointEfface(estDepart = cible == "depart") },
                        onConfirmer = { points = points.confirmer() },
                        onModifier = {
                            points = points.modifier()
                            itineraire = null
                            erreurItineraire = null
                        },
                        onAllerRetour = { allerRetour = it },
                        onReessayer = { tentative += 1 },
                        onUtiliser = { route ->
                            distance = ItineraireOsrm.distanceKm(route.distanceMetres, allerRetour).toString()
                            if (trajet.isBlank()) {
                                val depart = points.depart?.libelleAffiche().orEmpty()
                                val arrivee = points.arrivee?.libelleAffiche().orEmpty()
                                trajet = "$depart → $arrivee"
                            }
                        },
                    )
                }

                Text(
                    BaremeKm.explication(
                        distanceKm = distanceKm,
                        cumulAnnuelKm = cumulAnnuel,
                        categorie = parametres.categorie,
                        puissanceFiscale = parametres.puissanceFiscale,
                        electrique = parametres.electrique,
                        bareme = parametres.baremeKm,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (parametres.plaque.isNotBlank()) {
                    Text("Véhicule ${parametres.plaque}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    String.format(
                        Locale.FRANCE,
                        "Indemnité %.2f €%s · total %.2f €",
                        indemnite / 100.0,
                        if (fraisCentimes > 0) String.format(Locale.FRANCE, " + frais %.2f €", fraisCentimes / 100.0) else "",
                        total / 100.0,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (parametres.puissanceFiscale <= 0) {
                    Text(
                        "Renseigne la puissance fiscale dans le paramétrage pour un calcul exact.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valide,
                onClick = { onValider(Dates.frVersIso(date) ?: date.trim(), distanceKm, trajet.trim(), fraisCentimes, libelle.trim()) },
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onAnnuler) { Text("Annuler") } },
    )

    if (choixDate) {
        val etat = rememberDatePickerState(
            initialSelectedDateMillis = runCatching {
                LocalDate.parse(Dates.frVersIso(date).orEmpty()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull(),
        )
        DatePickerDialog(
            onDismissRequest = { choixDate = false },
            confirmButton = {
                TextButton(onClick = {
                    etat.selectedDateMillis?.let { millis ->
                        date = Dates.isoVersFr(java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    choixDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { choixDate = false }) { Text("Annuler") } },
        ) {
            DatePicker(state = etat)
        }
    }
}

/**
 * Départ, arrivée, confirmation, itinéraire. Aucun champ de ce bloc ne remplit
 * la distance : seul « Utiliser cette distance » le fait, après confirmation.
 */
@Composable
private fun BlocCalculGps(
    points: TrajetGps,
    adresseDepart: String,
    adresseArrivee: String,
    chargementPoint: String?,
    erreurPoint: String?,
    itineraire: ItineraireRoute?,
    calculEnCours: Boolean,
    erreurItineraire: String?,
    allerRetour: Boolean,
    onAdresseDepart: (String) -> Unit,
    onAdresseArrivee: (String) -> Unit,
    onPosition: (String) -> Unit,
    onChercherAdresse: (String) -> Unit,
    onEffacer: (String) -> Unit,
    onConfirmer: () -> Unit,
    onModifier: () -> Unit,
    onAllerRetour: (Boolean) -> Unit,
    onReessayer: () -> Unit,
    onUtiliser: (ItineraireRoute) -> Unit,
) {
    Text("Calculer par GPS", style = MaterialTheme.typography.titleSmall)
    Text(TEXTE_CONSENTEMENT_ITINERAIRE, style = MaterialTheme.typography.bodySmall)

    LignePoint(
        titre = "Départ",
        libelleAdresse = "Adresse du départ",
        point = points.depart,
        adresse = adresseDepart,
        onAdresse = onAdresseDepart,
        enCours = chargementPoint == "depart",
        onPosition = { onPosition("depart") },
        onChercher = { onChercherAdresse("depart") },
        onEffacer = { onEffacer("depart") },
    )
    LignePoint(
        titre = "Arrivée",
        libelleAdresse = "Adresse d'arrivée",
        point = points.arrivee,
        adresse = adresseArrivee,
        onAdresse = onAdresseArrivee,
        enCours = chargementPoint == "arrivee",
        onPosition = { onPosition("arrivee") },
        onChercher = { onChercherAdresse("arrivee") },
        onEffacer = { onEffacer("arrivee") },
    )

    erreurPoint?.let { erreur ->
        Text(erreur, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }

    when {
        // Étape de validation : on montre les deux points, rien d'autre.
        points.pret && !points.confirme -> {
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Vérifie les deux points avant le calcul", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Départ : ${points.depart?.libelleAffiche().orEmpty()} · " +
                        "Arrivée : ${points.arrivee?.libelleAffiche().orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Les deux coordonnées seront envoyées au service d'itinéraire OSRM.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirmer, modifier = Modifier.weight(1f)) {
                    Text("Confirmer")
                }
                OutlinedButton(onClick = onModifier, modifier = Modifier.weight(1f)) {
                    Text("Modifier")
                }
            }
        }

        points.confirme -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(checked = allerRetour, onCheckedChange = onAllerRetour)
                Text("Aller-retour (distance doublée)", style = MaterialTheme.typography.bodyMedium)
            }
            when {
                calculEnCours -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text("  Calcul de l'itinéraire…", style = MaterialTheme.typography.bodySmall)
                }
                itineraire != null -> {
                    val km = ItineraireOsrm.distanceKm(itineraire.distanceMetres, allerRetour)
                    Text(
                        "$km km · ${ItineraireOsrm.dureeLisible(itineraire.dureeSecondes)}" +
                            if (allerRetour) " (aller-retour)" else " (aller simple)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Distance routière réelle, itinéraire OSRM.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = { onUtiliser(itineraire) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Utiliser cette distance")
                    }
                }
                else -> {
                    erreurItineraire?.let { erreur ->
                        Text(erreur, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onReessayer, modifier = Modifier.weight(1f)) {
                            Text("Réessayer")
                        }
                        OutlinedButton(onClick = onModifier, modifier = Modifier.weight(1f)) {
                            Text("Modifier les points")
                        }
                    }
                }
            }
        }

        else -> {
            Text(
                "Renseigne le départ et l'arrivée : position actuelle ou adresse. " +
                    "La distance ne sera calculée qu'après ta confirmation.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun LignePoint(
    titre: String,
    libelleAdresse: String,
    point: PointGeo?,
    adresse: String,
    onAdresse: (String) -> Unit,
    enCours: Boolean,
    onPosition: () -> Unit,
    onChercher: () -> Unit,
    onEffacer: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titre, style = MaterialTheme.typography.labelLarge)
        if (point != null) {
            Text(point.libelleAffiche(), style = MaterialTheme.typography.bodyMedium)
            Text(point.coordonneesLisible(), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPosition, enabled = !enCours) {
                    Text(if (enCours) "Position en cours…" else "Reprendre ma position")
                }
                TextButton(onClick = onEffacer, enabled = !enCours) {
                    Text("Changer")
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = adresse,
                    onValueChange = onAdresse,
                    label = { Text(libelleAdresse) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onChercher, enabled = !enCours && adresse.isNotBlank()) {
                    Text("Chercher")
                }
            }
            OutlinedButton(onClick = onPosition, enabled = !enCours, modifier = Modifier.fillMaxWidth()) {
                Text(if (enCours) "Position en cours…" else "Ma position actuelle")
            }
        }
    }
}
