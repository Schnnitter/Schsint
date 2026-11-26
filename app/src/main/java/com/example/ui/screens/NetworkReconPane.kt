package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.GraphiteBg
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteSurfaceVariant
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ToolsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkReconPane(
    viewModel: ToolsViewModel,
    onCopy: (String, String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphiteSurface)
                    .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Network, DNS & IP Recon",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Inspect public DNS-over-HTTPS records (A/AAAA/MX/NS/TXT/DMARC), SPF posture, Certificate Transparency subdomains, or IPv4/IPv6 ASN & RDAP ownership.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = uiState.netInput,
                    onValueChange = viewModel::onNetInputChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("net_recon_input"),
                    singleLine = true,
                    enabled = !uiState.isRunningNetRecon,
                    placeholder = { Text("domain.tld or 8.8.8.8", color = TextMuted) },
                    trailingIcon = {
                        if (uiState.netInput.isNotEmpty() && !uiState.isRunningNetRecon) {
                            IconButton(onClick = { viewModel.onNetInputChanged("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextMuted)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.runNetworkRecon()
                    }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                AnimatedVisibility(
                    visible = uiState.netReconError != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut()
                ) {
                    Text(
                        text = uiState.netReconError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoseError
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.runNetworkRecon()
                    },
                    enabled = !uiState.isRunningNetRecon,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_net_recon_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = GraphiteBg
                    )
                ) {
                    if (uiState.isRunningNetRecon) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GraphiteBg,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspecting…", maxLines = 1, softWrap = false)
                    } else {
                        Text("Inspect Network Target", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        val res = uiState.netReconResult
        if (res == null) {
            item {
                EmptyStatePanel(
                    icon = Icons.Default.Dns,
                    title = "Ready for Network Recon",
                    subtitle = "Enter any public domain or IPv4/IPv6 address above to inspect DNS, SPF/DMARC, ASN, and CT subdomains."
                )
            }
        } else {
            // Summary + Geo/ASN + Email Auth Posture
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GraphiteSurface)
                        .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = res.target,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(text = "${res.targetKind} • ${res.latencyMs}ms", accentColor = TextPrimary)
                    }

                    Text(
                        text = res.summaryLine,
                        style = SchsintMonoStyle,
                        color = TextSecondary
                    )

                    res.asnInfo?.let { asn ->
                        NetInfoRow(label = "ASN / Org", value = asn) { onCopy("ASN info", asn) }
                    }
                    res.geoInfo?.let { geo ->
                        NetInfoRow(label = "Location", value = geo) { onCopy("location", geo) }
                    }
                    res.registryHandle?.let { reg ->
                        NetInfoRow(label = "Registry / IP", value = reg) { onCopy("registry", reg) }
                    }
                    res.spfStatus?.let { spf ->
                        NetInfoRow(label = "SPF Posture", value = spf) { onCopy("SPF", spf) }
                    }
                    res.dmarcStatus?.let { dmarc ->
                        NetInfoRow(label = "DMARC", value = dmarc) { onCopy("DMARC", dmarc) }
                    }
                }
            }

            if (res.dnsRecords.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(GraphiteSurface)
                            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "DNS Records (${res.dnsRecords.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        res.dnsRecords.forEach { entry ->
                            val joined = entry.values.joinToString("\n")
                            NetInfoRow(
                                label = entry.type,
                                value = joined
                            ) { onCopy("${entry.type} records", joined) }
                        }
                    }
                }
            }

            if (res.ctSubdomains.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(GraphiteSurface)
                            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CT Subdomains (${res.ctSubdomains.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onCopy("subdomains", res.ctSubdomains.joinToString("\n"))
                                }
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy all subdomains",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            res.ctSubdomains.forEach { host ->
                                Surface(
                                    onClick = { onCopy("subdomain", host) },
                                    color = GraphiteBg,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, GraphiteOutline)
                                ) {
                                    Text(
                                        text = host,
                                        style = SchsintMonoStyle,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetInfoRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GraphiteBg)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp))
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = value,
                style = SchsintMonoStyle,
                color = TextPrimary
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun PasswordExposureAuditCard(
    viewModel: ToolsViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteSurface)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
            Text(
                text = "Password Leak Audit (k-Anonymity)",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Locally hashes input with SHA-1 and sends only the first 5 hash characters to HIBP Pwned Passwords. Your plaintext password never leaves the device.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        OutlinedTextField(
            value = uiState.passwordInput,
            onValueChange = viewModel::onPasswordInputChanged,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("password_audit_input"),
            singleLine = true,
            enabled = !uiState.isCheckingPassword,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            placeholder = { Text("Enter passphrase to audit…", color = TextMuted) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showPassword) "Hide input" else "Show input",
                        tint = TextMuted
                    )
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                viewModel.runPasswordAudit()
            }),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TextPrimary,
                unfocusedBorderColor = GraphiteOutline,
                focusedContainerColor = GraphiteBg,
                unfocusedContainerColor = GraphiteBg
            )
        )

        AnimatedVisibility(
            visible = uiState.passwordAuditError != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut()
        ) {
            Text(
                text = uiState.passwordAuditError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = RoseError
            )
        }

        Button(
            onClick = {
                focusManager.clearFocus()
                viewModel.runPasswordAudit()
            },
            enabled = !uiState.isCheckingPassword,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("run_password_audit_button"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = GraphiteSurfaceVariant,
                contentColor = TextPrimary
            ),
            border = BorderStroke(1.dp, GraphiteOutline)
        ) {
            if (uiState.isCheckingPassword) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = TextPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Checking Hash Range…", maxLines = 1, softWrap = false)
            } else {
                Text("Check k-Anonymity Range", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        uiState.passwordAuditResult?.let { audit ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GraphiteBg)
                    .border(
                        1.dp,
                        if (audit.isPwned) RoseError.copy(alpha = 0.65f) else GraphiteOutline,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (audit.isPwned) "Exposed (${audit.exposureCount} hits)" else "Clean (0 hits)",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (audit.isPwned) RoseError else TextPrimary
                    )
                    StatusPill(
                        text = "SHA1 ${audit.sha1Prefix}*",
                        accentColor = TextSecondary
                    )
                }
                Text(
                    text = "${audit.statusMessage} • ${audit.latencyMs}ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}
