package dev.ankiracha.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.ankiracha.ui.theme.Hielo
import dev.ankiracha.ui.theme.InfoFondo
import dev.ankiracha.ui.theme.Oro
import dev.ankiracha.ui.theme.TextoPrincipal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * "Administrar app si no se usa" (Android 11+). Anki Racha casi nunca se abre: el widget hace
 * todo. Tras unos meses Android la puede dar por "sin usar" y quitarle el permiso de leer
 * AnkiDroid, y el widget quedaría en "Error". Este aviso solo aparece si la restricción está
 * activa, y su botón abre directo el ajuste para desactivarla.
 */
object UnusedAppRestrictions {

    /** `true` si Android puede quitarle permisos o pausar la app por no usarla. */
    fun isRestricted(status: Int): Boolean = when (status) {
        UnusedAppRestrictionsConstants.API_30_BACKPORT,
        UnusedAppRestrictionsConstants.API_30,
        UnusedAppRestrictionsConstants.API_31,
        -> true
        else -> false // DISABLED, FEATURE_NOT_AVAILABLE, ERROR
    }

    suspend fun status(context: Context): Int {
        val future = PackageManagerCompat.getUnusedAppRestrictionsStatus(context)
        return suspendCancellableCoroutine { cont ->
            future.addListener(
                {
                    val status = runCatching { future.get() }.getOrDefault(UnusedAppRestrictionsConstants.ERROR)
                    if (cont.isActive) cont.resume(status)
                },
                ContextCompat.getMainExecutor(context),
            )
            cont.invokeOnCancellation { future.cancel(false) }
        }
    }
}

/** Tarjeta de aviso; no dibuja nada si la restricción está apagada o no existe en el teléfono. */
@Composable
fun UnusedAppWarning(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var status by remember { mutableIntStateOf(UnusedAppRestrictionsConstants.DISABLED) }
    var check by remember { mutableIntStateOf(0) }

    LaunchedEffect(check) { status = UnusedAppRestrictions.status(context) }
    // Al volver del ajuste del sistema (o de cualquier otro lado), se vuelve a revisar.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check++ }
    // La documentación pide abrirlo con startActivityForResult.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { check++ }

    if (!UnusedAppRestrictions.isRestricted(status)) return

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(InfoFondo)
            .padding(16.dp),
    ) {
        Text(
            "Android podría pausar Anki Racha",
            color = Oro,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Casi nunca abres la app porque el widget hace todo. Con «Administrar app si no se usa» " +
                "activado, Android puede quitarle el permiso de leer AnkiDroid y el widget dejaría " +
                "de actualizarse. Desactívalo en la pantalla que se abre.",
            color = TextoPrincipal.copy(alpha = 0.85f),
            fontSize = 14.sp,
            lineHeight = 19.sp,
        )
        Text(
            "Desactivar ›",
            color = Hielo,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    runCatching {
                        launcher.launch(
                            IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName),
                        )
                    }
                }
                .padding(vertical = 6.dp),
        )
    }
}
