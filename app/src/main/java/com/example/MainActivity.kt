package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.StockItem
import com.example.data.repository.PasscodeStore
import com.example.data.repository.SecuritySettings
import com.example.data.repository.StockRepository
import com.example.data.repository.attemptAutoSignIn
import com.example.data.repository.signOut
import com.example.ui.components.ShopLogoBadge
import com.example.ui.dialogs.AddStockItemDialog
import com.example.ui.dialogs.ChangePinDialog
import com.example.ui.dialogs.EditItemDialog
import com.example.ui.dialogs.PudaMovementDialog
import com.example.ui.dialogs.StockMovementDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackupSettingsScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LedgerAuditScreen
import com.example.ui.screens.PasscodeScreen
import com.example.ui.screens.PdfStatementScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.RewardedAdManager
import com.example.viewmodel.StockViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  STOCK("Stock", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
  LEDGER("Ledger", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
  STATEMENT("Statement", Icons.Filled.PictureAsPdf, Icons.Outlined.PictureAsPdf),
  BACKUP("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

class MainActivity : FragmentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    RewardedAdManager.initialize(applicationContext)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        DigitalStockRootContent()
      }
    }
  }
}

@Composable
private fun DigitalStockRootContent() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val passcodeStore = remember { PasscodeStore(context.applicationContext) }
  val settingsState by passcodeStore.securitySettingsFlow.collectAsStateWithLifecycle(initialValue = null)

  var lockResolved by rememberSaveable { mutableStateOf(false) }
  var isUnlocked by rememberSaveable { mutableStateOf(true) }
  var launchSplashDone by rememberSaveable { mutableStateOf(false) }
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  val credentialManager = remember { CredentialManager.create(context) }

  val settings = settingsState
  LaunchedEffect(settings != null) {
    if (settings != null && !lockResolved) {
      isUnlocked = !settings.appLockEnabled
      lockResolved = true
    }
  }

  LaunchedEffect(settings != null) {
    if (settings != null && !launchSplashDone) {
      if (settings.shopLogoUpdatedAt > 0L) {
        delay(1400L)
      }
      launchSplashDone = true
    }
  }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = { currentUser = Firebase.auth.currentUser },
      onUnauthenticated = {},
      scope = scope,
    )
  }

  if (settings == null || !lockResolved) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.primary)
    )
    return
  }

  val showSplash = !launchSplashDone && settings.shopLogoUpdatedAt > 0L

  Box(modifier = Modifier.fillMaxSize()) {
    if (!isUnlocked) {
      PasscodeScreen(
        expectedPin = settings.activePin,
        businessName = settings.businessName,
        shopLogoUpdatedAt = settings.shopLogoUpdatedAt,
        fingerprintEnabled = settings.fingerprintEnabled,
        onUnlocked = { isUnlocked = true },
      )
    } else {
      val user = currentUser
      if (user == null) {
        AuthScreen(
          businessName = settings.businessName,
          shopLogoUpdatedAt = settings.shopLogoUpdatedAt,
          onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
      } else {
        val uid = user.uid
        key(uid) {
          AuthenticatedLedgerScaffold(
            currentUserId = uid,
            userEmail = user.email.orEmpty(),
            settings = settings,
            passcodeStore = passcodeStore,
            onLockApp = { isUnlocked = false },
            onSignOut = {
              signOut(credentialManager = credentialManager, scope = scope)
            },
          )
        }
      }
    }

    AnimatedVisibility(
      visible = showSplash,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      ShopLogoLaunchSplash(
        businessName = settings.businessName,
        shopLogoUpdatedAt = settings.shopLogoUpdatedAt,
        onDismiss = { launchSplashDone = true },
      )
    }
  }
}

