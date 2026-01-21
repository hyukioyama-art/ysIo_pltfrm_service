@file:Suppress("DEPRECATION")
package com.example.myapplication.data

@Deprecated(
    message = "Moved to com.example.myapplication.data.health.ServiceHealthClient",
    replaceWith = ReplaceWith("com.example.myapplication.data.health.ServiceHealthClient")
)
typealias ServiceHealthClient = com.example.myapplication.data.health.ServiceHealthClient

@Deprecated(
    message = "Moved to com.example.myapplication.data.health.HealthResult",
    replaceWith = ReplaceWith("com.example.myapplication.data.health.HealthResult")
)
typealias HealthResult = com.example.myapplication.data.health.HealthResult
