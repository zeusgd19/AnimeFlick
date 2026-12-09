import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tag: String,
    val body: String,
    val assets: List<GitHubAsset>
)


var updatedInfo by mutableStateOf("");
fun getInstalledVersion(context: Context): String? {
    return try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
        "0.0.0"
    }
}

fun isVersionGreater(remote: String, local: String): Boolean {
    val remoteParts = remote.split(".").mapNotNull { it.toIntOrNull() }
    val localParts = local.split(".").mapNotNull { it.toIntOrNull() }
    val length = maxOf(remoteParts.size, localParts.size)
    for (i in 0 until length) {
        val r = remoteParts.getOrElse(i) { 0 }
        val l = localParts.getOrElse(i) { 0 }
        if (r > l) return true
        if (r < l) return false
    }
    return false
}

suspend fun getUpdatedInfo(): String {
    return updatedInfo
}

suspend fun checkForUpdateFromGitHub(context: Context): String? {
    return try {
        val client = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val response = client.get("https://api.github.com/repos/zeusgd19/AnimeFlick/releases/latest")
        val release = response.body<GitHubRelease>()

        updatedInfo = release.body

        val currentVersion = getInstalledVersion(context) ?: "0.0.0"
        val remoteVersion = release.tag.removePrefix("v")

        if (isVersionGreater(remoteVersion, currentVersion)) {
            release.assets.firstOrNull { it.name.endsWith(".apk") }?.downloadUrl
        } else {
            null
        }
    } catch (e: Exception) {
        e.printStackTrace()
        // Aquí puedes devolver null o lanzar un estado de error al ViewModel si quieres mostrar algo
        Toast.makeText(context, "Ha habido un error intentando buscar la actualización", Toast.LENGTH_SHORT).show()
        null
    }
}

/**
 * Descarga el APK con DownloadManager y abre el instalador al terminar.
 * - El aviso de "descarga completada" lo envía el proceso de descargas del sistema,
 *   así que el receptor tiene que ser EXPORTED (con NOT_EXPORTED no llegaba en Android 14).
 * - Funciona desde Android 7 (antes exigía Android 13 y fallaba en versiones antiguas).
 * - Si falta el permiso de "instalar apps desconocidas", abre esa pantalla de Ajustes.
 */
fun downloadAndInstall(context: Context, url: String) {
    val appContext = context.applicationContext
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !appContext.packageManager.canRequestPackageInstalls()
    ) {
        Toast.makeText(context, "Permite instalar apps de AnimeFlick y vuelve a pulsar Actualizar", Toast.LENGTH_LONG).show()
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return
    }

    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle("Actualización de AnimeFlick")
        .setDescription("Descargando nueva versión...")
        .setMimeType("application/vnd.android.package-archive")
        .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, "AnimeFlick-${System.currentTimeMillis()}.apk")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val downloadId = manager.enqueue(request)
    Toast.makeText(context, "Descargando actualización...", Toast.LENGTH_SHORT).show()

    val onComplete = object : BroadcastReceiver() {
        override fun onReceive(ctxt: Context, intent: Intent) {
            if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
            runCatching { appContext.unregisterReceiver(this) }
            val uri = manager.getUriForDownloadedFile(downloadId)
            if (uri == null) {
                Toast.makeText(appContext, "No se pudo descargar la actualización", Toast.LENGTH_LONG).show()
                return
            }
            val installIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            runCatching { appContext.startActivity(installIntent) }
        }
    }
    ContextCompat.registerReceiver(
        appContext,
        onComplete,
        IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
        ContextCompat.RECEIVER_EXPORTED
    )
}