@Composable
private fun ShopLogoLaunchSplash(
  businessName: String,
  shopLogoUpdatedAt: Long,
  onDismiss: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              MaterialTheme.colorScheme.primary,
              MaterialTheme.colorScheme.primaryContainer,
            )
          )
        )
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onDismiss,
        )
        .testTag("shop_logo_launch_splash"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(32.dp),
    ) {
      ShopLogoBadge(
        logoUpdatedAt = shopLogoUpdatedAt,
        size = 148.dp,
        cornerRadius = 28.dp,
        contentDescription = "$businessName logo",
      )
      Spacer(modifier = Modifier.height(22.dp))
      Text(
        text = businessName,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Digital Stock & Ledger",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
        textAlign = TextAlign.Center,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedLedgerScaffold(
  currentUserId: String,
  userEmail: String,
  settings: SecuritySettings,
  passcodeStore: PasscodeStore,
  onLockApp: () -> Unit,
  onSignOut: () -> Unit,
) {
  val businessName = settings.businessName
  val appLockEnabled = settings.appLockEnabled
  val fingerprintEnabled = settings.fingerprintEnabled
  val activeEntryDateMs = settings.activeEntryDateMs
  val shopLogoUpdatedAt = settings.shopLogoUpdatedAt
  val viewModel: StockViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            StockViewModel(StockRepository(db), currentUserId)
          }
        },
    )

  val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
  val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
  val selectedType by viewModel.selectedTypeFilter.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(statusMessage) {
    val msg = statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  var activeTab by rememberSaveable { mutableStateOf(AppTab.STOCK) }
  var showAddItemDialog by remember { mutableStateOf(false) }
  var kattaDialogState by remember { mutableStateOf<Pair<StockItem, Boolean>?>(null) }
  var pudaDialogState by remember { mutableStateOf<Pair<StockItem, Boolean>?>(null) }
  var editDialogItem by remember { mutableStateOf<StockItem?>(null) }
  var showChangePinDialog by remember { mutableStateOf(false) }

  if (activeTab != AppTab.STOCK) {
    BackHandler { activeTab = AppTab.STOCK }
  }

  val screenWidthDp = LocalConfiguration.current.screenWidthDp
  val useRail = screenWidthDp >= 640

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ShopLogoBadge(
              logoUpdatedAt = shopLogoUpdatedAt,
              size = 36.dp,
              cornerRadius = 10.dp,
              containerColor = MaterialTheme.colorScheme.secondary,
              iconTint = MaterialTheme.colorScheme.onSecondary,
              contentDescription = "$businessName logo",
            )
            Column {
              Text(
                text = businessName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Text(
                text = "2025–2036 Cloud Stock Ledger",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
              )
            }
          }
        },
        actions = {
          if (appLockEnabled) {
            IconButton(
              onClick = onLockApp,
              modifier = Modifier.testTag("topbar_lock_button"),
            ) {
              Icon(
                Icons.Filled.Lock,
                contentDescription = "Lock app",
                tint = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary
          ),
      )
    },
    floatingActionButton = {
      if (activeTab == AppTab.STOCK) {
        FloatingActionButton(
          onClick = { showAddItemDialog = true },
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
          modifier = Modifier.testTag("fab_add_item"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = "Add new stock item")
        }
      }
    },
    bottomBar = {
      if (!useRail) {
        NavigationBar {
          AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            NavigationBarItem(
              selected = selected,
              onClick = { activeTab = tab },
              icon = {
                Icon(
                  imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = tab.label,
                )
              },
              label = { Text(tab.label) },
              modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (useRail) {
        NavigationRail {
          AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { activeTab = tab },
              icon = {
                Icon(
                  imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = tab.label,
                )
              },
              label = { Text(tab.label) },
            )
          }
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxSize()) {
        when (activeTab) {
          AppTab.STOCK -> {
            InventoryScreen(
              itemsState = itemsState,
              transactionsState = transactionsState,
              searchQuery = searchQuery,
              activeEntryDateMs = activeEntryDateMs,
              onActiveEntryDateChange = { newDateMs ->
                scope.launch { passcodeStore.setActiveEntryDateMs(newDateMs) }
              },
              onSearchChange = viewModel::setSearchQuery,
              onAddNewItem = { showAddItemDialog = true },
              onAddKatta = { item -> kattaDialogState = item to true },
              onMinusKatta = { item -> kattaDialogState = item to false },
              onAddPuda = { item -> pudaDialogState = item to true },
              onMinusPuda = { item -> pudaDialogState = item to false },
              onEditItem = { item -> editDialogItem = item },
              onInspectLedger = { item ->
                viewModel.setSearchQuery(item.name)
                activeTab = AppTab.LEDGER
              },
            )
          }
          AppTab.LEDGER -> {
            LedgerAuditScreen(
              transactionsState = transactionsState,
              searchQuery = searchQuery,
              selectedYear = selectedYear,
              selectedType = selectedType,
              onSearchChange = viewModel::setSearchQuery,
              onYearSelected = viewModel::setSelectedYear,
              onTypeSelected = viewModel::setSelectedTypeFilter,
            )
          }
          AppTab.STATEMENT -> {
            PdfStatementScreen(
              businessName = businessName,
              userEmail = userEmail,
              itemsState = itemsState,
              transactionsState = transactionsState,
              onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
          }
          AppTab.BACKUP -> {
            BackupSettingsScreen(
              businessName = businessName,
              shopLogoUpdatedAt = shopLogoUpdatedAt,
              userEmail = userEmail,
              itemsState = itemsState,
              transactionsState = transactionsState,
              appLockEnabled = appLockEnabled,
              fingerprintEnabled = fingerprintEnabled,
              onShopLogoUpdated = { ts ->
                scope.launch { passcodeStore.setShopLogoUpdatedAt(ts) }
              },
              onBusinessNameChange = { name ->
                scope.launch { passcodeStore.updateBusinessName(name) }
              },
              onAppLockEnabledChange = { enabled ->
                scope.launch { passcodeStore.setAppLockEnabled(enabled) }
              },
              onFingerprintEnabledChange = { enabled ->
                scope.launch { passcodeStore.setFingerprintEnabled(enabled) }
              },
              onChangePinClick = { showChangePinDialog = true },
              onLockAppNow = onLockApp,
              onSignOutClick = onSignOut,
              onRestoreBackupJson = viewModel::restoreFromBackupJson,
              onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
          }
        }
      }
    }
  }

  if (showAddItemDialog) {
    AddStockItemDialog(
      isBusy = isBusy,
      onDismiss = { showAddItemDialog = false },
      onSave = { name, bagWeight, initKg, notation, pudaCount, pudaWeight, notes ->
        val epoch = resolveEffectiveEntryEpoch(activeEntryDateMs)
        val yr = extractEffectiveBackupYear(epoch)
        viewModel.createStockItem(
          name = name,
          bagWeightKg = bagWeight,
          initialTotalKg = initKg,
          initialNotation = notation,
          initialPudaCount = pudaCount,
          initialPudaWeightKg = pudaWeight,
          notes = notes,
          entryEpochMs = epoch,
          entryYearOverride = yr,
          onSuccess = { showAddItemDialog = false },
        )
      },
    )
  }

  kattaDialogState?.let { (item, isAdd) ->
    StockMovementDialog(
      item = item,
      isAddition = isAdd,
      isBusy = isBusy,
      onDismiss = { kattaDialogState = null },
      onConfirm = { isDirectSetTotal, deltaKg, notation, remarks ->
        val epoch = resolveEffectiveEntryEpoch(activeEntryDateMs)
        val yr = extractEffectiveBackupYear(epoch)
        if (isDirectSetTotal) {
          viewModel.recordAdjustKatta(
            item = item,
            signedDeltaKg = deltaKg,
            notation = notation,
            remarks = remarks,
            entryEpochMs = epoch,
            entryYearOverride = yr,
            onSuccess = { kattaDialogState = null },
          )
        } else if (isAdd) {
          viewModel.recordAddKatta(
            item = item,
            addedKg = deltaKg,
            notation = notation,
            remarks = remarks,
            entryEpochMs = epoch,
            entryYearOverride = yr,
            onSuccess = { kattaDialogState = null },
          )
        } else {
          viewModel.recordMinusKatta(
            item = item,
            minusKg = deltaKg,
            notation = notation,
            remarks = remarks,
            entryEpochMs = epoch,
            entryYearOverride = yr,
            onSuccess = { kattaDialogState = null },
          )
        }
      },
    )
  }

  pudaDialogState?.let { (item, isAdd) ->
    PudaMovementDialog(
      item = item,
      isAddition = isAdd,
      isBusy = isBusy,
      onDismiss = { pudaDialogState = null },
      onConfirm = { countDelta, weightKg, remarks ->
        val epoch = resolveEffectiveEntryEpoch(activeEntryDateMs)
        val yr = extractEffectiveBackupYear(epoch)
        viewModel.recordPudaMovement(
          item = item,
          isAddition = isAdd,
          pudaCountDelta = countDelta,
          pudaWeightKg = weightKg,
          remarks = remarks,
          entryEpochMs = epoch,
          entryYearOverride = yr,
          onSuccess = { pudaDialogState = null },
        )
      },
    )
  }

  editDialogItem?.let { item ->
    EditItemDialog(
      item = item,
      isBusy = isBusy,
      onDismiss = { editDialogItem = null },
      onSave = { name, bagWeight, pudaWeight, notes ->
        viewModel.updateItemDetails(
          itemId = item.id,
          name = name,
          bagWeightKg = bagWeight,
          pudaWeightKg = pudaWeight,
          notes = notes,
          onSuccess = { editDialogItem = null },
        )
      },
      onDelete = {
        viewModel.deleteItem(item, onSuccess = { editDialogItem = null })
      },
    )
  }

  if (showChangePinDialog) {
    ChangePinDialog(
      onDismiss = { showChangePinDialog = false },
      onSavePin = { newPin ->
        scope.launch {
          passcodeStore.updatePin(newPin)
          snackbarHostState.showSnackbar("Passcode updated")
        }
      },
      onResetDefault = {
        scope.launch {
          passcodeStore.resetPinToDefault()
          snackbarHostState.showSnackbar("Passcode reset to 001984")
        }
      },
    )
  }
}

private fun resolveEffectiveEntryEpoch(activeCustomDateMs: Long?): Long {
  val now = Calendar.getInstance()
  if (activeCustomDateMs == null || activeCustomDateMs <= 0L) {
    return now.timeInMillis
  }
  val target = Calendar.getInstance().apply {
    timeInMillis = activeCustomDateMs
    set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY))
    set(Calendar.MINUTE, now.get(Calendar.MINUTE))
    set(Calendar.SECOND, now.get(Calendar.SECOND))
    set(Calendar.MILLISECOND, now.get(Calendar.MILLISECOND))
  }
  return target.timeInMillis
}

private fun extractEffectiveBackupYear(epochMs: Long): Long {
  val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
  return cal.get(Calendar.YEAR).toLong().coerceIn(2025L, 2036L)
}
