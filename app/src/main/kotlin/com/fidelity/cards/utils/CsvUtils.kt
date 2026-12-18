package com.fidelity.cards.utils

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.fidelity.cards.data.model.FidelityCard
import com.opencsv.CSVReader
import com.opencsv.CSVWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

object CsvUtils {
    private val HDR = arrayOf("id", "title", "frontB64", "backB64", "companyId", "fav", "ts")

    fun export(ctx: Context, cards: List<FidelityCard>, uri: Uri): Boolean {
        return try {
            ctx.contentResolver.openOutputStream(uri)?.use { os ->
                CSVWriter(OutputStreamWriter(os)).use { w ->
                    w.writeNext(HDR)
                    cards.forEach { c ->
                        w.writeNext(arrayOf(
                            c.id.toString(), c.title,
                            enc(c.frontImagePath), enc(c.backImagePath),
                            c.companyId?.toString() ?: "",
                            c.isFavorite.toString(), c.createdAt.toString()
                        ))
                    }
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun import(ctx: Context, uri: Uri, imgDir: File): List<FidelityCard>? {
        return try {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                CSVReader(InputStreamReader(ins)).use { r ->
                    r.readNext() // skip header
                    buildList {
                        var row: Array<String>?
                        while (r.readNext().also { row = it } != null) {
                            val l = row!!
                            if (l.size < 7) continue
                            val fp = dec(l[2], imgDir, "f_${System.nanoTime()}.jpg") ?: continue
                            val bp = dec(l[3], imgDir, "b_${System.nanoTime()}.jpg") ?: continue
                            add(FidelityCard(
                                title          = l[1],
                                frontImagePath = fp,
                                backImagePath  = bp,
                                // Company ids are local to the device that exported the file:
                                // keeping them would point to the wrong (or no) company.
                                companyId      = null,
                                isFavorite     = l[5].toBoolean(),
                                createdAt      = l[6].toLongOrNull() ?: System.currentTimeMillis()
                            ))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun enc(path: String): String {
        return try {
            Base64.encodeToString(File(path).readBytes(), Base64.NO_WRAP)
        } catch (e: Exception) {
            ""
        }
    }

    private fun dec(b64: String, dir: File, name: String): String? {
        return try {
            if (b64.isBlank()) {
                null
            } else {
                dir.mkdirs()
                val f = File(dir, name)
                f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                f.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }
}
