package com.sparkwave.walletatease.feature.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.domain.collab.Invite
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource

/**
 * Phase 5: Invite banner for the Home screen.
 * Shows pending invites with Join/Decline actions.
 */
@Composable
internal fun InviteBanner(
    invite: Invite,
    isEmailVerified: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onResendVerification: () -> Unit,
    modifier: Modifier = Modifier
) {
    PanelCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = invite.ledgerEmoji,
                fontSize = 32.sp,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.collab_invite_title, invite.inviterName, invite.ledgerName),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = integerResource(R.integer.limit_lines_summary),
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                if (!isEmailVerified) {
                    Text(
                        text = stringResource(R.string.collab_verify_email_required),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.collab_invite_role, invite.role.name.lowercase()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!isEmailVerified) {
            Button(
                onClick = onResendVerification,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.collab_resend_verification))
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.collab_decline))
                }
                Button(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(stringResource(R.string.collab_join))
                }
            }
        }
    }
}

/**
 * Shown instead of invites while the signed-in email is unverified: the invites query
 * is refused until the email is verified, so there is nothing to list yet.
 */
@Composable
internal fun VerifyEmailBanner(
    onResendVerification: () -> Unit,
    onCheckVerified: () -> Unit,
    modifier: Modifier = Modifier
) {
    PanelCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.collab_verify_email_required),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onResendVerification,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.collab_resend_verification))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onCheckVerified,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.collab_verification_check))
        }
    }
}
