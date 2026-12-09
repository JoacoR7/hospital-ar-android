package com.hospitalar.android.data

import org.json.JSONObject
import com.hospitalar.android.data.dto.ProfileDTO
import com.hospitalar.android.data.dto.QrScanResultDTO
import com.hospitalar.android.data.dto.adapter.ClinicalRecordAdapter
import com.hospitalar.android.data.dto.adapter.UserProfileAdapter
import com.hospitalar.android.util.EndpointPolicy
import org.junit.Assert.*
import org.junit.Test

class BackendContractTest {
    private fun registro(json: String)=ClinicalRecordAdapter.aModelo(QrScanResultDTO.desdeJson(JSONObject(json)))
    @Test fun mapsBackendDtoIncludingAllSevenModules() {
        val data=registro(("""{
          "outcome":"OCCUPIED","bed":{"visibleCode":"BED-42","sector":"A","room":"7"},
          "patient":{"displayName":"M. P.","age":41,"sex":"Femenino","admissionReason":"Observación",
          "baseConditions":["Condición del servidor"],"vitalSigns":{"heartRate":"73 lpm"},
          "dailyEvolution":["Evolución del servidor"],"currentTreatment":["Tratamiento del servidor"],
          "indications":["Indicación del servidor"],"positiveStudies":["Estudio del servidor"],
          "clinicalUpdatedAt":"2026-11-27T18:00:00Z"}}"""))
        assertEquals("BED-42",data.bed)
        assertEquals("M. P.",data.name)
        assertEquals(7,data.modules.size)
        assertTrue(data.modules[1].body.contains("73 lpm"))
        assertTrue(data.modules[5].body.contains("Indicación del servidor"))
        assertTrue(data.modules[6].body.contains("Estudio del servidor"))
    }
    @Test fun omitsOnlyTheModulesTheServerDoesNotSend() {
        val data=registro(("""{
          "bed":{"visibleCode":"BED-42"},"patient":{"displayName":"M. P.","age":41,"sex":"Femenino",
          "baseConditions":["Alergia a la penicilina"],"dailyEvolution":[],"currentTreatment":["T"],"indications":["I"]}}"""))
        assertEquals(listOf("Resumen","Signos vitales","Patologías","Evolución diaria","Tratamiento","Indicaciones"),data.modules.map { it.title })
        assertTrue(data.modules[2].body.contains("Alergia a la penicilina"))
        assertEquals("Sin datos registrados.",data.modules[3].body)
    }
    @Test fun onlyClinicalProfilesCanUseTheApp() {
        fun profile(roles: String)=UserProfileAdapter.aModelo(ProfileDTO.desdeJson(JSONObject("""{"displayName":"Usuario","roles":$roles}""")))
        assertTrue(profile("[\"MEDICO\"]").let { it.canUseApp && it.medical && it.roleLabel=="Médico" })
        assertTrue(profile("[\"ENFERMERO\"]").let { it.canUseApp && !it.medical && it.roleLabel=="Enfermero" })
        assertFalse(profile("[\"ROOT\"]").canUseApp)
        assertFalse(profile("[]").canUseApp)
    }
    @Test fun vacantBedDoesNotCreateAPatient() {
        val data=registro(("""{"outcome":"AVAILABLE","bed":{"visibleCode":"BED-5"},"patient":null}"""))
        assertEquals("Sin paciente asignado",data.name)
        assertEquals(1,data.modules.size)
        assertEquals("AVAILABLE",data.modules.single().body)
    }
    @Test fun allowsLocalHttpOnlyInDebugBuilds() {
        assertEquals("http://192.168.1.6:8080/api/v1",EndpointPolicy.validar("http://192.168.1.6:8080/api/v1/",true))
        for(url in listOf("http://example.com/api/v1","http://192.168.1.6.evil.test/api/v1","https://user:pass@example.com"))
            assertThrows(IllegalArgumentException::class.java) { EndpointPolicy.validar(url,true) }
        assertThrows(IllegalArgumentException::class.java) { EndpointPolicy.validar("http://192.168.1.6:8080",false) }
        assertEquals("https://example.com/api/v1",EndpointPolicy.validar("https://example.com/api/v1",false))
    }
}
