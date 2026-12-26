package com.amardokan.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.amardokan.pro.data.AppSettings
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.SubscriptionItem
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.ui.theme.DueCrimson
import com.amardokan.pro.ui.theme.ExpenseAmber
import com.amardokan.pro.ui.theme.ProfitGreen
import com.amardokan.pro.ui.theme.TealTertiary

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionItem>,
    settings: AppSettings,
    onSaveSubscription: (SubscriptionItem) -> Unit,
    onRenewSubscription: (Long, Int) -> Unit,
    onDeleteSubscription: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isOwner = settings.activeRole == UserRole.OWNER
    var showAddDialog by remember { mutableStateOf(false) }

    val upcomingCount = subscriptions.count { it.isUpcomingRenewal }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = TealTertiary,
                modifier = Modifier.testTag("add_subscription_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "নতুন সাবস্ক্রিপশন")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = TealTertiary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("সাবস্ক্রিপশন ও রিনিউয়াল ট্র্যাকার", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "আগামী ৩ দিনে রিনিউয়াল বাকি: ${FormatUtils.formatNumber(upcomingCount)}টি",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (upcomingCount > 0) DueCrimson else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            if (subscriptions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("কোনো সাবস্ক্রিপশন যুক্ত করা হয়নি", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Netflix, Canva Pro, YouTube Premium বা যেকোনো সার্ভিসের মেয়াদ ট্র্যাক করুন।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(subscriptions, key = { it.id }) { sub ->
                    val badgeColor = when {
                        sub.daysRemaining < 0 -> DueCrimson
                        sub.isUpcomingRenewal -> ExpenseAmber
                        else -> ProfitGreen
                    }
                    val statusText = when {
                        sub.daysRemaining < 0 -> "মেয়াদ শেষ"
                        sub.daysRemaining == 0L -> "আজ শেষ!"
                        sub.isUpcomingRenewal -> "${FormatUtils.formatNumber(sub.daysRemaining.toInt())} দিন বাকি"
                        else -> "সক্রিয় (${FormatUtils.formatNumber(sub.daysRemaining.toInt())} দিন)"
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.serviceName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${sub.customerName}${if (sub.accountNote.isNotBlank()) " • ${sub.accountNote}" else ""}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = badgeColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        statusText,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                "শুরু: ${FormatUtils.formatDate(sub.startDateMillis)}  •  মেয়াদ: ${FormatUtils.formatDate(sub.expiryDateMillis)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                if (isOwner)
                                    "খরচ: ${FormatUtils.formatTaka(sub.costPrice)}  •  বিক্রি: ${FormatUtils.formatTaka(sub.salePrice)}  •  লাভ: ${FormatUtils.formatTaka(sub.profit)}"
                                else
                                    "মূল্য: ${FormatUtils.formatTaka(sub.salePrice)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOwner && sub.profit >= 0) ProfitGreen else MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onRenewSubscription(sub.id, 30) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Autorenew, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("রিনিউ (+৩০ দিন)")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val msg = "আসসালামু আলাইকুম ${sub.customerName}, আপনার ${sub.serviceName} সাবস্ক্রিপশনের মেয়াদ ${FormatUtils.formatDate(sub.expiryDateMillis)} তারিখে শেষ হবে। রিনিউ ফি ${FormatUtils.formatTaka(sub.salePrice)}। — ${settings.shopName}"
                                        FormatUtils.shareToWhatsApp(context, sub.customerPhone, msg)
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "WhatsApp রিমাইন্ডার")
                                }
                                IconButton(onClick = { onDeleteSubscription(sub.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "মুছুন", tint = DueCrimson)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        AddSubscriptionDialog(
            onDismiss = { showAddDialog = false },
            onSave = {
                showAddDialog = false
                onSaveSubscription(it)
            }
        )
    }
}

@Composable
private fun AddSubscriptionDialog(
    onDismiss: () -> Unit,
    onSave: (SubscriptionItem) -> Unit
) {
    var service by remember { mutableStateOf("") }
    var customer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var accountNote by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var sale by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন সাবস্ক্রিপশন যোগ করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text("সার্ভিসের নাম (যেমন Canva Pro) *") }, singleLine = true)
                OutlinedTextField(value = customer, onValueChange = { customer = it }, label = { Text("ক্রেতার নাম *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("ফোন") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text("মেয়াদ (দিন)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = accountNote, onValueChange = { accountNote = it }, label = { Text("ইমেইল / অ্যাকাউন্ট নোট") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("কেনা খরচ (৳)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = sale, onValueChange = { sale = it }, label = { Text("বিক্রি মূল্য (৳) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val durationDays = days.toLongOrNull()?.coerceAtLeast(1) ?: 30L
                    onSave(
                        SubscriptionItem(
                            serviceName = service,
                            customerName = customer,
                            customerPhone = phone,
                            accountNote = accountNote,
                            costPrice = cost.toDoubleOrNull() ?: 0.0,
                            salePrice = sale.toDoubleOrNull() ?: 0.0,
                            startDateMillis = now,
                            expiryDateMillis = now + durationDays * 86_400_000L,
                            status = "ACTIVE"
                        )
                    )
                },
                enabled = service.isNotBlank() && customer.isNotBlank()
            ) { Text("সেভ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
