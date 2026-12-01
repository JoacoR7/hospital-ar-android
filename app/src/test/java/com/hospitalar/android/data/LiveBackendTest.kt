package com.hospitalar.android.data

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.json.JSONObject
import com.hospitalar.android.ar.QrDecoder
import java.net.HttpURLConnection
import java.net.URI

/** Opt-in real HTTP verification against an isolated local Spring Boot instance. */
class LiveBackendTest {
    @Test fun opensHistoryAndReadsAnUploadedDocumentFromTheScannedPatient() {
        val base=System.getenv("HOSPITAL_AR_TEST_API")
        assumeTrue("Set HOSPITAL_AR_TEST_API to run the backend integration check",!base.isNullOrBlank())
        val api=HospitalApi(base!!)
        val patient=api.scan("hospitalar://bed/demo-bed-22",null)
        assertNotNull(patient.patientId)
        val history=api.history(patient.patientId!!,null)
        assertEquals(patient.patientId,history.patientId)
        if(history.documents.isNotEmpty()) {
            val file=history.documents.first()
            assertEquals(file.sizeBytes,api.document(history.patientId,file.id,null).size.toLong())
        }
        assertTrue(String(api.historyPdf(history.patientId,null).take(5).toByteArray(),Charsets.US_ASCII).startsWith("%PDF-"))
    }
    @Test fun decodesTheActualQrImageServedByTheBackend() {
        val base=System.getenv("HOSPITAL_AR_TEST_API")
        assumeTrue("Set HOSPITAL_AR_TEST_API to run the backend integration check",!base.isNullOrBlank())
        fun connection(path: String)=(URI("$base$path").toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout=5000; readTimeout=5000
        }
        val beds=connection("/beds?size=100")
        val json=try { beds.inputStream.bufferedReader().use { JSONObject(it.readText()) } } finally { beds.disconnect() }
        val content=json.getJSONArray("content")
        val bed=(0 until content.length()).map { content.getJSONObject(it) }.first { it.getString("visibleCode")=="BED-22" }
        val imageConnection=connection("/beds/${bed.getString("id")}/qr.svg")
        val svg=try { imageConnection.inputStream.bufferedReader().use { it.readText() } } finally { imageConnection.disconnect() }
        // The backend's SVG has a 320x320 viewBox with one Mx yh1v1h-1z path per black pixel.
        assertTrue(svg.contains("viewBox=\"0 0 320 320\""))
        val blackPixels=Regex("M(\\d+) (\\d+)h1v1h-1z").findAll(svg).toList()
        assertTrue(blackPixels.isNotEmpty())
        val luminance=ByteArray(320*320) { 255.toByte() }
        blackPixels.forEach { luminance[it.groupValues[2].toInt()*320+it.groupValues[1].toInt()]=0 }
        assertEquals("hospitalar://bed/demo-bed-22",QrDecoder.decode(luminance,320,320)?.text)
    }
    @Test fun resolvesSeededQrThroughActualBackend() {
        val base=System.getenv("HOSPITAL_AR_TEST_API")
        assumeTrue("Set HOSPITAL_AR_TEST_API to run the backend integration check",!base.isNullOrBlank())
        val patient=HospitalApi(base!!).scan("hospitalar://bed/demo-bed-22",null)
        assertEquals("BED-22",patient.bed)
        assertTrue(patient.name.isNotBlank())
        assertEquals(7,patient.modules.size)
        val invalid=assertThrows(IllegalStateException::class.java) {
            HospitalApi(base).scan("hospitalar://bed/this-qr-does-not-exist",null)
        }
        assertEquals("QR inexistente o revocado.",invalid.message)
    }
}
