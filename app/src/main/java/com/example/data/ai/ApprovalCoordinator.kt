package com.example.data.ai

import com.example.domain.model.ApprovalResolution
import com.example.domain.model.PendingToolApproval
import com.example.domain.model.ToolApprovalPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

class ApprovalCoordinator {
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<ApprovalResolution>>()
    private val _pendingApprovals = MutableStateFlow<List<PendingToolApproval>>(emptyList())
    val pendingApprovals: StateFlow<List<PendingToolApproval>> = _pendingApprovals.asStateFlow()

    fun requiresApproval(policy: ToolApprovalPolicy, toolName: String): Boolean {
        val normalized = toolName.trim().lowercase()
        return when (policy) {
            ToolApprovalPolicy.AUTO_APPROVE -> false
            ToolApprovalPolicy.ASK_ALWAYS -> true
            ToolApprovalPolicy.ASK_SENSITIVE -> normalized in SENSITIVE_TOOLS
        }
    }

    suspend fun awaitApproval(request: PendingToolApproval): ApprovalResolution {
        val deferred = CompletableDeferred<ApprovalResolution>()
        waiters[request.id] = deferred
        _pendingApprovals.update { current -> current + request }
        return try {
            deferred.await()
        } finally {
            waiters.remove(request.id)
            _pendingApprovals.update { current -> current.filterNot { it.id == request.id } }
        }
    }

    fun resolve(approvalId: String, resolution: ApprovalResolution): Boolean {
        val deferred = waiters.remove(approvalId) ?: return false
        _pendingApprovals.update { current -> current.filterNot { it.id == approvalId } }
        return deferred.complete(resolution)
    }

    fun cancelThreadApprovals(threadId: String) {
        val toCancel = _pendingApprovals.value.filter { it.threadId == threadId }
        toCancel.forEach { pending ->
            waiters.remove(pending.id)?.complete(ApprovalResolution.DENY)
        }
        if (toCancel.isNotEmpty()) {
            _pendingApprovals.update { current -> current.filterNot { it.threadId == threadId } }
        }
    }

    companion object {
        val SENSITIVE_TOOLS = setOf(
            "run_command",
            "run_script",
            "write_file",
            "delete_file"
        )
    }
}
