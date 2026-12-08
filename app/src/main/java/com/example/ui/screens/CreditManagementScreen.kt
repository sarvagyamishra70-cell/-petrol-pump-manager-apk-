package com.example.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditRecordWithHistory
import com.example.data.model.CreditStatus
import com.example.data.model.PersonCreditSummary
import com.example.data.model.resolveCreditCustomerKey
import com.example.ui.components.AddEditCreditSheet
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CreditPaymentHistorySheet
import com.example.ui.components.CreditStatusBadge
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.ReceivePaymentSheet
import com.example.ui.components.buildBillDetailSummary
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccessDeep
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.CreditReportExporter
import com.example.util.CreditWhatsAppHelper
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CreditExportFormat {
  EXCEL,
  PDF,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreditManagementScreen(
  summary: CreditDashboardSummary,
  settings: AppSettingsEntity,
  onSaveCredit: (CreditRecordEntity?, String, String, Double, Long, String) -> Unit,
  onDeleteCredit: (CreditRecordEntity) -> Unit,
  onRecordPayment: (Long, Double, Long, String) -> Unit,
  onDeletePayment: (CreditPaymentEntity) -> Unit,
  onNotify: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  onSaveCreditDetails:
    ((
      CreditRecordEntity?,
      String,
      String,
      Double,
      Long,
      String,
      String,
      String,
      Double,
      String,
      String,
    ) -> Unit)? =
    null,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeColors = FuelDeskTheme.colors
  val currency = settings.currencySymbol

  var statusFilter by remember { mutableStateOf<CreditStatus?>(null) }
  var searchQuery by remember { mutableStateOf("") }

  var showAddEditCreditSheet by remember { mutableStateOf(false) }
  var editingCredit by remember { mutableStateOf<CreditRecordWithHistory?>(null) }
  var repeatSourceCredit by remember { mutableStateOf<CreditRecordWithHistory?>(null) }
  var deletingCredit by remember { mutableStateOf<CreditRecordWithHistory?>(null) }

  var showReceivePaymentSheet by remember { mutableStateOf(false) }
  var paymentTargetCredit by remember { mutableStateOf<CreditRecordWithHistory?>(null) }
  var historyCreditId by remember { mutableStateOf<Long?>(null) }
  var whatsAppChoiceTarget by remember {
    mutableStateOf<Pair<CreditRecordWithHistory, PersonCreditSummary>?>(null)
  }

  var pendingExportFormat by remember { mutableStateOf<CreditExportFormat?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  val excelSaveLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      )
    ) { uri ->
      if (uri != null) {
        isExporting = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  CreditReportExporter.writeCreditExcel(summary, settings, stream)
                  stream.flush()
                }
              }
            }
            .onSuccess {
              pendingExportFormat = null
              onNotify("Credit Excel report (.xlsx) saved successfully")
            }
            .onFailure { onNotify("Excel export failed: ${it.message ?: "Unknown error"}") }
          isExporting = false
        }
      }
    }

  val pdfSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      if (uri != null) {
        isExporting = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  CreditReportExporter.writeCreditPdf(summary, settings, stream)
                  stream.flush()
                }
              }
            }
            .onSuccess {
              pendingExportFormat = null
              onNotify("Credit PDF report saved successfully")
            }
            .onFailure { onNotify("PDF export failed: ${it.message ?: "Unknown error"}") }
          isExporting = false
        }
      }
    }

  val unpaidRecords =
    remember(summary.records) {
      summary.records.filter { it.status != CreditStatus.PAID }
    }

  val filteredRecords =
    remember(summary.records, statusFilter, searchQuery) {
      val query = searchQuery.trim().lowercase()
      summary.records.filter { item ->
        val matchesStatus = statusFilter == null || item.status == statusFilter
        val matchesQuery =
          query.isEmpty() ||
            item.record.personName.lowercase().contains(query) ||
            item.record.phoneNumber.lowercase().contains(query) ||
            item.record.description.lowercase().contains(query) ||
            item.record.displayBillId().lowercase().contains(query) ||
            item.record.vehicleNumber.lowercase().contains(query) ||
            item.record.notes.lowercase().contains(query) ||
            item.record.fuelType.lowercase().contains(query)
        matchesStatus && matchesQuery
      }
    }

  val activeHistoryCredit =
    remember(summary.records, historyCreditId) {
      historyCreditId?.let { targetId -> summary.records.find { it.record.id == targetId } }
    }

  fun triggerWhatsAppForBill(credit: CreditRecordWithHistory) {
    val msg =
      CreditWhatsAppHelper.buildHinglishReminderMessage(
        personName = credit.record.personName,
        remainingAmount = credit.remainingAmount,
        stationName = settings.stationName,
        billId = credit.record.displayBillId(),
      )
    CreditWhatsAppHelper.openWhatsAppReminder(
      context = context,
      phoneNumber = credit.record.phoneNumber,
      message = msg,
      onError = onNotify,
    )
  }

  fun triggerWhatsAppCombined(personSummary: PersonCreditSummary) {
    val unpaidBillsCount = personSummary.bills.count { it.status != CreditStatus.PAID }
    val msg =
      CreditWhatsAppHelper.buildHinglishReminderMessage(
        personName = personSummary.personName,
        remainingAmount = personSummary.totalRemainingAmount,
        stationName = settings.stationName,
        unpaidBillsCount = unpaidBillsCount.coerceAtLeast(1),
      )
    CreditWhatsAppHelper.openWhatsAppReminder(
      context = context,
      phoneNumber = personSummary.phoneNumber,
      message = msg,
      onError = onNotify,
    )
  }

  fun handleWhatsAppReminderClick(credit: CreditRecordWithHistory) {
    val personKey = resolveCreditCustomerKey(credit.record)
    val personSummary = summary.personSummaries[personKey]
    val unpaidBillsCount = personSummary?.bills?.count { it.status != CreditStatus.PAID } ?: 1
    if (personSummary != null && unpaidBillsCount > 1) {
      whatsAppChoiceTarget = credit to personSummary
    } else {
      triggerWhatsAppForBill(credit)
    }
  }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        ModernTopAppBar(
          title = "Credit Management",
          onNavigateBack = onNavigateBack,
          actions = {
            IconButton(
              onClick = { pendingExportFormat = CreditExportFormat.EXCEL },
              modifier = Modifier.size(48.dp).testTag("credit_export_excel_button"),
            ) {
              Icon(
                imageVector = Icons.Default.TableView,
                contentDescription = "Export Excel",
                tint = themeColors.dieselAccent,
              )
            }
            IconButton(
              onClick = { pendingExportFormat = CreditExportFormat.PDF },
              modifier = Modifier.size(48.dp).testTag("credit_export_pdf_button"),
            ) {
              Icon(
                imageVector = Icons.Default.PictureAsPdf,
                contentDescription = "Export PDF",
                tint = themeColors.petrolAccent,
              )
            }
          },
        )
      },
      floatingActionButton = {
        FloatingActionButton(
          onClick = {
            editingCredit = null
            repeatSourceCredit = null
            showAddEditCreditSheet = true
          },
          shape = CircleShape,
          containerColor = PetrolOrangeDeep,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_credit_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add New Credit")
        }
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("credit_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Credit Dashboard Hero Card
          item {
            CreditDashboardHeroCard(
              summary = summary,
              currency = currency,
              onAddCreditClick = {
                editingCredit = null
                repeatSourceCredit = null
                showAddEditCreditSheet = true
              },
              onReceivePaymentClick = {
                paymentTargetCredit = null
                showReceivePaymentSheet = true
              },
              canReceivePayment = unpaidRecords.isNotEmpty(),
            )
          }

          // Quick Export Card (Excel & PDF)
          item {
            ModernCard(cornerRadius = 18.dp) {
              BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                val stackExport = maxWidth < 330.dp
                val excelBtn: @Composable (Modifier) -> Unit = { btnMod ->
                  OutlinedButton(
                    onClick = { pendingExportFormat = CreditExportFormat.EXCEL },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, themeColors.cardBorder),
                    modifier = btnMod.heightIn(min = 48.dp).testTag("credit_card_export_excel"),
                  ) {
                    Icon(
                      Icons.Default.TableView,
                      contentDescription = null,
                      tint = themeColors.dieselAccent,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                val pdfBtn: @Composable (Modifier) -> Unit = { btnMod ->
                  OutlinedButton(
                    onClick = { pendingExportFormat = CreditExportFormat.PDF },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, themeColors.cardBorder),
                    modifier = btnMod.heightIn(min = 48.dp).testTag("credit_card_export_pdf"),
                  ) {
                    Icon(
                      Icons.Default.PictureAsPdf,
                      contentDescription = null,
                      tint = themeColors.petrolAccent,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                if (stackExport) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    excelBtn(Modifier.fillMaxWidth())
                    pdfBtn(Modifier.fillMaxWidth())
                  }
                } else {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    excelBtn(Modifier.weight(1f))
                    pdfBtn(Modifier.weight(1f))
                  }
                }
              }
            }
          }

          // Search + Status Filters
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ModernSectionHeader(
                title = "Credit History",
                icon = Icons.Default.History,
                iconTint = themeColors.dieselAccent,
              )

              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by name, mobile, bill ID, or vehicle...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                  if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                      Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("credit_search_input"),
              )

              val chipColors = modernFilterChipColors()
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                  val selected = statusFilter == null
                  FilterChip(
                    selected = selected,
                    onClick = { statusFilter = null },
                    label = { Text("All (${summary.totalRecordsCount})") },
                    colors = chipColors,
                    border = modernFilterChipBorder(selected),
                    modifier = Modifier.testTag("credit_filter_all"),
                  )
                }
                item {
                  val selected = statusFilter == CreditStatus.PENDING
                  FilterChip(
                    selected = selected,
                    onClick = {
                      statusFilter = if (selected) null else CreditStatus.PENDING
                    },
                    label = { Text("Pending (${summary.pendingCount})") },
                    colors = chipColors,
                    border = modernFilterChipBorder(selected),
                    modifier = Modifier.testTag("credit_filter_pending"),
                  )
                }
                item {
                  val selected = statusFilter == CreditStatus.PARTIALLY_PAID
                  FilterChip(
                    selected = selected,
                    onClick = {
                      statusFilter = if (selected) null else CreditStatus.PARTIALLY_PAID
                    },
                    label = { Text("Partially Paid (${summary.partiallyPaidCount})") },
                    colors = chipColors,
                    border = modernFilterChipBorder(selected),
                    modifier = Modifier.testTag("credit_filter_partially_paid"),
                  )
                }
                item {
                  val selected = statusFilter == CreditStatus.PAID
                  FilterChip(
                    selected = selected,
                    onClick = {
                      statusFilter = if (selected) null else CreditStatus.PAID
                    },
                    label = { Text("Paid (${summary.paidCount})") },
                    colors = chipColors,
                    border = modernFilterChipBorder(selected),
                    modifier = Modifier.testTag("credit_filter_paid"),
                  )
                }
              }
            }
          }

          if (filteredRecords.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.AccountBalanceWallet,
                title =
                  if (summary.records.isEmpty()) "No credit records yet"
                  else "No matching credit records",
                subtitle =
                  if (summary.records.isEmpty()) {
                    "Tap Add Credit to track customer fuel credits, partial payments, and WhatsApp reminders."
                  } else {
                    "Try clearing your search query or selecting another status filter."
                  },
                actionLabel = if (summary.records.isEmpty()) "Add New Credit" else null,
                onAction =
                  if (summary.records.isEmpty()) {
                    {
                      editingCredit = null
                      repeatSourceCredit = null
                      showAddEditCreditSheet = true
                    }
                  } else {
                    null
                  },
              )
            }
          } else {
            items(filteredRecords, key = { it.record.id }) { credit ->
              CreditRecordCard(
                credit = credit,
                currencySymbol = currency,
                onReceivePayment = {
                  paymentTargetCredit = credit
                  showReceivePaymentSheet = true
                },
                onWhatsAppReminder = { handleWhatsAppReminderClick(credit) },
                onViewHistory = { historyCreditId = credit.record.id },
                onEdit = {
                  repeatSourceCredit = null
                  editingCredit = credit
                  showAddEditCreditSheet = true
                },
                onDelete = { deletingCredit = credit },
                onGiveCreditAgain = {
                  editingCredit = null
                  repeatSourceCredit = credit
                  showAddEditCreditSheet = true
                },
              )
            }
          }

          item { Spacer(modifier = Modifier.height(76.dp)) }
        }
      }
    }
  }

  if (showAddEditCreditSheet || repeatSourceCredit != null) {
    val repeatPersonSummary =
      repeatSourceCredit?.let {
        summary.personSummaries[resolveCreditCustomerKey(it.record)]
      }
    AddEditCreditSheet(
      existingCredit = editingCredit,
      repeatSourceCredit = repeatSourceCredit,
      repeatPersonSummary = repeatPersonSummary,
      currencySymbol = currency,
      onSave = { existing, name, phone, amount, dateMillis, desc, custKey, fuelType, qty, vehicle, notes ->
        if (onSaveCreditDetails != null) {
          onSaveCreditDetails(
            existing,
            name,
            phone,
            amount,
            dateMillis,
            desc,
            custKey,
            fuelType,
            qty,
            vehicle,
            notes,
          )
        } else {
          onSaveCredit(existing, name, phone, amount, dateMillis, desc)
        }
      },
      onDismiss = {
        showAddEditCreditSheet = false
        editingCredit = null
        repeatSourceCredit = null
      },
    )
  }

  if (showReceivePaymentSheet) {
    ReceivePaymentSheet(
      initialCredit = paymentTargetCredit,
      unpaidRecords = unpaidRecords,
      currencySymbol = currency,
      onRecordPayment = onRecordPayment,
      onDismiss = {
        showReceivePaymentSheet = false
        paymentTargetCredit = null
      },
    )
  }

  if (activeHistoryCredit != null) {
    val activePersonSummary =
      summary.personSummaries[resolveCreditCustomerKey(activeHistoryCredit.record)]
    CreditPaymentHistorySheet(
      credit = activeHistoryCredit,
      personSummary = activePersonSummary,
      currencySymbol = currency,
      onReceivePaymentForBill = { bill ->
        paymentTargetCredit = bill
        showReceivePaymentSheet = true
      },
      onSendWhatsAppForBill = { bill -> triggerWhatsAppForBill(bill) },
      onSendWhatsAppCombined = { ps -> triggerWhatsAppCombined(ps) },
      onGiveCreditAgain = { bill ->
        editingCredit = null
        repeatSourceCredit = bill
        showAddEditCreditSheet = true
      },
      onDeletePayment = onDeletePayment,
      onDismiss = { historyCreditId = null },
    )
  }

  if (whatsAppChoiceTarget != null) {
    val (billCredit, personSummary) = whatsAppChoiceTarget!!
    val unpaidBillsCount = personSummary.bills.count { it.status != CreditStatus.PAID }
    AlertDialog(
      onDismissRequest = { whatsAppChoiceTarget = null },
      containerColor = themeColors.cardContainer,
      modifier = Modifier.testTag("whatsapp_choice_dialog"),
      title = {
        Text(
          text = "Send WhatsApp Reminder",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "${personSummary.personName} has $unpaidBillsCount pending credit bills. Choose which balance to send:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = {
              whatsAppChoiceTarget = null
              triggerWhatsAppForBill(billCredit)
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccessDeep),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("whatsapp_choice_bill_btn"),
          ) {
            Text(
              "This Bill (${billCredit.record.displayBillId()} — ${FormatUtils.formatCurrency(billCredit.remainingAmount, currency)})",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = {
              whatsAppChoiceTarget = null
              triggerWhatsAppCombined(personSummary)
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("whatsapp_choice_combined_btn"),
          ) {
            Text(
              "Combined ($unpaidBillsCount bills — ${FormatUtils.formatCurrency(personSummary.totalRemainingAmount, currency)})",
              color = themeColors.dieselAccent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { whatsAppChoiceTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }

  if (deletingCredit != null) {
    val target = deletingCredit!!
    ConfirmDeleteDialog(
      title = "Delete Credit Record?",
      message =
        "Delete ${target.record.personName}'s credit of ${FormatUtils.formatCurrency(target.record.creditAmount, currency)} and all associated payment history?",
      onConfirm = {
        onDeleteCredit(target.record)
        deletingCredit = null
      },
      onDismiss = { deletingCredit = null },
    )
  }

  if (pendingExportFormat != null) {
    val format = pendingExportFormat!!
    val isExcel = format == CreditExportFormat.EXCEL
    val mimeType =
      if (isExcel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      else "application/pdf"

    AlertDialog(
      onDismissRequest = { if (!isExporting) pendingExportFormat = null },
      containerColor = themeColors.cardContainer,
      title = {
        Text(
          text = if (isExcel) "Export Credit Excel (.xlsx)" else "Export Credit PDF",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text =
              "Includes Credit Dashboard totals, all credit records (${summary.totalRecordsCount}), and payment history (${summary.allPaymentHistory.size}).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isExporting) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = themeColors.petrolAccent,
              )
              Text(
                text = if (isExcel) "Generating Excel workbook..." else "Generating PDF report...",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          } else {
            GradientActionButton(
              text = if (isExcel) "Save .xlsx to Device" else "Save .pdf to Device",
              icon = Icons.Default.Download,
              gradientColors =
                if (isExcel) listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd)
                else listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = {
                if (isExcel) {
                  excelSaveLauncher.launch(CreditReportExporter.buildExcelFileName())
                } else {
                  pdfSaveLauncher.launch(CreditReportExporter.buildPdfFileName())
                }
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("credit_save_export_button"),
            )

            OutlinedButton(
              onClick = {
                isExporting = true
                scope.launch {
                  val result =
                    runCatching {
                      withContext(Dispatchers.IO) {
                        val file =
                          if (isExcel) {
                            CreditReportExporter.createShareableExcelFile(
                              context = context,
                              summary = summary,
                              settings = settings,
                            )
                          } else {
                            CreditReportExporter.createShareablePdfFile(
                              context = context,
                              summary = summary,
                              settings = settings,
                            )
                          }
                        FileProvider.getUriForFile(
                          context,
                          "${context.packageName}.fileprovider",
                          file,
                        )
                      }
                    }
                  isExporting = false
                  result
                    .onSuccess { uri ->
                      pendingExportFormat = null
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = mimeType
                          putExtra(Intent.EXTRA_STREAM, uri)
                          putExtra(
                            Intent.EXTRA_SUBJECT,
                            "${settings.stationName} - Credit Management Report",
                          )
                          clipData = ClipData.newRawUri("FuelDesk Credit Report", uri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                      runCatching {
                          context.startActivity(
                            Intent.createChooser(
                              shareIntent,
                              if (isExcel) "Share Excel Report" else "Share PDF Report",
                            )
                          )
                        }
                        .onFailure { onNotify("No app available to share this file") }
                    }
                    .onFailure { onNotify("Share failed: ${it.message ?: "Unknown error"}") }
                }
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = themeColors.pillFill,
                  contentColor = themeColors.dieselAccent,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("credit_share_export_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(if (isExcel) "Share .xlsx" else "Share .pdf", maxLines = 1)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(
          onClick = { if (!isExporting) pendingExportFormat = null },
          enabled = !isExporting,
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun CreditDashboardHeroCard(
  summary: CreditDashboardSummary,
  currency: String,
  onAddCreditClick: () -> Unit,
  onReceivePaymentClick: () -> Unit,
  canReceivePayment: Boolean,
) {
  val themeColors = FuelDeskTheme.colors
  ModernHeroCard {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Total Remaining Pending Credit",
          style = MaterialTheme.typography.labelLarge,
          color = themeColors.heroTextSecondary,
        )
        Text(
          text = FormatUtils.formatCurrency(summary.totalRemainingPending, currency),
          style =
            MaterialTheme.typography.displaySmall.merge(NumericFigureStyle).copy(
              fontWeight = FontWeight.Bold
            ),
          color =
            if (summary.totalRemainingPending > 0.01) themeColors.warningAccent
            else themeColors.successAccent,
          modifier = Modifier.testTag("credit_total_pending_text"),
        )
        Text(
          text =
            "${summary.pendingCount} Pending • ${summary.partiallyPaidCount} Partially Paid • ${summary.paidCount} Paid",
          style = MaterialTheme.typography.bodySmall,
          color = themeColors.heroTextSecondary,
        )
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 310.dp
        val givenCard: @Composable (Modifier) -> Unit = { mod ->
          Surface(
            modifier = mod,
            shape = RoundedCornerShape(14.dp),
            color = themeColors.heroPillFill,
            border = BorderStroke(1.dp, themeColors.heroPillBorder),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                text = "Total Credit Given",
                style = MaterialTheme.typography.labelSmall,
                color = themeColors.heroTextSecondary,
              )
              Text(
                text = FormatUtils.formatCurrency(summary.totalCreditGiven, currency),
                style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                color = themeColors.heroTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("credit_total_given_text"),
              )
            }
          }
        }
        val receivedCard: @Composable (Modifier) -> Unit = { mod ->
          Surface(
            modifier = mod,
            shape = RoundedCornerShape(14.dp),
            color = themeColors.heroPillFill,
            border = BorderStroke(1.dp, themeColors.heroPillBorder),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                text = "Payments Received",
                style = MaterialTheme.typography.labelSmall,
                color = themeColors.heroTextSecondary,
              )
              Text(
                text = FormatUtils.formatCurrency(summary.totalPaymentsReceived, currency),
                style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                color = themeColors.successAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("credit_total_received_text"),
              )
            }
          }
        }
        if (compact) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            givenCard(Modifier.fillMaxWidth())
            receivedCard(Modifier.fillMaxWidth())
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            givenCard(Modifier.weight(1f).fillMaxHeight())
            receivedCard(Modifier.weight(1f).fillMaxHeight())
          }
        }
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackCtas = maxWidth < 330.dp
        val addBtn: @Composable (Modifier) -> Unit = { mod ->
          GradientActionButton(
            text = "Add New Credit",
            icon = Icons.Default.Add,
            gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
            onClick = onAddCreditClick,
            showTrailingChevron = false,
            modifier = mod.testTag("credit_add_button"),
          )
        }
        val receiveBtn: @Composable (Modifier) -> Unit = { mod ->
          GradientActionButton(
            text = "Receive Payment",
            icon = Icons.Default.Payments,
            gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
            onClick = onReceivePaymentClick,
            enabled = canReceivePayment,
            showTrailingChevron = false,
            modifier = mod.testTag("credit_receive_payment_button"),
          )
        }
        if (stackCtas) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            addBtn(Modifier.fillMaxWidth())
            receiveBtn(Modifier.fillMaxWidth())
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            addBtn(Modifier.weight(1f))
            receiveBtn(Modifier.weight(1f))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditRecordCard(
  credit: CreditRecordWithHistory,
  currencySymbol: String,
  onReceivePayment: () -> Unit,
  onWhatsAppReminder: () -> Unit,
  onViewHistory: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onGiveCreditAgain: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val record = credit.record
  val detailSummary = remember(record) { buildBillDetailSummary(record) }

  ModernCard(
    modifier = Modifier.fillMaxWidth().testTag("credit_card_${record.id}"),
    cornerRadius = 18.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = record.personName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "${record.displayBillId()} • ${DateTimeUtils.formatDate(record.creditDateMillis)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (record.phoneNumber.isNotBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Phone,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = record.phoneNumber,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          if (detailSummary.isNotBlank()) {
            Text(
              text = detailSummary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        CreditStatusBadge(
          status = credit.status,
          modifier = Modifier.testTag("credit_status_badge_${record.id}"),
        )
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = themeColors.pillFill,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column {
            Text(
              text = "Credit",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = FormatUtils.formatCurrency(record.creditAmount, currencySymbol),
              style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "Paid",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = FormatUtils.formatCurrency(credit.amountPaid, currencySymbol),
              style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              color = themeColors.successAccent,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "Remaining",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = FormatUtils.formatCurrency(credit.remainingAmount, currencySymbol),
              style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              color = if (credit.remainingAmount > 0.01) themeColors.errorAccent else themeColors.successAccent,
            )
          }
        }
      }

      HorizontalDivider(color = themeColors.divider)

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (credit.status != CreditStatus.PAID) {
          Button(
            onClick = onReceivePayment,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccessDeep),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("credit_receive_btn_${record.id}"),
          ) {
            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Receive", maxLines = 1)
          }

          OutlinedButton(
            onClick = onWhatsAppReminder,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, EmeraldSuccessDeep.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("credit_whatsapp_btn_${record.id}"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.Chat,
              contentDescription = null,
              tint = EmeraldSuccessDeep,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("WhatsApp", color = EmeraldSuccessDeep, maxLines = 1)
          }
        }

        OutlinedButton(
          onClick = onViewHistory,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, themeColors.cardBorder),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("credit_history_btn_${record.id}"),
        ) {
          Icon(
            Icons.Default.History,
            contentDescription = null,
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text("History (${credit.payments.size})", color = themeColors.dieselAccent, maxLines = 1)
        }

        IconButton(
          onClick = onEdit,
          modifier = Modifier.size(48.dp).testTag("credit_edit_btn_${record.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "Edit Credit",
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.size(48.dp).testTag("credit_delete_btn_${record.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "Delete Credit",
            tint = CrimsonAlert,
            modifier = Modifier.size(18.dp),
          )
        }
        OutlinedButton(
          onClick = onGiveCreditAgain,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.55f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = themeColors.dieselSoft.copy(alpha = 0.45f),
              contentColor = themeColors.dieselAccent,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("credit_give_again_btn_${record.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Give Credit Again",
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Give Credit Again", color = themeColors.dieselAccent, maxLines = 1)
        }
      }
    }
  }
}
