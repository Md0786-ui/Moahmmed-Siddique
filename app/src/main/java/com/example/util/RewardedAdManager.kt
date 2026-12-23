package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RewardedAdUiState(
  val isInitialized: Boolean = false,
  val isLoading: Boolean = false,
  val isReady: Boolean = false,
  val lastError: String? = null,
  val rewardCount: Int = 0,
)

object RewardedAdManager {
  private const val TAG = "RewardedAdManager"
  const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var rewardedAd: RewardedAd? = null
  private var initStarted = false

  private val _uiState = MutableStateFlow(RewardedAdUiState())
  val uiState: StateFlow<RewardedAdUiState> = _uiState.asStateFlow()

  fun initialize(context: Context) {
    val appContext = context.applicationContext
    if (initStarted) {
      if (rewardedAd == null && !_uiState.value.isLoading) {
        loadAd(appContext)
      }
      return
    }
    initStarted = true
    CoroutineScope(Dispatchers.IO).launch {
      try {
        MobileAds.initialize(appContext) {
          scope.launch {
            _uiState.update { it.copy(isInitialized = true, lastError = null) }
            loadAd(appContext)
          }
        }
      } catch (e: Exception) {
        Log.w(TAG, "MobileAds initialization failed", e)
        scope.launch {
          initStarted = false
          _uiState.update {
            it.copy(
              isInitialized = false,
              isLoading = false,
              lastError = e.localizedMessage ?: "Ad SDK failed to initialize",
            )
          }
        }
      }
    }
  }

  fun loadAd(context: Context) {
    val appContext = context.applicationContext
    scope.launch {
      if (rewardedAd != null) {
        _uiState.update { it.copy(isReady = true, isLoading = false, lastError = null) }
        return@launch
      }
      if (_uiState.value.isLoading) return@launch

      _uiState.update { it.copy(isLoading = true, lastError = null) }
      val adRequest = AdRequest.Builder().build()
      RewardedAd.load(
        appContext,
        TEST_REWARDED_AD_UNIT_ID,
        adRequest,
        object : RewardedAdLoadCallback() {
          override fun onAdLoaded(ad: RewardedAd) {
            Log.d(TAG, "Rewarded test ad loaded")
            rewardedAd = ad
            _uiState.update { it.copy(isLoading = false, isReady = true, lastError = null) }
          }

          override fun onAdFailedToLoad(loadAdError: LoadAdError) {
            Log.w(TAG, "Rewarded test ad failed to load: ${loadAdError.message}")
            rewardedAd = null
            _uiState.update {
              it.copy(
                isLoading = false,
                isReady = false,
                lastError = loadAdError.message,
              )
            }
          }
        },
      )
    }
  }

  fun showAd(
    activity: Activity,
    onRewardEarned: (amount: Int, type: String) -> Unit = { _, _ -> },
    onMessage: (String) -> Unit,
  ) {
    val currentAd = rewardedAd
    if (currentAd == null) {
      loadAd(activity.applicationContext)
      onMessage("Rewarded ad is loading. Please try again in a moment.")
      return
    }

    currentAd.fullScreenContentCallback =
      object : FullScreenContentCallback() {
        override fun onAdDismissedFullScreenContent() {
          rewardedAd = null
          _uiState.update { it.copy(isReady = false) }
          loadAd(activity.applicationContext)
        }

        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
          Log.w(TAG, "Rewarded ad failed to show: ${adError.message}")
          rewardedAd = null
          _uiState.update {
            it.copy(isReady = false, lastError = adError.message)
          }
          onMessage("Could not show ad: ${adError.message}")
          loadAd(activity.applicationContext)
        }
      }

    currentAd.show(activity) { rewardItem ->
      _uiState.update { it.copy(rewardCount = it.rewardCount + 1) }
      onRewardEarned(rewardItem.amount, rewardItem.type)
      onMessage("Reward earned: ${rewardItem.amount} ${rewardItem.type}")
    }
  }
}
