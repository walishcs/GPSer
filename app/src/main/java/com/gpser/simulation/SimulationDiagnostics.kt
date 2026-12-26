package com.gpser.simulation

data class SimulationDiagnostics(
    val lastSample: LocationSample?,
    val generatedAtMillis: Long,
)
