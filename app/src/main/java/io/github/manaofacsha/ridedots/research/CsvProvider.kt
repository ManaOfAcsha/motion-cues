package io.github.manaofacsha.ridedots.research

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * 공유 시트로 CSV 한 개만 내보내기 위한 최소 ContentProvider (androidx FileProvider 대신).
 * exported=false + grantUriPermissions 로, 사용자가 고른 앱에만 일시적 읽기 권한이 주어진다.
 */
class CsvProvider : ContentProvider() {
    override fun onCreate() = true

    private fun target(uri: Uri): File {
        val ctx = context ?: throw FileNotFoundException()
        val seg = uri.pathSegments
        // v0.17.0 주행 기록: content://<pkg>.csv/rides/ride_yyyyMMdd_HHmmss.csv (이름 형식이 맞는 것만 — 다른 경로로 새지 않게)
        if (seg.size == 2 && seg[0] == RideRecorder.DIR && RideRecorder.NAME_RE.matches(seg[1])) return File(File(ctx.filesDir, RideRecorder.DIR), seg[1])
        if (seg.size != 1 || seg[0] != SessionLog.FILE_NAME) throw FileNotFoundException(uri.toString())
        return File(ctx.filesDir, SessionLog.FILE_NAME)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val f = target(uri)
        if (!f.exists()) throw FileNotFoundException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor {
        val f = target(uri)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = cols.map {
            when (it) {
                OpenableColumns.DISPLAY_NAME -> f.name
                OpenableColumns.SIZE -> f.length()
                else -> null
            }
        }.toTypedArray()
        return MatrixCursor(cols, 1).apply { addRow(row) }
    }

    override fun getType(uri: Uri) = "text/csv"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object {
        fun uri(packageName: String): Uri =
            Uri.parse("content://$packageName.csv/${SessionLog.FILE_NAME}")

        fun rideUri(packageName: String, name: String): Uri =
            Uri.parse("content://$packageName.csv/${RideRecorder.DIR}/$name")
    }
}
