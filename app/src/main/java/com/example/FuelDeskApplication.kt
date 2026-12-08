package com.example

import android.app.Application
import com.example.data.local.DataRetentionManager
import com.example.data.local.FuelDeskDatabase
import com.example.data.remote.AccountRepository
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.FirebaseAccountRepository
import com.example.data.remote.FirebasePumpSyncRemoteDataSource
import com.example.data.remote.FirebasePumpWorkspaceRepository
import com.example.data.remote.FirebaseUsageTracker
import com.example.data.remote.LocalPumpWorkspaceCache
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.PumpSyncCoordinator
import com.example.data.remote.PumpSyncRemoteDataSource
import com.example.data.remote.PumpWorkspaceRepository
import com.example.data.remote.SyncWorkScheduler
import com.example.data.remote.WorkManagerSyncScheduler
import com.example.data.repository.FuelDeskRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class FuelDeskApplication : Application() {
  val database: FuelDeskDatabase by lazy { FuelDeskDatabase.getInstance(this) }

  val firebaseUsageTracker: FirebaseUsageTracker by lazy {
    FirebaseUsageTracker(context = this, dbName = FirebaseUsageTracker.DEFAULT_DB_NAME)
  }

  val firebaseAuth: FirebaseAuth? by lazy {
    runCatching {
        if (FirebaseApp.getApps(this).isEmpty()) {
          FirebaseApp.initializeApp(this)
        }
        Firebase.auth
      }
      .getOrNull()
  }

  val firestoreDatabase: FirebaseFirestore? by lazy {
    runCatching {
        if (FirebaseApp.getApps(this).isEmpty()) {
          FirebaseApp.initializeApp(this)
        }
        val dbId = getString(R.string.firestore_database_id).trim()
        require(dbId.isNotBlank()) { "Missing firestore_database_id" }
        FirebaseFirestore.getInstance(dbId)
      }
      .getOrNull()
  }

  val connectivityObserver: ConnectivityObserver by lazy { NetworkMonitor(this) }

  val accountRepository: AccountRepository by lazy {
    FirebaseAccountRepository(
      db = firestoreDatabase,
      auth = firebaseAuth,
      usageTracker = firebaseUsageTracker,
    )
  }

  val localPumpWorkspaceCache: LocalPumpWorkspaceCache by lazy {
    LocalPumpWorkspaceCache(this)
  }

  val pumpWorkspaceRepository: PumpWorkspaceRepository by lazy {
    FirebasePumpWorkspaceRepository(
      db = firestoreDatabase,
      auth = firebaseAuth,
      cache = localPumpWorkspaceCache,
      usageTracker = firebaseUsageTracker,
    )
  }

  val pumpSyncRemoteDataSource: PumpSyncRemoteDataSource by lazy {
    FirebasePumpSyncRemoteDataSource(
      db = firestoreDatabase,
      auth = firebaseAuth,
      usageTracker = firebaseUsageTracker,
    )
  }

  val syncWorkScheduler: SyncWorkScheduler by lazy {
    WorkManagerSyncScheduler(this)
  }

  val pumpSyncCoordinator: PumpSyncCoordinator by lazy {
    PumpSyncCoordinator(
      dao = database.fuelDeskDao(),
      remoteDataSource = pumpSyncRemoteDataSource,
      workScheduler = syncWorkScheduler,
      usageTracker = firebaseUsageTracker,
    )
  }

  val dataRetentionManager: DataRetentionManager by lazy {
    DataRetentionManager(
      context = this,
      dao = database.fuelDeskDao(),
      remoteDataSource = pumpSyncRemoteDataSource,
    )
  }

  val repository: FuelDeskRepository by lazy {
    FuelDeskRepository(
      dao = database.fuelDeskDao(),
      activeScopeFlow = pumpSyncCoordinator.activeWorkspaceScope,
      activeActorProvider = { pumpSyncCoordinator.activeActor.value },
      permissionsProvider = { pumpSyncCoordinator.effectivePermissions.value },
      remoteStockSummariesFlow = pumpSyncCoordinator.remoteStockSummaries,
      onLocalMutation = { pumpSyncCoordinator.notifyLocalMutation() },
    )
  }
}
