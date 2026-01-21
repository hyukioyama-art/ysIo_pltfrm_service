@file:Suppress("DEPRECATION")
package com.example.myapplication.domain.interfaces

@Deprecated(
    message = "Moved to com.example.myapplication.domain.auth.AuthService",
    replaceWith = ReplaceWith("com.example.myapplication.domain.auth.AuthService")
)
typealias AuthService = com.example.myapplication.domain.auth.AuthService

@Deprecated(
    message = "Moved to com.example.myapplication.domain.access.AccessControlService",
    replaceWith = ReplaceWith("com.example.myapplication.domain.access.AccessControlService")
)
typealias AccessControlService = com.example.myapplication.domain.access.AccessControlService

@Deprecated(
    message = "Moved to com.example.myapplication.domain.relationships.RelationGraph",
    replaceWith = ReplaceWith("com.example.myapplication.domain.relationships.RelationGraph")
)
typealias RelationGraph = com.example.myapplication.domain.relationships.RelationGraph

@Deprecated(
    message = "Moved to com.example.myapplication.domain.exclusion.AutoExclusionEngine",
    replaceWith = ReplaceWith("com.example.myapplication.domain.exclusion.AutoExclusionEngine")
)
typealias AutoExclusionEngine = com.example.myapplication.domain.exclusion.AutoExclusionEngine

@Deprecated(
    message = "Moved to com.example.myapplication.domain.exclusion.ReboundPolicy",
    replaceWith = ReplaceWith("com.example.myapplication.domain.exclusion.ReboundPolicy")
)
typealias ReboundPolicy = com.example.myapplication.domain.exclusion.ReboundPolicy
