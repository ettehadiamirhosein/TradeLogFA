package com.tradelogfa.presentation.journal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.app.account.OnlineJournalReadStatus
import com.tradelogfa.app.account.OnlineJournalState
import com.tradelogfa.app.account.OnlineJournalWriteOperation
import com.tradelogfa.domain.repository.OnlineTradeFailure
import com.tradelogfa.domain.repository.OnlineTradeProblem

@Composable
internal fun OnlineJournalStatusPanel(
    state: OnlineJournalState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val read = state.readStatus
    val failure = (read as? OnlineJournalReadStatus.Failed)?.problem
    val message = when {
        failure == OnlineTradeProblem.OFFLINE -> stringResource(R.string.online_journal_offline)
        state.writeOperation == OnlineJournalWriteOperation.SAVING -> stringResource(R.string.online_journal_saving)
        state.writeOperation == OnlineJournalWriteOperation.DELETING -> stringResource(R.string.online_journal_deleting)
        failure != null -> onlineProblemMessage(failure)
        read == OnlineJournalReadStatus.Loading -> stringResource(R.string.online_journal_loading)
        read == OnlineJournalReadStatus.Closed -> stringResource(R.string.online_journal_access)
        else -> stringResource(R.string.online_journal_current)
    }
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    if (read != OnlineJournalReadStatus.Current && state.snapshot != null) {
                        Text(
                            stringResource(R.string.online_journal_last_snapshot),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(
                    onClick = onRefresh,
                    enabled = read != OnlineJournalReadStatus.Loading && read != OnlineJournalReadStatus.Closed &&
                        state.writeOperation == null && failure != OnlineTradeProblem.OFFLINE,
                ) {
                    Text(stringResource(if (failure == null) R.string.online_journal_refresh else R.string.action_retry))
                }
            }
            if (read == OnlineJournalReadStatus.Loading || state.writeOperation != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun onlineWriteFailureMessage(failure: OnlineTradeFailure): String = when {
    failure.outcomeUnknown -> stringResource(R.string.online_write_uncertain, onlineProblemMessage(failure.problem))
    failure.problem == OnlineTradeProblem.OFFLINE -> stringResource(R.string.online_write_offline)
    else -> onlineProblemMessage(failure.problem)
}

@Composable
private fun onlineProblemMessage(problem: OnlineTradeProblem): String = stringResource(
    when (problem) {
        OnlineTradeProblem.OFFLINE -> R.string.online_journal_offline
        OnlineTradeProblem.CONNECTION -> R.string.online_journal_connection
        OnlineTradeProblem.SERVER -> R.string.online_journal_server
        OnlineTradeProblem.ACCESS -> R.string.online_journal_access
        OnlineTradeProblem.RATE_LIMITED -> R.string.online_journal_rate_limited
        OnlineTradeProblem.BACKEND_NOT_READY -> R.string.online_journal_backend_not_ready
        OnlineTradeProblem.REJECTED -> R.string.online_journal_rejected
    },
)
