package com.trucdecomptable.notesdefrais.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Prise de vue intégrée : l'aperçu est dans l'application, une grille se pose
 * dessus pour aligner le ticket, et la photo passe tout de suite par l'écran de
 * recadrage. L'appareil photo du système, lui, ne permet ni l'un ni l'autre :
 * ses réglages ne s'ouvrent pas à l'application.
 *
 * La photo validée est écrite dans le cache puis rendue à l'appelant, qui la
 * traite exactement comme une photo venue de la galerie.
 */

/** Choix retenus pendant la session (grille et flash se gardent d'une photo à l'autre). */
private object ReglagesPhoto {
    var grille = true
    var flash = false
}

@Composable
fun DialoguePriseDeVue(
    onFermer: () -> Unit,
    /** [recadre] vaut vrai quand le cadre a été resserré : l'OCR ne recadre plus. */
    onPhoto: (File, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val portee = rememberCoroutineScope()
    // Le cycle de la fenêtre principale, pas celui du dialogue : CameraX doit
    // être liée à un écran réellement repris pour que l'aperçu démarre.
    val cycle = LocalLifecycleOwner.current

    var autorise by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    // Refus définitif : relancer la demande ne montre plus rien, il faut passer
    // par les réglages du téléphone.
    var refuse by remember { mutableStateOf(false) }
    val demandePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { accorde ->
        autorise = accorde
        refuse = !accorde
    }
    LaunchedEffect(Unit) {
        if (!autorise) demandePermission.launch(Manifest.permission.CAMERA)
        // Les photos de travail restent dans le cache : on efface les vieilles
        // au passage, sinon chaque prise de vue en laisse une pour toujours.
        withContext(Dispatchers.IO) { purgerCache(context) }
    }

    // Photo brute, puis son image décodée pour le recadrage.
    var brute by remember { mutableStateOf<File?>(null) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var chargement by remember { mutableStateOf(false) }
    var erreur by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(brute) {
        val fichier = brute ?: return@LaunchedEffect
        chargement = true
        erreur = null
        val decodee = withContext(Dispatchers.IO) { photoOrientee(fichier) }
        image = decodee?.asImageBitmap()
        if (decodee == null) {
            erreur = "Photo illisible : reprends-la"
            brute?.delete()
            brute = null
        }
        chargement = false
    }

    Dialog(
        onDismissRequest = onFermer,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val photo = image
            when {
                !autorise -> MessagePermission(
                    refuse = refuse,
                    onReglages = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    },
                    onDemander = { demandePermission.launch(Manifest.permission.CAMERA) },
                    onFermer = onFermer,
                )

                photo != null -> EditeurRecadrage(
                    source = photo,
                    onAnnuler = {
                        brute?.delete()
                        brute = null
                        image = null
                    },
                    onValider = { bitmap ->
                        val origine = brute
                        // Mêmes dimensions que l'image source = rien n'a été
                        // coupé : le recadrage automatique garde ses droits.
                        val recadre = bitmap.width != photo.width || bitmap.height != photo.height
                        portee.launch {
                            val fichier = withContext(Dispatchers.IO) { ecrirePhoto(context, bitmap) }
                            origine?.delete()
                            onPhoto(fichier, recadre)
                        }
                    },
                )

                chargement -> CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> VueCamera(
                    cycle = cycle,
                    onFermer = onFermer,
                    onCapture = { fichier -> brute = fichier },
                    onErreur = { message -> erreur = message },
                )
            }

            erreur?.let { message ->
                Text(
                    message,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xCC000000))
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MessagePermission(
    refuse: Boolean,
    onReglages: () -> Unit,
    onDemander: () -> Unit,
    onFermer: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "L'appareil photo a besoin de ton accord pour prendre le justificatif.",
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = if (refuse) onReglages else onDemander) {
            Text(if (refuse) "Ouvrir les réglages" else "Autoriser", color = Color.White)
        }
        TextButton(onClick = onFermer) { Text("Fermer", color = Color.White) }
    }
}

@Composable
private fun VueCamera(
    cycle: androidx.lifecycle.LifecycleOwner,
    onFermer: () -> Unit,
    onCapture: (File) -> Unit,
    onErreur: (String) -> Unit,
) {
    val context = LocalContext.current

    val apercu = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoomMax by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var flashDispo by remember { mutableStateOf(false) }
    var grille by remember { mutableStateOf(ReglagesPhoto.grille) }
    var flash by remember { mutableStateOf(ReglagesPhoto.flash) }
    // Le cliché est en cours d'écriture : un second appui ferait deux photos.
    var enCours by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val fournisseur = fournisseurCamera(context)
            val viseur = Preview.Builder().build().also { it.setSurfaceProvider(apercu.surfaceProvider) }
            fournisseur.unbindAll()
            val liee = fournisseur.bindToLifecycle(
                cycle,
                CameraSelector.DEFAULT_BACK_CAMERA,
                viseur,
                capture,
            )
            camera = liee
            flashDispo = liee.cameraInfo.hasFlashUnit()
            zoomMax = liee.cameraInfo.zoomState.value?.maxZoomRatio?.coerceAtLeast(1f) ?: 1f
            capture.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        } catch (e: Exception) {
            onErreur("Appareil photo indisponible : ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun capturer() {
        if (enCours) return
        enCours = true
        val dossier = File(context.cacheDir, "photos").apply { mkdirs() }
        val fichier = File(dossier, "photo-${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(fichier).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(resultat: ImageCapture.OutputFileResults) {
                    enCours = false
                    onCapture(fichier)
                }

                override fun onError(exception: ImageCaptureException) {
                    enCours = false
                    fichier.delete()
                    onErreur("Photo non enregistrée : ${exception.message ?: "erreur"}")
                }
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { apercu },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoomMax) {
                    detectTransformGestures { _, _, facteur, _ ->
                        val nouvelle = (zoom * facteur).coerceIn(1f, zoomMax)
                        if (nouvelle != zoom) {
                            zoom = nouvelle
                            camera?.cameraControl?.setZoomRatio(nouvelle)
                        }
                    }
                },
        )

        if (grille) {
            Canvas(Modifier.fillMaxSize()) {
                val couleur = Color.White.copy(alpha = 0.45f)
                for (part in 1..2) {
                    val x = size.width * part / 3f
                    val y = size.height * part / 3f
                    drawLine(couleur, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                    drawLine(couleur, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconePhoto(Icons.Default.Close, "Fermer", onFermer)
            Text(
                if (grille) "Grille : aligne les bords du ticket" else "Appuie pour prendre la photo",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconePhoto(
                if (grille) Icons.Default.GridOn else Icons.Default.GridOff,
                if (grille) "Masquer la grille" else "Afficher la grille",
            ) {
                grille = !grille
                ReglagesPhoto.grille = grille
            }
            if (flashDispo) {
                IconePhoto(
                    if (flash) Icons.Default.FlashOn else Icons.Default.FlashOff,
                    if (flash) "Couper le flash" else "Allumer le flash",
                ) {
                    flash = !flash
                    ReglagesPhoto.flash = flash
                    capture.flashMode =
                        if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(84.dp)
                    .border(4.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .padding(8.dp)
                    .background(Color.White, CircleShape)
                    .clickable { capturer() },
            )
            if (zoom > 1.01f) {
                Text(
                    "${"%.1f".format(zoom)}×",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun IconePhoto(icone: ImageVector, description: String, action: () -> Unit) {
    IconButton(onClick = action) {
        Icon(icone, contentDescription = description, tint = Color.White)
    }
}

/** Attend le fournisseur CameraX ; la liaison se fait ensuite sur le fil principal. */
private suspend fun fournisseurCamera(context: Context): ProcessCameraProvider {
    val futur = ProcessCameraProvider.getInstance(context)
    return suspendCancellableCoroutine { suite ->
        futur.addListener(
            {
                try {
                    suite.resume(futur.get())
                } catch (e: Exception) {
                    suite.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }
}

/** Décode la photo en appliquant son orientation EXIF (portrait, paysage). */
private fun photoOrientee(fichier: File, maxPx: Int = 2600): Bitmap? {
    val orientation = runCatching {
        ExifInterface(fichier.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    var bitmap = decoderAvecPlafond(fichier, maxPx) ?: return null
    val matrice = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrice.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrice.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrice.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrice.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrice.postScale(1f, -1f)
    }
    if (!matrice.isIdentity) {
        val tournee = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrice, true)
        if (tournee !== bitmap) bitmap.recycle()
        bitmap = tournee
    }
    return bitmap
}

/** Efface les photos de travail de plus d'un jour. */
private fun purgerCache(context: Context) {
    val limite = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    runCatching {
        File(context.cacheDir, "photos").listFiles()?.forEach { fichier ->
            if (fichier.lastModified() < limite) fichier.delete()
        }
    }
}

/** Écrit la photo recadrée dans le cache ; le stockage définitif suit le circuit habituel. */
private fun ecrirePhoto(context: Context, bitmap: Bitmap): File {
    val dossier = File(context.cacheDir, "photos").apply { mkdirs() }
    val fichier = File(dossier, "recadre-${System.currentTimeMillis()}.jpg")
    FileOutputStream(fichier).use { sortie ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, sortie)
    }
    return fichier
}
