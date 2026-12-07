package mx.uv.fiee.hanziguard.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object Permisos {
    const val CAMARA = Manifest.permission.CAMERA

    /**
     * Desde Android 17 (API 37) conectarse a una IP de la red local requiere permiso en tiempo
     * de ejecución. En versiones anteriores no existe y vale null.
     */
    val redLocal: String? =
        if (Build.VERSION.SDK_INT >= 37) "android.permission.ACCESS_LOCAL_NETWORK" else null

    fun concedido(context: Context, permiso: String?): Boolean =
        permiso == null || ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED

    fun faltantes(context: Context): Array<String> =
        listOfNotNull(CAMARA, redLocal).filterNot { concedido(context, it) }.toTypedArray()
}
