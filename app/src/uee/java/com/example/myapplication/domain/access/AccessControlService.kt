package com.example.myapplication.domain.access

import com.example.myapplication.domain.nodes.UserNode

interface AccessControlService {
    fun canAccess(requester: UserNode, target: UserNode): Boolean
    fun getAccessLevel(requester: UserNode, target: UserNode): AccessLevel
}
