package com.dali951.chargeflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dali951.chargeflow.BuildConfig
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.update.DownloadProgress
import com.dali951.chargeflow.data.update.GitHubUpdateRepository
import com.dali951.chargeflow.data.update.UpdateInfo
import com.dali951.chargeflow.ui.theme.cfColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun UpdateDialog(
    info: UpdateInfo,
    updateRepo: GitHubUpdateRepository,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var progress by remember { mutableStateOf<DownloadProgress?>(null) }
    var pendingApk by remember { mutableStateOf<File?>(null) }
    var needsInstallPerm by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }

    fun triggerInstall(apk: File) {
        if (updateRepo.canInstallPackages()) {
            needsInstallPerm = false
            val launched = updateRepo.launchApkInstaller(apk)
            if (launched) {
                onDismiss()
            } else {
                progress = DownloadProgress.Failed("No package installer available on this device.")
            }
        } else {
            pendingApk = apk
            needsInstallPerm = true
        }
    }

    DisposableEffect(lifecycleOwner, needsInstallPerm, pendingApk) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                val apk = pendingApk
                if (needsInstallPerm && apk != null && updateRepo.canInstallPackages()) {
                    triggerInstall(apk)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Dialog(onDismissRequest = {
        if (progress !is DownloadProgress.Running && progress !is DownloadProgress.Verifying) onDismiss()
    }) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Update Available", style = MaterialTheme.typography.headlineMedium, color = colors.onSurface)
                Spacer(Modifier.height(6.dp))
                val current = BuildConfig.VERSION_NAME.removeSuffix("-debug")
                val sizeMb = if (info.apkSizeBytes > 0) {
                    String.format(Locale.US, " · %.1f MB", info.apkSizeBytes / (1024.0 * 1024.0))
                } else ""
                Text(
                    text = "v$current → v${info.versionName}$sizeMb",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primary,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = info.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                when (val p = progress) {
                    is DownloadProgress.Running -> {
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { p.fraction },
                            color = colors.primary,
                            trackColor = colors.navPill,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        val pct = (p.fraction * 100f).toInt()
                        val readMb = p.bytesRead / (1024.0 * 1024.0)
                        val totMb = p.totalBytes / (1024.0 * 1024.0)
                        Text(
                            text = if (p.totalBytes > 0) {
                                String.format(Locale.US, "Downloading… %d%% (%.1f / %.1f MB)", pct, readMb, totMb)
                            } else {
                                String.format(Locale.US, "Downloading… %.1f MB", readMb)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    DownloadProgress.Verifying -> {
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(color = colors.primary, trackColor = colors.navPill, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text("Verifying SHA-256 checksum…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    is DownloadProgress.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(p.message, style = MaterialTheme.typography.bodySmall, color = colors.discharging)
                    }
                    is DownloadProgress.Ready -> {
                        if (needsInstallPerm) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Allow \"Install unknown apps\" for ChargeFlow to apply the update, then tap Install.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.tempAmber,
                            )
                        }
                    }
                    null -> Unit
                }

                Spacer(Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    val busy = progress is DownloadProgress.Running || progress is DownloadProgress.Verifying
                    TextButton(enabled = !busy, onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = if (!busy) colors.onSurfaceVariant else colors.onSurfaceMuted)
                    }
                    if (needsInstallPerm && pendingApk != null) {
                        TextButton(onClick = {
                            if (updateRepo.canInstallPackages()) {
                                triggerInstall(pendingApk!!)
                            } else {
                                runCatching { context.startActivity(updateRepo.buildInstallPermissionIntent()) }
                            }
                        }) {
                            val canInstall = remember(resumeTick) { updateRepo.canInstallPackages() }
                            val label = if (canInstall) "Install Now" else "Allow Install"
                            Text(label, color = colors.primary, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    updateRepo.downloadAndVerify(info).collect { state ->
                                        progress = state
                                        if (state is DownloadProgress.Ready) {
                                            triggerInstall(state.apkFile)
                                        }
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.download_install),
                                color = if (!busy) colors.primary else colors.onSurfaceMuted,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
