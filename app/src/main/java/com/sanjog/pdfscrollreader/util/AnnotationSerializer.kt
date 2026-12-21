package com.sanjog.pdfscrollreader.util

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.sanjog.pdfscrollreader.data.model.AnnotationData
import java.io.File
import java.io.FileNotFoundException

object AnnotationSerializer {
    private const val TAG = "AnnotationSerializer"
    
    // Configured Gson to handle complex generic types securely
    private val gson: Gson = GsonBuilder().create()

    private fun getFile(context: Context, pdfHash: String): File {
        val dir = File(context.filesDir, "annotations")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$pdfHash.json")
    }

    @Synchronized
    fun saveToFile(context: Context, data: AnnotationData) {
        try {
            val file = getFile(context, data.pdfPath)
            val json = gson.toJson(data).toByteArray()
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try {
                output.write(json)
                atomic.finishWrite(output)
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
        } catch (e: Exception) {
            Log.e(TAG, "CRITICAL ERROR: Failed to save annotations", e)
        }
    }

    @Synchronized
    fun loadFromFile(context: Context, pdfHash: String): AnnotationData? {
        try {
            val file = getFile(context, pdfHash)
            AtomicFile(file).openRead().bufferedReader().use { reader ->
                // Use explicit TypeToken to force Map<Int, ...> instead of Map<String, ...>
                val type = object : TypeToken<AnnotationData>() {}.type
                val data: AnnotationData? = gson.fromJson(reader, type)
                
                if (data != null) {
                    Log.d(TAG, "Successfully loaded annotations from ${file.absolutePath}")
                    return data
                } else {
                    Log.e(TAG, "Gson returned null during deserialization!")
                    return null
                }
            }
        } catch (_: FileNotFoundException) {
            return null
        } catch (e: Exception) {
            Log.e(TAG, "CRITICAL ERROR: Failed to load annotations", e)
            return null
        }
    }

    @Synchronized
    fun deleteFile(context: Context, pdfHash: String) {
        try {
            AtomicFile(getFile(context, pdfHash)).delete()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete annotation file", e)
        }
    }
}
