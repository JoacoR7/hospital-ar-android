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
        val token=api.login("medico.rivas","MedicoDemo-2026!").token
        val patient=api.scan("hospitalar://bed/demo-bed-22",token)
        assertNotNull(patient.patientId)
        val history=api.history(patient.patientId!!,token)
        assertEquals(patient.patientId,history.patientId)
        if(history.documents.isNotEmpty()) {
            val file=history.documents.first()
            assertEquals(file.sizeBytes,api.document(history.patientId,file.id,token).size.toLong())
        }
        assertTrue(String(api.historyPdf(history.patientId,token).take(5).toByteArray(),Charsets.US_ASCII).startsWith("%PDF-"))
    }
    @Test fun nurseGetsAFilteredRecordAndRootCannotEnter() {
        val base=System.getenv("HOSPITAL_AR_TEST_API")
        assumeTrue("Set HOSPITAL_AR_TEST_API to run the backend integration check",!base.isNullOrBlank())
        val api=HospitalApi(base!!)
        val token=api.login("enfermero.luna","EnfermeroDemo-2026!").token
        assertEquals("Enfermero",api.me(token).roleLabel)
        val patient=api.scan("hospitalar://bed/demo-bed-22",token)
        assertEquals(6,patient.modules.size)
        assertFalse(patient.modules.any { it.title=="Estudios positivos" })
        val history=api.history(patient.patientId!!,token)
        assertTrue(history.documents.all { it.category=="OTHER" })
        assertThrows(IllegalStateException::class.java) { api.historyPdf(history.patientId,token) }
        assertThrows(IllegalStateException::class.java) { api.login("root.demo","RootDemo-2026!") }
        assertThrows(IllegalStateException::class.java) { api.login("medico.rivas","incorrecta") }
        assertThrows(UnauthorizedException::class.java) { api.scan("hospitalar://bed/demo-bed-22",null) }
    }
    @Test fun decodesTheActualQrImageServedByTheBackend() {
        val base=System.getenv("HOSPITAL_AR_TEST_API")
        assumeTrue("Set HOSPITAL_AR_TEST_API to run the backend integration check",!base.isNullOrBlank())
        val token=HospitalApi(base!!).login("medico.rivas","MedicoDemo-2026!").token
        fun connection(path: String)=(URI("$base$path").toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout=5000; readTimeout=5000; setRequestProperty("Authorization","Bearer $token")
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
        val api=HospitalApi(base!!)
        val token=api.login("medico.rivas","MedicoDemo-2026!").token
        val patient=api.scan("hospitalar://bed/demo-bed-22",token)
        assertEquals("BED-22",patient.bed)
        assertTrue(patient.name.isNotBlank())
        assertEquals(7,patient.modules.size)
        val invalid=assertThrows(IllegalStateException::class.java) {
            api.scan("hospitalar://bed/this-qr-does-not-exist",token)
        }
        assertEquals("QR inexistente o revocado.",invalid.message)
    }
}
