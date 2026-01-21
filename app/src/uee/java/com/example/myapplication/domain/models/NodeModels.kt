@file:Suppress("DEPRECATION")
package com.example.myapplication.domain.models

@Deprecated(
    message = "Moved to com.example.myapplication.domain.access.AccessLevel",
    replaceWith = ReplaceWith("com.example.myapplication.domain.access.AccessLevel")
)
typealias AccessLevel = com.example.myapplication.domain.access.AccessLevel

@Deprecated(
    message = "Moved to com.example.myapplication.domain.nodes.NodeStatus",
    replaceWith = ReplaceWith("com.example.myapplication.domain.nodes.NodeStatus")
)
typealias NodeStatus = com.example.myapplication.domain.nodes.NodeStatus

@Deprecated(
    message = "Moved to com.example.myapplication.domain.relationships.RelationType",
    replaceWith = ReplaceWith("com.example.myapplication.domain.relationships.RelationType")
)
typealias RelationType = com.example.myapplication.domain.relationships.RelationType

@Deprecated(
    message = "Moved to com.example.myapplication.domain.nodes.UserNode",
    replaceWith = ReplaceWith("com.example.myapplication.domain.nodes.UserNode")
)
typealias UserNode = com.example.myapplication.domain.nodes.UserNode

@Deprecated(
    message = "Moved to com.example.myapplication.domain.relationships.Relation",
    replaceWith = ReplaceWith("com.example.myapplication.domain.relationships.Relation")
)
typealias Relation = com.example.myapplication.domain.relationships.Relation

@Deprecated(
    message = "Moved to com.example.myapplication.domain.auth.Credentials",
    replaceWith = ReplaceWith("com.example.myapplication.domain.auth.Credentials")
)
typealias Credentials = com.example.myapplication.domain.auth.Credentials

@Deprecated(
    message = "Moved to com.example.myapplication.domain.auth.AuthToken",
    replaceWith = ReplaceWith("com.example.myapplication.domain.auth.AuthToken")
)
typealias AuthToken = com.example.myapplication.domain.auth.AuthToken

